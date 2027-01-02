package com.folio

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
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
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SyncConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val remoteFolder: String = "/home/Drive/Folio",
    val wifiOnly: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val instantCameraSync: Boolean = true,
    val syncNewOnly: Boolean = false,
    val syncSinceSec: Long = 0L,
    val initialUploadDone: Boolean = false
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

data class NasEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val modifiedSec: Long,
    val mimeType: String,
    val isVideo: Boolean,
    val isImage: Boolean
)

class SynologyApiException(val code: Int, message: String) : IllegalStateException(message)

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
            autoSyncEnabled = p.getBoolean("auto_sync", true),
            instantCameraSync = p.getBoolean("instant_camera_sync", true),
            syncNewOnly = p.getBoolean("sync_new_only", false),
            syncSinceSec = p.getLong("sync_since_sec", 0L),
            initialUploadDone = p.getBoolean("initial_upload_done", false)
        )
    }

    fun save(context: Context, config: SyncConfig) {
        val normalizedSince = if (config.syncNewOnly && config.syncSinceSec <= 0L) {
            System.currentTimeMillis() / 1000L
        } else {
            config.syncSinceSec
        }
        prefs(context).edit()
            .putString("server_url", config.serverUrl.trim().trimEnd('/'))
            .putString("username", config.username.trim())
            .putString("password", config.password)
            .putString("remote_folder", normalizeRemotePath(config.remoteFolder))
            .putBoolean("wifi_only", config.wifiOnly)
            .putBoolean("auto_sync", config.autoSyncEnabled)
            .putBoolean("instant_camera_sync", config.instantCameraSync)
            .putBoolean("sync_new_only", config.syncNewOnly)
            .putLong("sync_since_sec", normalizedSince)
            .putBoolean("initial_upload_done", config.initialUploadDone)
            .apply()
    }

    fun setInitialUploadDone(context: Context, done: Boolean) {
        prefs(context).edit().putBoolean("initial_upload_done", done).apply()
    }

    fun clearCredentials(context: Context) {
        prefs(context).edit()
            .remove("server_url")
            .remove("username")
            .remove("password")
            .putBoolean("initial_upload_done", false)
            .putString(LAST_SYNC_STATUS, "Disconnected")
            .apply()
    }

    fun normalizeRemotePath(path: String): String {
        val trimmed = path.trim().ifBlank { "/home/Drive/Folio" }
        val withSlash = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return if (withSlash.length > 1) withSlash.trimEnd('/') else withSlash
    }

    fun getUploadedIds(context: Context): Set<String> =
        prefs(context).getStringSet(UPLOADED_KEY, emptySet()) ?: emptySet()

    fun markUploaded(context: Context, id: Long) {
        val updated = getUploadedIds(context).toMutableSet()
        updated.add(id.toString())
        prefs(context).edit().putStringSet(UPLOADED_KEY, updated).apply()
    }

    fun getLastStatus(context: Context): String =
        prefs(context).getString(LAST_SYNC_STATUS, "Not synced yet") ?: "Not synced yet"

    fun setLastStatus(context: Context, status: String) {
        prefs(context).edit().putString(LAST_SYNC_STATUS, status).apply()
    }
}

