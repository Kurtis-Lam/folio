package com.folio

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun NasBrowserScreen(
    imageLoader: ImageLoader,
    syncVersion: Int = 0,
    onOpenSettings: () -> Unit,
    onTakePhoto: () -> Unit,
    onSavedLocal: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = remember(syncVersion) { SyncPrefs.load(context) }
    val rootPath = remember(config.remoteFolder) { SyncPrefs.normalizeRemotePath(config.remoteFolder) }
    val client = remember(config) { SynologyFileStationClient(config) }

    var currentPath by remember(rootPath) { mutableStateOf(rootPath) }
    var sid by remember(config.serverUrl, config.username, config.password) { mutableStateOf<String?>(null) }
    var entries by remember(rootPath) { mutableStateOf<List<NasEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorCode by remember { mutableStateOf<Int?>(null) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var syncStatus by remember(syncVersion) { mutableStateOf(SyncPrefs.getLastStatus(context)) }

    val canGoUp = currentPath != "/" && currentPath != rootPath
    val folderName = remember(currentPath) {
        if (currentPath == "/") "/" else currentPath.substringAfterLast('/').ifBlank { currentPath }
    }
    val folders = remember(entries) { entries.filter { it.isDir } }
    val mediaEntries = remember(entries) { entries.filter { !it.isDir } }

    fun loadPath(targetPath: String, forceRelogin: Boolean = false) {
        if (!config.isConfigured) return
        scope.launch {
            loading = true
            errorMessage = null
            errorCode = null
            syncStatus = SyncPrefs.getLastStatus(context)
            val result = withContext(Dispatchers.IO) {
                var activeSid = if (forceRelogin) null else sid
                if (activeSid == null) {
                    val loginRes = client.login()
                    activeSid = loginRes.getOrElse { return@withContext Result.failure<Pair<String, List<NasEntry>>>(it) }
                }
                var listRes = client.listFolder(activeSid, targetPath)
                if (listRes.isFailure && client.isSessionExpired(listRes.exceptionOrNull())) {
                    val relogin = client.login()
                    activeSid = relogin.getOrElse { return@withContext Result.failure<Pair<String, List<NasEntry>>>(it) }
                    listRes = client.listFolder(activeSid, targetPath)
                }
                listRes.map { activeSid to it }
            }
            loading = false
            result.onSuccess { (newSid, list) ->
                sid = newSid
                entries = list
                currentPath = targetPath
            }.onFailure { err ->
                errorMessage = err.message ?: "Could not load folder"
                errorCode = (err as? SynologyApiException)?.code
            }
        }
    }

    fun createCurrentFolderAndReload() {
        if (!config.isConfigured) return
        scope.launch {
            loading = true
            errorMessage = null
            errorCode = null
            val res = withContext(Dispatchers.IO) {
                var activeSid = sid
                if (activeSid == null) {
                    val loginRes = client.login()
                    activeSid = loginRes.getOrElse { return@withContext Result.failure<Pair<String, List<NasEntry>>>(it) }
                }
                client.createFolder(activeSid, currentPath).getOrElse {
                    return@withContext Result.failure<Pair<String, List<NasEntry>>>(it)
                }
                client.listFolder(activeSid, currentPath).map { activeSid to it }
            }
            loading = false
            res.onSuccess { (newSid, list) ->
                sid = newSid
                entries = list
                Toast.makeText(context, "Created $currentPath", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                errorMessage = err.message ?: "Could not create folder"
                errorCode = (err as? SynologyApiException)?.code
            }
        }
    }

    LaunchedEffect(config.serverUrl, config.username, config.password, config.remoteFolder, syncVersion) {
        if (config.isConfigured) {
            loadPath(rootPath)
        }
    }

    BackHandler(enabled = viewerIndex == null && canGoUp) {
        val parent = currentPath.substringBeforeLast('/').ifBlank { "/" }
        loadPath(parent)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canGoUp) {
                IconButton(onClick = {
                    val parent = currentPath.substringBeforeLast('/').ifBlank { "/" }
                    loadPath(parent)
                }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Up", tint = FolioText)
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (config.isConfigured) folderName else "Synology NAS",
                    color = FolioText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (config.isConfigured) {
                    Text(
                        currentPath,
                        color = FolioSubtle,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onTakePhoto) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = "Take photo", tint = FolioText)
            }
            if (config.isConfigured) {
                IconButton(onClick = { loadPath(currentPath) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = FolioText)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "NAS settings", tint = FolioText)
                }
            } else {
                Text(
                    "Connect",
                    color = FolioBlue,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenSettings() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (config.isConfigured) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FolioField)
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = FolioBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = syncStatus,
                    color = FolioSubtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Sync",
                    color = FolioBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            SyncScheduler.syncNow(context, respectWifiOnly = true)
                            syncStatus = SyncPrefs.getLastStatus(context)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (!config.isConfigured) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = FolioSubtle,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        "Connect your Synology NAS",
                        color = FolioText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Connect to your Synology NAS to upload all existing photos on first sync and browse them like DS file. New photos you take are automatically synced when on Wi-Fi.",
                        color = FolioSubtle,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = onOpenSettings) {
                        Text("Connect to NAS")
                    }
                }
            }
        } else if (loading && entries.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = FolioBlue)
                    Text("Connecting to NAS…", color = FolioSubtle, fontSize = 13.sp)
                }
            }
        } else if (errorMessage != null && entries.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(48.dp))
                    Text(errorMessage ?: "Connection failed", color = FolioText, fontSize = 14.sp, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (errorCode == 408) {
                            Button(onClick = { createCurrentFolderAndReload() }) {
                                Text("Create Folder")
                            }
                        }
                        Button(onClick = { loadPath(currentPath, forceRelogin = true) }) {
                            Text("Retry")
                        }
                        Button(onClick = onOpenSettings) {
                            Text("Settings")
                        }
                    }
                }
            }
        } else if (entries.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = FolioSubtle, modifier = Modifier.size(48.dp))
                    Text("No photos or folders here", color = FolioSubtle, fontSize = 14.sp)
                }
            }
        } else {
            val activeSid = sid
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (folders.isNotEmpty()) {
                    item(key = "folders-header", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            folders.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(FolioField)
                                        .clickable { loadPath(folder.path) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = FolioBlue,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        folder.name,
                                        color = FolioText,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
                if (mediaEntries.isNotEmpty() && activeSid != null) {
                    item(key = "media-count", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "${mediaEntries.size} ${if (mediaEntries.size == 1) "item" else "items"} on NAS",
                            color = FolioSubtle,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    items(mediaEntries.size, key = { mediaEntries[it].path }) { idx ->
                        val entry = mediaEntries[idx]
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(FolioField)
                                .clickable { viewerIndex = idx }
                        ) {
                            AsyncImage(
                                model = client.thumbUrl(activeSid, entry.path, "medium"),
                                imageLoader = imageLoader,
                                contentDescription = entry.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (entry.isVideo) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99000000)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val openIdx = viewerIndex
    val activeSid = sid
    if (openIdx != null && activeSid != null && openIdx in mediaEntries.indices) {
        NasViewerOverlay(
            entries = mediaEntries,
            initialIndex = openIdx,
            sid = activeSid,
            client = client,
            imageLoader = imageLoader,
            onClose = { viewerIndex = null },
            onSaveLocal = { entry ->
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        client.downloadToMediaStore(context, activeSid, entry)
                    }
                    res.onSuccess {
                        Toast.makeText(context, "Saved ${entry.name} to phone", Toast.LENGTH_SHORT).show()
                        onSavedLocal()
                    }.onFailure { err ->
                        Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@Composable
internal fun NasViewerOverlay(
    entries: List<NasEntry>,
    initialIndex: Int,
    sid: String,
    client: SynologyFileStationClient,
    imageLoader: ImageLoader,
    onClose: () -> Unit,
    onSaveLocal: (NasEntry) -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { entries.size })
    var showInfo by remember { mutableStateOf(false) }
    val current = entries.getOrNull(pagerState.currentPage)

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val entry = entries[page]
            val streamUrl = remember(sid, entry.path) { client.downloadUrl(sid, entry.path) }
            if (entry.isVideo) {
                val isCurrent = page == pagerState.currentPage
                if (isCurrent) {
                    NasVideoPlayer(url = streamUrl)
                } else {
                    AsyncImage(
                        model = client.thumbUrl(sid, entry.path, "large"),
                        imageLoader = imageLoader,
                        contentDescription = entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                AsyncImage(
                    model = streamUrl,
                    imageLoader = imageLoader,
                    contentDescription = entry.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color(0x99000000))
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Close", tint = Color.White)
            }
            Text(
                current?.name.orEmpty(),
                color = Color.White,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Rounded.Info, contentDescription = "Details", tint = Color.White)
            }
        }

        // Bottom overlay
        if (current != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color(0x99000000))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF2A2A2A))
                        .clickable { onSaveLocal(current) }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Save to phone", color = Color.White, fontSize = 14.sp)
                }
            }
        }
    }

    if (showInfo && current != null) {
        val dateText = remember(current.modifiedSec) {
            if (current.modifiedSec > 0L) {
                Instant.ofEpochSecond(current.modifiedSec)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm"))
            } else {
                "Unknown"
            }
        }
        FolioSheet(onDismiss = { showInfo = false }) {
            Text(current.name, color = FolioText, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Text("Path: ${current.path}", color = FolioSubtle, fontSize = 13.sp)
            Text("Size: ${Formatter.formatShortFileSize(context, current.sizeBytes)}", color = FolioSubtle, fontSize = 13.sp)
            Text("Modified: $dateText", color = FolioSubtle, fontSize = 13.sp)
            Text("Stored on NAS (not saved locally)", color = FolioBlue, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(12.dp))
            SheetButton("CLOSE", FolioBlue, Modifier.fillMaxWidth()) { showInfo = false }
        }
    }
}

@Composable
private fun NasVideoPlayer(url: String) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
