package com.folio

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SyncConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val remoteFolder: String = "/home/Drive/Folio",
    val wifiOnly: Boolean = true,
    val autoSyncEnabled: Boolean = false
)

object SyncPrefs {
    private const val PREFS_NAME = "folio_sync_secure_prefs"
    private const val UPLOADED_KEY = "uploaded_media_ids"
    private const val LAST_SYNC_STATUS = "last_sync_status"

    fun prefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun load(context: Context): SyncConfig {
        val p = prefs(context)
        return SyncConfig(
            serverUrl = p.getString("server_url", "") ?: "",
            username = p.getString("username", "") ?: "",
            password = p.getString("password", "") ?: "",
            remoteFolder = p.getString("remote_folder", "/home/Drive/Folio") ?: "/home/Drive/Folio",
            wifiOnly = p.getBoolean("wifi_only", true),
            autoSyncEnabled = p.getBoolean("auto_sync", false)
        )
    }

    fun save(context: Context, config: SyncConfig) {
        prefs(context).edit()
            .putString("server_url", config.serverUrl.trim().trimEnd('/'))
            .putString("username", config.username.trim())
            .putString("password", config.password)
            .putString("remote_folder", config.remoteFolder.trim().ifBlank { "/home/Drive/Folio" })
            .putBoolean("wifi_only", config.wifiOnly)
            .putBoolean("auto_sync", config.autoSyncEnabled)
            .apply()
    }

    fun getUploadedIds(context: Context): Set<String> =
        prefs(context).getStringSet(UPLOADED_KEY, emptySet()) ?: emptySet()

    fun markUploaded(context: Context, id: Long) {
        val updated = getUploadedIds(context).toMutableSet()
        updated.add(id.toString())
        prefs(context).edit().putStringSet(UPLOADED_KEY, updated).apply()
    }

    fun getLastStatus(context: Context): String =
        prefs(context).getString(LAST_SYNC_STATUS, "Never synced") ?: "Never synced"

    fun setLastStatus(context: Context, status: String) {
        prefs(context).edit().putString(LAST_SYNC_STATUS, status).apply()
    }
}

class SynologyFileStationClient(private val config: SyncConfig) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun login(): Result<String> {
        val base = config.serverUrl.trim().trimEnd('/')
        if (base.isBlank() || config.username.isBlank() || config.password.isBlank()) {
            return Result.failure(IllegalArgumentException("Server URL, username, and password are required."))
        }
        val url = "$base/webapi/auth.cgi?api=SYNO.API.Auth&version=3&method=login" +
            "&account=${URLEncoder.encode(config.username, "UTF-8")}" +
            "&passwd=${URLEncoder.encode(config.password, "UTF-8")}" +
            "&session=FileStation&format=sid"
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optBoolean("success", false)) {
                    val sid = json.getJSONObject("data").getString("sid")
                    Result.success(sid)
                } else {
                    val code = json.optJSONObject("error")?.optInt("code", -1) ?: -1
                    Result.failure(IllegalStateException("Synology auth failed (error $code)"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun uploadMedia(context: Context, sid: String, item: MediaItem): Result<Unit> {
        val base = config.serverUrl.trim().trimEnd('/')
        val bytes = context.contentResolver.openInputStream(item.uri)?.use { it.readBytes() }
            ?: return Result.failure(IllegalStateException("Could not read ${item.name}"))

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("api", "SYNO.FileStation.Upload")
            .addFormDataPart("version", "2")
            .addFormDataPart("method", "upload")
            .addFormDataPart("path", config.remoteFolder)
            .addFormDataPart("create_parents", "true")
            .addFormDataPart("overwrite", "false")
            .addFormDataPart(
                "file",
                item.name,
                bytes.toRequestBody(item.mimeType.toMediaTypeOrNull())
            )
            .build()

        val url = "$base/webapi/entry.cgi?_sid=${URLEncoder.encode(sid, "UTF-8")}"
        return try {
            val req = Request.Builder().url(url).post(multipart).build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optBoolean("success", false)) {
                    Result.success(Unit)
                } else {
                    val code = json.optJSONObject("error")?.optInt("code", -1) ?: -1
                    // Error 1805 means file already exists when overwrite=false; treat as uploaded
                    if (code == 1805) Result.success(Unit)
                    else Result.failure(IllegalStateException("Upload failed for ${item.name} (error $code)"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class SynologySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val config = SyncPrefs.load(applicationContext)
        if (config.serverUrl.isBlank() || config.username.isBlank() || config.password.isBlank()) {
            SyncPrefs.setLastStatus(applicationContext, "Sync skipped: configure Synology Drive credentials first")
            return@withContext Result.success()
        }

        val client = SynologyFileStationClient(config)
        val sidResult = client.login()
        val sid = sidResult.getOrElse { err ->
            SyncPrefs.setLastStatus(applicationContext, "Login failed: ${err.message}")
            return@withContext Result.retry()
        }

        val allMedia = MediaRepository.loadMedia(applicationContext)
        val uploaded = SyncPrefs.getUploadedIds(applicationContext)
        val pending = allMedia.filter { it.id.toString() !in uploaded }

        var successCount = 0
        var failCount = 0
        for (item in pending) {
            val res = client.uploadMedia(applicationContext, sid, item)
            if (res.isSuccess) {
                SyncPrefs.markUploaded(applicationContext, item.id)
                successCount++
            } else {
                failCount++
            }
        }

        SyncPrefs.setLastStatus(
            applicationContext,
            "Synced $successCount new item(s)" + if (failCount > 0) ", $failCount failed" else ""
        )
        if (failCount > 0 && successCount == 0) Result.retry() else Result.success()
    }
}

object SyncScheduler {
    private const val PERIODIC_WORK = "folio_synology_periodic_sync"
    private const val IMMEDIATE_WORK = "folio_synology_immediate_sync"

    fun schedule(context: Context, config: SyncConfig) {
        val wm = WorkManager.getInstance(context)
        if (!config.autoSyncEnabled) {
            wm.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (config.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SynologySyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun syncNow(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SynologySyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, request)
    }
}