class SynologyFileStationClient(private val config: SyncConfig) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    private val base: String get() = config.serverUrl.trim().trimEnd('/')

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    fun isSessionExpired(err: Throwable?): Boolean {
        val code = (err as? SynologyApiException)?.code ?: return false
        return code == 105 || code == 106 || code == 107 || code == 119
    }

    fun login(): Result<String> {
        if (!config.isConfigured) {
            return Result.failure(IllegalArgumentException("Server URL, username, and password are required."))
        }
        val url = "$base/webapi/auth.cgi?api=SYNO.API.Auth&version=3&method=login" +
            "&account=${encode(config.username)}" +
            "&passwd=${encode(config.password)}" +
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
                    Result.failure(SynologyApiException(code, "Synology auth failed (error $code)"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listFolder(sid: String, folderPath: String): Result<List<NasEntry>> {
        val path = SyncPrefs.normalizeRemotePath(folderPath)
        val additional = encode("""["size","time","type"]""")
        val url = "$base/webapi/entry.cgi?api=SYNO.FileStation.List&version=2&method=list" +
            "&folder_path=${encode(path)}" +
            "&additional=$additional" +
            "&filetype=all" +
            "&sort_by=name" +
            "&_sid=${encode(sid)}"
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!json.optBoolean("success", false)) {
                    val code = json.optJSONObject("error")?.optInt("code", -1) ?: -1
                    val msg = if (code == 408) {
                        "Folder $path does not exist yet on NAS (error 408)"
                    } else {
                        "Failed to list $path (error $code)"
                    }
                    return Result.failure(SynologyApiException(code, msg))
                }
                val files = json.getJSONObject("data").optJSONArray("files")
                val entries = mutableListOf<NasEntry>()
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val obj = files.getJSONObject(i)
                        val name = obj.optString("name")
                        if (name.startsWith("@") || name.startsWith("#recycle")) continue
                        val isDir = obj.optBoolean("isdir", false)
                        val entryPath = obj.optString("path")
                        val add = obj.optJSONObject("additional")
                        val size = add?.optLong("size", 0L) ?: 0L
                        val mtime = add?.optJSONObject("time")?.optLong("mtime", 0L) ?: 0L
                        val mime = mimeForFileName(name)
                        val isImage = !isDir && mime.startsWith("image/")
                        val isVideo = !isDir && mime.startsWith("video/")
                        if (isDir || isImage || isVideo) {
                            entries += NasEntry(
                                name = name,
                                path = entryPath,
                                isDir = isDir,
                                sizeBytes = size,
                                modifiedSec = mtime,
                                mimeType = mime,
                                isVideo = isVideo,
                                isImage = isImage
                            )
                        }
                    }
                }
                val sorted = entries.sortedWith(
                    compareByDescending<NasEntry> { it.isDir }
                        .thenByDescending { if (it.isDir) 0L else it.modifiedSec }
                        .thenBy { it.name.lowercase() }
                )
                Result.success(sorted)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listMediaRecursive(sid: String, rootPath: String, maxDepth: Int = 2, maxFolders: Int = 40): Result<List<NasEntry>> {
        val normalizedRoot = SyncPrefs.normalizeRemotePath(rootPath)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(normalizedRoot to 0)
        val collected = mutableListOf<NasEntry>()
        var visited = 0

        while (queue.isNotEmpty() && visited < maxFolders) {
            val (folder, depth) = queue.removeFirst()
            visited++
            val res = listFolder(sid, folder)
            if (res.isFailure) {
                if (visited == 1) {
                    return Result.failure(res.exceptionOrNull()!!)
                }
                continue
            }
            val list = res.getOrThrow()
            for (entry in list) {
                if (entry.isDir) {
                    if (depth < maxDepth) {
                        queue.add(entry.path to (depth + 1))
                    }
                } else {
                    collected.add(entry)
                }
            }
        }
        return Result.success(collected)
    }

    fun toMediaItem(sid: String, entry: NasEntry): MediaItem {
        val parentPath = entry.path.substringBeforeLast('/').ifBlank { "/" }
        val folderName = parentPath.substringAfterLast('/').ifBlank { "NAS" }
        val id = -(entry.path.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) })
        return MediaItem(
            id = id,
            uri = Uri.parse(downloadUrl(sid, entry.path)),
            name = entry.name,
            mimeType = entry.mimeType,
            dateAddedSec = entry.modifiedSec,
            dateTakenMs = entry.modifiedSec * 1000L,
            sizeBytes = entry.sizeBytes,
            bucketId = "nas:$parentPath",
            bucketName = folderName,
            isVideo = entry.isVideo,
            relativePath = parentPath,
            thumbUri = Uri.parse(thumbUrl(sid, entry.path, "medium")),
            nasPath = entry.path
        )
    }

    fun createFolder(sid: String, folderPath: String): Result<Unit> {
        val normalized = SyncPrefs.normalizeRemotePath(folderPath)
        val parent = normalized.substringBeforeLast('/').ifBlank { "/" }
        val name = normalized.substringAfterLast('/')
        if (name.isBlank()) return Result.success(Unit)
        val url = "$base/webapi/entry.cgi?api=SYNO.FileStation.CreateFolder&version=2&method=create" +
            "&folder_path=${encode(parent)}" +
            "&name=${encode(name)}" +
            "&force_parent=true" +
            "&_sid=${encode(sid)}"
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optBoolean("success", false)) {
                    Result.success(Unit)
                } else {
                    val code = json.optJSONObject("error")?.optInt("code", -1) ?: -1
                    Result.failure(SynologyApiException(code, "Failed to create $normalized (error $code)"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun thumbUrl(sid: String, path: String, size: String = "medium"): String {
        return "$base/webapi/entry.cgi?api=SYNO.FileStation.Thumb&version=2&method=get" +
            "&path=${encode(path)}" +
            "&size=$size" +
            "&_sid=${encode(sid)}"
    }

    fun downloadUrl(sid: String, path: String): String {
        return "$base/webapi/entry.cgi?api=SYNO.FileStation.Download&version=2&method=download" +
            "&path=${encode(path)}" +
            "&mode=open" +
            "&_sid=${encode(sid)}"
    }

    fun downloadToMediaStore(context: Context, sid: String, entry: NasEntry): Result<Uri> {
        val url = downloadUrl(sid, entry.path)
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("Download failed (HTTP ${resp.code})"))
                }
                val body = resp.body ?: return Result.failure(IllegalStateException("Empty response body"))
                val collection = if (entry.isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val relPath = if (entry.isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/Folio"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/Folio"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, entry.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, entry.mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(collection, values)
                    ?: return Result.failure(IllegalStateException("Could not create local file"))
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    body.byteStream().copyTo(out)
                } ?: return Result.failure(IllegalStateException("Could not write local file"))
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
                Result.success(uri)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun uploadMedia(context: Context, sid: String, item: MediaItem): Result<Unit> {
        val fileBody = object : RequestBody() {
            override fun contentType(): MediaType? = item.mimeType.toMediaTypeOrNull()
            override fun contentLength(): Long = if (item.sizeBytes > 0L) item.sizeBytes else -1L
            override fun writeTo(sink: BufferedSink) {
                context.contentResolver.openInputStream(item.uri)?.use { input ->
                    sink.writeAll(input.source())
                } ?: throw IllegalStateException("Could not read ${item.name}")
            }
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("api", "SYNO.FileStation.Upload")
            .addFormDataPart("version", "2")
            .addFormDataPart("method", "upload")
            .addFormDataPart("path", SyncPrefs.normalizeRemotePath(config.remoteFolder))
            .addFormDataPart("create_parents", "true")
            .addFormDataPart("overwrite", "false")
            .addFormDataPart("file", item.name, fileBody)
            .build()

        val url = "$base/webapi/entry.cgi?_sid=${encode(sid)}"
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
                    else Result.failure(SynologyApiException(code, "Upload failed for ${item.name} (error $code)"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mimeForFileName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic", "heif" -> "image/heif"
            "bmp" -> "image/bmp"
            "dng", "raw" -> "image/x-adobe-dng"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            else -> "application/octet-stream"
        }
    }
}

class SynologySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val config = SyncPrefs.load(applicationContext)
        if (!config.isConfigured) {
            SyncPrefs.setLastStatus(applicationContext, "Sync skipped: configure Synology NAS first")
            return@withContext Result.success()
        }

        val client = SynologyFileStationClient(config)
        var sid = client.login().getOrElse { err ->
            SyncPrefs.setLastStatus(applicationContext, "Login failed: ${err.message}")
            if (config.autoSyncEnabled && config.instantCameraSync) {
                SyncScheduler.scheduleMediaWatcher(applicationContext, config)
            }
            return@withContext Result.retry()
        }

        val allMedia = MediaRepository.loadMedia(applicationContext)
        val uploaded = SyncPrefs.getUploadedIds(applicationContext)
        val minSec = if (config.syncNewOnly && config.syncSinceSec > 0L) config.syncSinceSec else 0L
        val pending = allMedia.filter { item ->
            item.id.toString() !in uploaded && item.dateAddedSec >= minSec
        }

        var successCount = 0
        var failCount = 0
        val total = pending.size
        if (total > 0) {
            val prefix = if (!config.initialUploadDone) "Initial sync" else "Syncing"
            SyncPrefs.setLastStatus(applicationContext, "$prefix: 0/$total uploaded…")
        }
        for ((index, item) in pending.withIndex()) {
            var res = client.uploadMedia(applicationContext, sid, item)
            if (res.isFailure && client.isSessionExpired(res.exceptionOrNull())) {
                val relogin = client.login()
                if (relogin.isSuccess) {
                    sid = relogin.getOrThrow()
                    res = client.uploadMedia(applicationContext, sid, item)
                }
            }
            if (res.isSuccess) {
                SyncPrefs.markUploaded(applicationContext, item.id)
                successCount++
            } else {
                failCount++
            }
            if (total > 1 && (index + 1) % 5 == 0) {
                val prefix = if (!config.initialUploadDone) "Initial sync" else "Syncing"
                SyncPrefs.setLastStatus(applicationContext, "$prefix: $successCount/$total uploaded…")
            }
        }

        if (failCount == 0) {
            SyncPrefs.setInitialUploadDone(applicationContext, true)
        }

        val status = when {
            pending.isEmpty() -> "Up to date"
            failCount > 0 -> "Uploaded $successCount of $total ($failCount failed)"
            else -> "Synced $successCount item(s)"
        }
        SyncPrefs.setLastStatus(applicationContext, status)

        // Re-arm the ContentUri watcher so the next new photo triggers automatically
        if (config.autoSyncEnabled && config.instantCameraSync) {
            SyncScheduler.scheduleMediaWatcher(applicationContext, config)
        }

        if (failCount > 0 && successCount == 0) Result.retry() else Result.success()
    }
}

object SyncScheduler {
    private const val PERIODIC_WORK = "folio_synology_periodic_sync"
    private const val IMMEDIATE_WORK = "folio_synology_immediate_sync"
    private const val CAPTURE_WORK = "folio_synology_capture_sync"
    private const val WATCHER_WORK = "folio_synology_media_watcher"

    private fun networkConstraint(wifiOnly: Boolean): NetworkType =
        if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED

    fun schedule(context: Context, config: SyncConfig) {
        val wm = WorkManager.getInstance(context)
        if (!config.autoSyncEnabled) {
            wm.cancelUniqueWork(PERIODIC_WORK)
            wm.cancelUniqueWork(WATCHER_WORK)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkConstraint(config.wifiOnly))
            .build()
        val request = PeriodicWorkRequestBuilder<SynologySyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)

        if (config.instantCameraSync) {
            scheduleMediaWatcher(context, config)
        } else {
            wm.cancelUniqueWork(WATCHER_WORK)
        }
    }

    fun scheduleMediaWatcher(context: Context, config: SyncConfig) {
        val wm = WorkManager.getInstance(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkConstraint(config.wifiOnly))
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(2, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(10, TimeUnit.SECONDS)
            .build()
        val request = OneTimeWorkRequestBuilder<SynologySyncWorker>()
            .setConstraints(constraints)
            .build()
        wm.enqueueUniqueWork(WATCHER_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun queueCaptureUpload(context: Context) {
        val config = SyncPrefs.load(context)
        if (!config.isConfigured || !config.autoSyncEnabled) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkConstraint(config.wifiOnly))
            .build()
        val request = OneTimeWorkRequestBuilder<SynologySyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(CAPTURE_WORK, ExistingWorkPolicy.REPLACE, request)
        val label = if (config.wifiOnly) "Queued for NAS upload on Wi-Fi" else "Queued for NAS upload"
        SyncPrefs.setLastStatus(context, label)
    }

    fun syncNow(context: Context, respectWifiOnly: Boolean = true) {
        val config = SyncPrefs.load(context)
        val networkType = if (respectWifiOnly) networkConstraint(config.wifiOnly) else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()
        val request = OneTimeWorkRequestBuilder<SynologySyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, request)
        val label = if (respectWifiOnly && config.wifiOnly) {
            "Waiting for Wi-Fi to sync to NAS"
        } else {
            "Syncing to NAS…"
        }
        SyncPrefs.setLastStatus(context, label)
    }
}
