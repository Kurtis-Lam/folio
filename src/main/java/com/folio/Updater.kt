package com.folio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

object AppUpdater {

    private const val REPO = "https://github.com/Kurtis-Lam/folio"
    private val client = OkHttpClient()
    private val redirectClient = client.newBuilder().followRedirects(false).build()

    fun currentVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    suspend fun latestVersion(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url("$REPO/releases/latest").head().build()
            redirectClient.newCall(request).execute().use { response ->
                response.header("Location")
                    ?.substringAfterLast("/tag/v", "")
                    ?.takeIf { parse(it) != null }
            }
        }.getOrNull()
    }

    fun isNewer(latest: String, current: String): Boolean {
        val new = parse(latest) ?: return false
        val old = parse(current) ?: return false
        for (i in 0 until maxOf(new.size, old.size)) {
            val difference = new.getOrElse(i) { 0 } - old.getOrElse(i) { 0 }
            if (difference != 0) return difference > 0
        }
        return false
    }

    suspend fun download(context: Context, version: String, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val directory = updateDirectory(context).apply { mkdirs() }
            val target = File(directory, "folio-v$version.apk")
            if (target.exists()) return@withContext target
            directory.listFiles()?.forEach { it.delete() }
            val partial = File(directory, "folio-v$version.part")
            val request = Request.Builder()
                .url("$REPO/releases/download/v$version/folio-v$version-debug.apk")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Download failed (HTTP ${response.code})")
                val body = response.body ?: throw IOException("Download was empty")
                val total = body.contentLength()
                var done = 0L
                body.byteStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
                if (total > 0 && done != total) throw IOException("Download was incomplete")
            }
            if (!partial.renameTo(target)) throw IOException("Could not save the update")
            target
        }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    suspend fun clearDownloads(context: Context) = withContext(Dispatchers.IO) {
        updateDirectory(context).deleteRecursively()
    }

    private fun updateDirectory(context: Context) = File(context.cacheDir, "updates")

    private fun parse(version: String): List<Int>? {
        val parts = version.split(".").map { it.toIntOrNull() }
        return if (parts.any { it == null }) null else parts.filterNotNull()
    }
}

@Composable
fun UpdateGate(owner: LifecycleOwner, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("folio_update", Context.MODE_PRIVATE) }
    val current = remember { AppUpdater.currentVersion(context) }
    var latest by remember { mutableStateOf(prefs.getString("latest", null)) }
    val required = latest?.takeIf { AppUpdater.isNewer(it, current) }

    LaunchedEffect(owner) {
        if (required == null) AppUpdater.clearDownloads(context)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            AppUpdater.latestVersion()?.let {
                latest = it
                prefs.edit().putString("latest", it).apply()
            }
        }
    }

    if (required == null) content() else UpdateScreen(current, required)
}

@Composable
private fun UpdateScreen(current: String, latest: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun downloadAndInstall() {
        if (progress != null) return
        error = null
        progress = 0f
        scope.launch {
            runCatching {
                val apk = AppUpdater.download(context, latest) { progress = it }
                AppUpdater.install(context, apk)
            }.onFailure { error = it.message ?: "Update failed" }
            progress = null
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (context.packageManager.canRequestPackageInstalls()) downloadAndInstall()
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Update required", color = FolioText, fontSize = 28.sp)
        Text(
            "Folio $latest is available. You have $current.",
            color = FolioSubtle,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 32.dp)
        )
        val value = progress
        if (value != null) {
            LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth())
            Text(
                "Downloading ${(value * 100).toInt()}%",
                color = FolioSubtle,
                modifier = Modifier.padding(top = 12.dp)
            )
        } else {
            Button(
                onClick = {
                    if (context.packageManager.canRequestPackageInstalls()) {
                        downloadAndInstall()
                    } else {
                        permissionLauncher.launch(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Update")
            }
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp)
            )
        }
    }
}