package com.folio

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

private sealed interface Page {
    data object Home : Page
    data object OtherAlbums : Page
    data object SortAlbums : Page
    data object Hidden : Page
    data object HiddenVaultSettings : Page
    data object Trash : Page
    data object Settings : Page
    data object Sync : Page
    data object About : Page
    data object Search : Page
    data object People : Page
    data object Categories : Page
    data object Places : Page
    data object Story : Page
    data object Collage : Page

    class SelectCover(val title: String, val albumId: String, val hidden: Boolean = false, val isNas: Boolean = false) : Page

    class Collection(
        val title: String,
        val albumId: String? = null,
        val ids: Set<Long>? = null,
        val hidden: Boolean = false,
        val isNas: Boolean = false
    ) : Page {
        val gridState = LazyGridState()
    }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            val palette = darkColorScheme(
                primary = FolioBlue,
                onPrimary = Color.White,
                secondary = FolioBlue,
                secondaryContainer = Color(0xFF1E3A66),
                onSecondaryContainer = Color.White,
                background = Color.Black,
                onBackground = FolioText,
                surface = Color.Black,
                onSurface = FolioText,
                surfaceVariant = FolioField,
                onSurfaceVariant = FolioSubtle,
                surfaceContainerLow = FolioField,
                surfaceContainer = Color(0xFF222222),
                surfaceContainerHigh = Color(0xFF222222),
                surfaceContainerHighest = Color(0xFF262626)
            )
            MaterialTheme(colorScheme = palette) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    UpdateGate(owner = this) {
                        FolioApp(activity = this)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolioApp(activity: FragmentActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            add(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }.toTypedArray()
    }

    var hasPermissions by remember {
        mutableStateOf(
            requiredPermissions.any { perm ->
                perm != Manifest.permission.ACCESS_MEDIA_LOCATION &&
                    ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    var allMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var trashedMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var hiddenBuckets by remember { mutableStateOf(HiddenVault.getHiddenBuckets(context)) }
    var hiddenMediaIds by remember { mutableStateOf(HiddenVault.getHiddenMediaIds(context)) }
    var aiIndex by remember { mutableStateOf(AiIndexRepository.loadCached(context)) }
    var isIndexingAi by remember { mutableStateOf(false) }
    var aiProgressText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(MainTab.ALBUMS) }
    var isNasConfigured by remember { mutableStateOf(SyncPrefs.load(context).isConfigured) }
    var nasSid by remember { mutableStateOf<String?>(null) }
    var nasMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var nasEntries by remember { mutableStateOf<List<NasEntry>>(emptyList()) }
    var nasEntriesById by remember { mutableStateOf<Map<Long, NasEntry>>(emptyMap()) }
    var nasLoading by remember { mutableStateOf(false) }
    var nasError by remember { mutableStateOf<String?>(null) }
    var nasViewer by remember { mutableStateOf<Pair<List<NasEntry>, Int>?>(null) }
    var syncVersion by remember { mutableIntStateOf(0) }
    val pages = remember { mutableStateListOf<Page>() }
    var viewer by remember { mutableStateOf<ViewerSession?>(null) }
    var viewerFocus by remember { mutableStateOf<Long?>(null) }
    var editItem by remember { mutableStateOf<MediaItem?>(null) }
    var videoSeed by remember { mutableStateOf<List<MediaItem>?>(null) }
    var shareItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var compareItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var createSeed by remember { mutableStateOf<List<Long>>(emptyList()) }
    var pendingDelete by remember { mutableStateOf<List<MediaItem>?>(null) }
    var pendingPurge by remember { mutableStateOf<List<MediaItem>?>(null) }
    var accessRequest by remember { mutableStateOf<List<MediaItem>?>(null) }
    var awaitingAccess by remember { mutableStateOf<List<MediaItem>?>(null) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pendingVaultAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var vaultPinVersion by remember { mutableIntStateOf(0) }

    val selectedIds = remember { mutableStateListOf<Long>() }

    val uiPrefs = remember { context.getSharedPreferences("folio_ui", Context.MODE_PRIVATE) }
    var albumColumns by remember { mutableIntStateOf(uiPrefs.getInt("album_columns", 2)) }
    var albumOrderVersion by remember { mutableIntStateOf(0) }
    var albumCoverVersion by remember { mutableIntStateOf(0) }
    var albumSortVersion by remember { mutableIntStateOf(0) }
    var sortSheetAlbumId by remember { mutableStateOf<String?>(null) }
    var pendingHideAlbum by remember { mutableStateOf<MediaAlbum?>(null) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf<String?>(null) }
    var pendingMove by remember { mutableStateOf<Pair<String, List<Uri>>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val photosGridState = rememberLazyGridState()
    val albumsGridState = rememberLazyGridState()
    val otherAlbumsGridState = rememberLazyGridState()
    val sortListState = rememberLazyListState()
    val discoverListState = rememberLazyListState()

    fun reloadAll() {
        scope.launch {
            isLoading = true
            allMedia = MediaRepository.loadMedia(context)
            trashedMedia = MediaRepository.loadTrashed(context)
            hiddenBuckets = HiddenVault.getHiddenBuckets(context)
            hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
            isLoading = false
        }
    }

    fun reloadNas() {
        val cfg = SyncPrefs.load(context)
        if (!cfg.isConfigured) {
            nasSid = null
            nasMedia = emptyList()
            nasEntries = emptyList()
            nasEntriesById = emptyMap()
            nasError = null
            return
        }
        scope.launch {
            nasLoading = true
            nasError = null
            val client = SynologyFileStationClient(cfg)
            val result = withContext(Dispatchers.IO) {
                var activeSid = nasSid
                if (activeSid == null) {
                    activeSid = client.login().getOrElse { return@withContext Result.failure<Pair<String, List<NasEntry>>>(it) }
                }
                var listRes = client.listMediaRecursive(activeSid, cfg.remoteFolder)
                if (listRes.isFailure && client.isSessionExpired(listRes.exceptionOrNull())) {
                    activeSid = client.login().getOrElse { return@withContext Result.failure<Pair<String, List<NasEntry>>>(it) }
                    listRes = client.listMediaRecursive(activeSid, cfg.remoteFolder)
                }
                listRes.map { activeSid to it }
            }
            nasLoading = false
            result.onSuccess { (activeSid, list) ->
                val sorted = list.sortedByDescending { it.modifiedSec }
                val items = sorted.map { client.toMediaItem(activeSid, it) }
                val entryMap = HashMap<Long, NasEntry>(sorted.size)
                items.forEachIndexed { idx, item -> entryMap[item.id] = sorted[idx] }
                nasSid = activeSid
                nasEntries = sorted
                nasMedia = items
                nasEntriesById = entryMap
                nasError = null
            }.onFailure { err ->
                nasError = err.message ?: "Could not load NAS photos"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.entries.any { (k, v) ->
            k != Manifest.permission.ACCESS_MEDIA_LOCATION && v
        }
        hasPermissions = granted
        if (granted) reloadAll()
    }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) {
        reloadAll()
    }

    val writeAccessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val move = pendingMove
        pendingMove = null
        if (result.resultCode == Activity.RESULT_OK && move != null) {
            scope.launch {
                val moved = MediaRepository.moveToAlbum(context, move.second, move.first)
                Toast.makeText(context, "Moved $moved item(s) to ${move.first}", Toast.LENGTH_SHORT).show()
                reloadAll()
            }
        }
    }

    fun launchIntentSender(sender: IntentSender?) {
        if (sender != null) {
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { saved ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        if (saved && uri != null) {
            reloadAll()
            val cfg = SyncPrefs.load(context)
            if (cfg.isConfigured && cfg.autoSyncEnabled) {
                SyncScheduler.queueCaptureUpload(context)
                val msg = if (cfg.wifiOnly) {
                    "Saved locally • Queued for NAS upload (Wi-Fi)"
                } else {
                    "Saved locally • Queued for NAS upload"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Saved locally", Toast.LENGTH_SHORT).show()
            }
        } else if (uri != null) {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    fun launchCameraCapture() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_$stamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Folio")
        }
        val uri = runCatching {
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull()
        if (uri != null) {
            pendingCaptureUri = uri
            takePhotoLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Could not create photo file", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(hasPermissions) {
        if (hasPermissions) {
            reloadAll()
            val cfg = SyncPrefs.load(context)
            isNasConfigured = cfg.isConfigured
            if (cfg.isConfigured && cfg.autoSyncEnabled) {
                SyncScheduler.schedule(context, cfg)
                if (!cfg.initialUploadDone) {
                    SyncScheduler.syncNow(context, respectWifiOnly = cfg.wifiOnly)
                }
            }
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    LaunchedEffect(isNasConfigured, syncVersion) {
        if (isNasConfigured) {
            reloadNas()
        }
    }

    val visibleMedia = remember(allMedia, hiddenBuckets, hiddenMediaIds) {
        allMedia.filterNot { HiddenVault.isItemHidden(it, hiddenBuckets, hiddenMediaIds) }
    }
    val hiddenMedia = remember(allMedia, hiddenBuckets, hiddenMediaIds) {
        allMedia.filter { HiddenVault.isItemHidden(it, hiddenBuckets, hiddenMediaIds) }
    }
    val albumSections = remember(visibleMedia) { buildAlbumSections(visibleMedia) }
    val orderedSections = remember(albumSections, albumOrderVersion, albumCoverVersion) {
        AlbumPrefs.apply(uiPrefs, albumSections)
    }
    val nasAlbumSections = remember(nasMedia) { buildAlbumSections(nasMedia) }
    val orderedNasSections = remember(nasAlbumSections, albumOrderVersion, albumCoverVersion) {
        AlbumPrefs.apply(uiPrefs, nasAlbumSections)
    }

    val mediaById = remember(allMedia) { allMedia.associateBy { it.id } }

    fun exitSelection() {
        selecting = false
        selectedIds.clear()
    }

    fun open(page: Page) {
        exitSelection()
        pages.add(page)
    }

    fun back() {
        exitSelection()
        if (pages.isNotEmpty()) {
            if (pages.removeAt(pages.lastIndex) is Page.Collection) newAlbumName = null
        }
    }

    fun openCollection(title: String, albumId: String? = null, ids: Set<Long>? = null) {
        open(Page.Collection(title, albumId, ids))
    }

    fun openAlbum(album: MediaAlbum) {
        openCollection(album.name, albumId = album.bucketId)
    }

    fun openViewer(list: List<MediaItem>, index: Int, slideshow: Boolean = false) {
        if (index in list.indices) {
            viewerFocus = null
            viewer = ViewerSession(list.map { it.id }, list[index].id, slideshow)
        }
    }

    fun openPreview(list: List<MediaItem>, index: Int) {
        if (index in list.indices) {
            viewerFocus = null
            viewer = ViewerSession(list.map { it.id }, list[index].id, preview = true)
        }
    }

    fun toggleSelected(id: Long) {
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
    }

    fun startSelecting(id: Long) {
        selecting = true
        if (id !in selectedIds) selectedIds.add(id)
    }

    fun selectAll(list: List<MediaItem>) {
        val all = list.map { it.id }
        val complete = selectedIds.size == all.size
        selectedIds.clear()
        if (!complete) selectedIds.addAll(all)
    }

    fun selectedMedia(): List<MediaItem> {
        val ids = selectedIds.toHashSet()
        return visibleMedia.filter { it.id in ids }
    }

    fun canManageMedia(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(context)

    fun manageMediaIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:${context.packageName}"))

    fun performTrash(items: List<MediaItem>) {
        launchIntentSender(MediaRepository.createTrashIntentSender(context, items.map { it.uri }, true))
        exitSelection()
    }

    fun requestDelete(items: List<MediaItem>) {
        val batch = items.take(2000)
        when {
            batch.isEmpty() -> Unit
            canManageMedia() -> pendingDelete = batch
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !uiPrefs.getBoolean("asked_manage_media", false) -> accessRequest = batch
            else -> performTrash(batch)
        }
    }

    val manageMediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val waiting = awaitingAccess
        awaitingAccess = null
        if (waiting != null) {
            if (canManageMedia()) pendingDelete = waiting else performTrash(waiting)
        }
    }

    fun shareSelected() {
        val chosen = selectedMedia()
        if (chosen.size > SHARE_LIMIT) {
            Toast.makeText(context, "You can share up to $SHARE_LIMIT items at once", Toast.LENGTH_SHORT).show()
        } else if (chosen.isNotEmpty()) {
            shareItems = chosen
        }
    }

    fun compareSelected() {
        val chosen = selectedMedia()
        if (chosen.size !in 2..4 || chosen.any { it.isVideo }) {
            Toast.makeText(context, "Select 2 to 4 photos to compare", Toast.LENGTH_SHORT).show()
        } else {
            compareItems = chosen
        }
    }

    fun createFromSelected(page: Page) {
        val photos = selectedMedia().filterNot { it.isVideo }
        if (photos.size < 2) {
            Toast.makeText(context, "Select at least 2 photos", Toast.LENGTH_SHORT).show()
        } else {
            createSeed = photos.map { it.id }
            open(page)
        }
    }

    fun favouriteSelected() {
        val uris = selectedMedia().take(2000).map { it.uri }
        launchIntentSender(MediaRepository.createFavoriteIntentSender(context, uris, true))
        exitSelection()
    }

    fun moveSelected(name: String) {
        val uris = selectedMedia().take(2000).map { it.uri }
        val sender = MediaRepository.createWriteIntentSender(context, uris) ?: return
        pendingMove = name to uris
        writeAccessLauncher.launch(IntentSenderRequest.Builder(sender).build())
        exitSelection()
    }

    fun openExternalEditor(item: MediaItem) {
        when (HuaweiEditorBridge.launchEditor(context, item)) {
            EditorLaunchResult.UNAVAILABLE ->
                Toast.makeText(context, "No other editor installed", Toast.LENGTH_SHORT).show()
            else -> Unit
        }
    }

    fun hideSelected() {
        val chosen = visibleMedia.filter { it.id in selectedIds }
        chosen.forEach { HiddenVault.toggleMediaHidden(context, it.id) }
        hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
        exitSelection()
        Toast.makeText(context, "Moved ${chosen.size} item(s) to Hidden items", Toast.LENGTH_SHORT).show()
    }

    fun performHideAlbum(album: MediaAlbum) {
        HiddenVault.toggleAlbumHidden(context, album.bucketId)
        hiddenBuckets = HiddenVault.getHiddenBuckets(context)
        if ((pages.lastOrNull() as? Page.Collection)?.albumId == album.bucketId) {
            back()
        }
        Toast.makeText(context, "Hidden album '${album.name}'", Toast.LENGTH_SHORT).show()
    }

    fun requestHideAlbum(album: MediaAlbum) {
        if (HiddenVault.shouldSkipHideAlbumConfirm(context)) {
            performHideAlbum(album)
        } else {
            pendingHideAlbum = album
        }
    }

    fun authenticateVault(titleOverride: String? = null, onUnlocked: () -> Unit) {
        pendingVaultAction = onUnlocked
        HiddenVault.authenticate(
            activity = activity,
            titleOverride = titleOverride,
            onSuccess = {
                pendingVaultAction = null
                onUnlocked()
            },
            onFallbackPin = { showPinDialog = true },
            onFingerprintChanged = {
                Toast.makeText(
                    context,
                    "Enrolled fingerprints changed. Enter Vault PIN to unlock.",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    fun moveSelectedToNewAlbum() {
        val name = newAlbumName ?: return
        val uris = visibleMedia.filter { it.id in selectedIds }.map { it.uri }
        val sender = MediaRepository.createWriteIntentSender(context, uris) ?: return
        pendingMove = name to uris
        writeAccessLauncher.launch(IntentSenderRequest.Builder(sender).build())
        back()
    }

    fun runIndexing() {
        if (isIndexingAi) return
        scope.launch {
            isIndexingAi = true
            aiProgressText = "Analyzing photos..."
            aiIndex = AiIndexRepository.indexPhotos(context, visibleMedia) { done, total ->
                aiProgressText = "Analyzing $done / $total photos..."
            }
            isIndexingAi = false
            aiProgressText = ""
        }
    }

    fun openHiddenItems() {
        if (hiddenMedia.isEmpty() && hiddenBuckets.isEmpty() && !HiddenVault.hasPin(context)) {
            open(Page.Hidden)
            return
        }
        authenticateVault { open(Page.Hidden) }
    }

    fun editMedia(item: MediaItem) {
        if (item.isVideo) videoSeed = listOf(item) else editItem = item
    }

    fun createVideoFromSelected() {
        videoSeed = selectedMedia()
        exitSelection()
    }

    BackHandler(enabled = pages.isNotEmpty() || selecting) {
        if (selecting && newAlbumName == null) exitSelection() else back()
    }

    if (showNewAlbumDialog) {
        val taken = albumSections.values.flatten().map { it.name }.toSet()
        NewAlbumDialog(
            suggestedName = generateSequence(1) { it + 1 }.map { "New album $it" }.first { it !in taken },
            onDismiss = { showNewAlbumDialog = false },
            onCreate = { name ->
                showNewAlbumDialog = false
                newAlbumName = name
                openCollection("All photos", albumId = ALL_PHOTOS_ALBUM_ID)
                selecting = true
            }
        )
    }

    if (showPinDialog) {
        PinVaultDialog(
            hasExistingPin = HiddenVault.hasPin(context),
            onDismiss = {
                showPinDialog = false
                pendingVaultAction = null
            },
            onAuthenticated = { pin ->
                val action = pendingVaultAction
                if (!HiddenVault.hasPin(context)) {
                    HiddenVault.setPin(context, pin)
                    vaultPinVersion++
                    showPinDialog = false
                    pendingVaultAction = null
                    action?.invoke()
                } else if (HiddenVault.verifyPin(context, pin)) {
                    showPinDialog = false
                    pendingVaultAction = null
                    action?.invoke()
                } else {
                    Toast.makeText(context, "Incorrect Vault PIN", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showPinSetupDialog) {
        PinVaultDialog(
            hasExistingPin = false,
            titleOverride = if (HiddenVault.hasPin(context)) "Set New Vault PIN" else "Create Hidden Vault PIN",
            onDismiss = { showPinSetupDialog = false },
            onAuthenticated = { pin ->
                HiddenVault.setPin(context, pin)
                vaultPinVersion++
                showPinSetupDialog = false
                Toast.makeText(context, "Vault PIN updated", Toast.LENGTH_SHORT).show()
            }
        )
    }

    pendingHideAlbum?.let { album ->
        HideAlbumConfirmSheet(
            onDismiss = { pendingHideAlbum = null },
            onConfirm = { dontRemind ->
                if (dontRemind) {
                    HiddenVault.setSkipHideAlbumConfirm(context, true)
                }
                pendingHideAlbum = null
                performHideAlbum(album)
            }
        )
    }

    sortSheetAlbumId?.let { albumId ->
        val currentSort = remember(albumId, albumSortVersion) { AlbumPrefs.sortSpec(uiPrefs, albumId) }
        SortBySheet(
            current = currentSort,
            onDismiss = { sortSheetAlbumId = null },
            onSelect = { spec ->
                AlbumPrefs.setSortSpec(uiPrefs, albumId, spec)
                albumSortVersion++
            },
            onReset = {
                AlbumPrefs.resetSortSpec(uiPrefs, albumId)
                albumSortVersion++
            }
        )
    }

    if (!hasPermissions) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Welcome to Folio", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Grant media access to browse photos, run on-device AI search & face grouping, view maps, create collages/movies, and sync with Synology Drive.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = { permissionLauncher.launch(requiredPermissions) }) {
                    Text("Grant Media Access")
                }
            }
        }
        return
    }

    if (!isNasConfigured) {
        SyncSettingsScreen(
            onBack = null,
            embedded = false,
            onSaved = {
                syncVersion++
                isNasConfigured = SyncPrefs.load(context).isConfigured
                if (isNasConfigured) {
                    reloadNas()
                }
            }
        )
        return
    }

    val settingsEntry: Pair<String, () -> Unit> = "Settings" to { open(Page.Settings) }
    val aboutEntry: Pair<String, () -> Unit> = "About" to { open(Page.About) }
    val openSearch = {
        searchQuery = ""
        open(Page.Search)
    }

    val selectionBar: @Composable () -> Unit = {
        val any = selectedIds.isNotEmpty()
        ActionBar(
            listOf(
                BarAction(Glyph.SHARE, "Share", enabled = any, onClick = { shareSelected() }),
                BarAction(Glyph.COMPARE, "Compare", enabled = any, onClick = { compareSelected() }),
                BarAction(
                    Glyph.CREATE,
                    "Create",
                    enabled = any,
                    menu = listOf(
                        "Video" to { createVideoFromSelected() },
                        "Collage" to { createFromSelected(Page.Collage) },
                        "Story" to { createFromSelected(Page.Story) }
                    )
                ),
                BarAction(Glyph.TRASH, "Delete", enabled = any, onClick = { requestDelete(selectedMedia()) }),
                BarAction(
                    Glyph.MORE,
                    "More",
                    enabled = any,
                    menu = listOf(
                        "Add to favourites" to { favouriteSelected() },
                        "Move to album" to { showMoveDialog = true },
                        "Hide" to { hideSelected() }
                    )
                )
            )
        )
    }

    val home: @Composable () -> Unit = {
        Scaffold(
            containerColor = Color.Black,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (selecting) {
                    selectionBar()
                } else {
                    FolioBottomBar(selected = activeTab) { tab -> activeTab = tab }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (isLoading && allMedia.isEmpty()) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else {
                    when (activeTab) {
                        MainTab.PHOTOS -> Column(modifier = Modifier.fillMaxSize()) {
                            val collapsed by remember { derivedStateOf { photosGridState.firstVisibleItemIndex > 0 } }
                            if (selecting) {
                                SelectionHeader(selectedIds.size, { exitSelection() }, { selectAll(visibleMedia) })
                            } else {
                                HeaderBar(title = if (collapsed) "Photos" else "", titleSize = 26.sp) {
                                    IconButton(onClick = { launchCameraCapture() }) {
                                        Icon(Icons.Rounded.CameraAlt, contentDescription = "Take photo", tint = FolioText)
                                    }
                                    HeaderAction(Glyph.PIN, "Map") { open(Page.Places) }
                                    OverflowMenu(
                                        listOf(
                                            "Slideshow" to { openViewer(visibleMedia, 0, true) },
                                            settingsEntry,
                                            aboutEntry
                                        )
                                    )
                                }
                            }
                            PhotosGrid(
                                items = visibleMedia,
                                state = photosGridState,
                                selectedIds = selectedIds,
                                imageLoader = imageLoader,
                                onSearch = openSearch,
                                onTap = { idx ->
                                    if (selecting) toggleSelected(visibleMedia[idx].id)
                                    else openViewer(visibleMedia, idx)
                                },
                                onLongPress = { startSelecting(it.id) },
                                modifier = Modifier.weight(1f),
                                selecting = selecting,
                                onExpand = { openPreview(visibleMedia, it) }
                            )
                        }
                        MainTab.ALBUMS -> AlbumsScreen(
                            sections = orderedNasSections,
                            trashCount = trashedMedia.size,
                            state = albumsGridState,
                            columns = albumColumns,
                            imageLoader = imageLoader,
                            menu = listOf(
                                "Refresh NAS" to { reloadNas() },
                                "Sort albums" to { open(Page.SortAlbums) },
                                "Hidden items" to { openHiddenItems() },
                                settingsEntry,
                                aboutEntry
                            ),
                            onNewAlbum = { showNewAlbumDialog = true },
                            onToggleColumns = {
                                albumColumns = if (albumColumns == 2) 3 else 2
                                uiPrefs.edit().putInt("album_columns", albumColumns).apply()
                            },
                            onSearch = openSearch,
                            onOpenAlbum = { album ->
                                open(Page.Collection(album.name, albumId = album.bucketId, isNas = true))
                            },
                            onChangeCover = { album ->
                                open(Page.SelectCover(album.name, album.bucketId, isNas = true))
                            },
                            onHideAlbum = { requestHideAlbum(it) },
                            onOpenOthers = { open(Page.OtherAlbums) },
                            onOpenTrash = { open(Page.Trash) },
                            statusText = when {
                                nasLoading && nasMedia.isEmpty() -> "Loading photos from NAS…"
                                nasError != null -> nasError
                                else -> null
                            },
                            onStatusClick = if (nasError != null) ({ reloadNas() }) else null
                        )
                        MainTab.NAS -> SyncSettingsScreen(
                            onBack = null,
                            embedded = true,
                            onSaved = {
                                syncVersion++
                                isNasConfigured = SyncPrefs.load(context).isConfigured
                                if (isNasConfigured) {
                                    reloadNas()
                                }
                            }
                        )
                        MainTab.DISCOVER -> DiscoverScreen(
                            media = visibleMedia,
                            aiIndex = aiIndex,
                            scanStatus = if (isIndexingAi) aiProgressText else null,
                            state = discoverListState,
                            imageLoader = imageLoader,
                            menu = listOf("Scan photos" to { runIndexing() }, settingsEntry, aboutEntry),
                            onSearch = openSearch,
                            onStory = {
                                createSeed = emptyList()
                                open(Page.Story)
                            },
                            onClip = { videoSeed = emptyList() },
                            onCollage = {
                                createSeed = emptyList()
                                open(Page.Collage)
                            },
                            onScan = { runIndexing() },
                            onPeople = { open(Page.People) },
                            onPlaces = { open(Page.Places) },
                            onCategories = { open(Page.Categories) },
                            onPerson = { openCollection(it.name, ids = it.mediaIds.toSet()) },
                            onGroup = { group -> openCollection(group.name, ids = group.items.map { it.id }.toSet()) }
                        )
                    }
                }
            }
        }
    }

    val collection: @Composable (Page.Collection) -> Unit = { page ->
        val sourceMedia = when {
            page.isNas -> nasMedia
            page.hidden -> hiddenMedia
            else -> visibleMedia
        }
        val sortKey = page.albumId ?: "collection:${page.title}"
        val sortSpec = remember(sortKey, albumSortVersion) { AlbumPrefs.sortSpec(uiPrefs, sortKey) }
        val showDate = remember(sortKey, albumSortVersion) { AlbumPrefs.showDate(uiPrefs, sortKey) }
        val rawItems = when {
            page.ids != null -> sourceMedia.filter { it.id in page.ids }
            page.albumId == ALL_PHOTOS_ALBUM_ID -> sourceMedia
            page.albumId == VIDEOS_ALBUM_ID -> sourceMedia.filter { it.isVideo }
            page.albumId == FAVOURITES_ALBUM_ID -> sourceMedia.filter { it.isFavorite }
            else -> sourceMedia.filter { it.bucketId == page.albumId }
        }
        val collectionItems = remember(rawItems, sortSpec) { sortSpec.sort(rawItems) }
        val isRealAlbum = page.albumId != null && !page.albumId.startsWith("folio:") && !page.isNas
        val picking = newAlbumName != null
        fun openItemAt(idx: Int) {
            if (page.isNas) {
                val mapped = collectionItems.mapNotNull { nasEntriesById[it.id] }
                val targetItem = collectionItems.getOrNull(idx)
                val targetEntry = targetItem?.let { nasEntriesById[it.id] }
                val entryIdx = if (targetEntry != null) mapped.indexOf(targetEntry).coerceAtLeast(0) else 0
                if (mapped.isNotEmpty()) {
                    nasViewer = mapped to entryIdx
                }
            } else {
                openViewer(collectionItems, idx)
            }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            if (picking) {
                HeaderBar(
                    title = if (selectedIds.isEmpty()) "Select for $newAlbumName" else "${selectedIds.size} selected",
                    navigation = { HeaderAction(Glyph.CLOSE, "Cancel") { back() } }
                ) {
                    if (selectedIds.isNotEmpty()) {
                        HeaderAction(Glyph.CHECK, "Move to album") { moveSelectedToNewAlbum() }
                    }
                }
            } else if (selecting) {
                SelectionHeader(selectedIds.size, { exitSelection() }, { selectAll(collectionItems) })
            } else {
                val menuItems = buildList<Pair<String, () -> Unit>> {
                    add("Sort" to { sortSheetAlbumId = sortKey })
                    if (page.albumId != null) {
                        add("Change album cover" to {
                            open(Page.SelectCover(page.title, page.albumId, hidden = page.hidden, isNas = page.isNas))
                        })
                    }
                    if (isRealAlbum && !page.hidden) {
                        add("Hide this album" to {
                            requestHideAlbum(
                                MediaAlbum(
                                    bucketId = page.albumId!!,
                                    name = page.title,
                                    coverUri = collectionItems.firstOrNull()?.uri ?: Uri.EMPTY,
                                    count = collectionItems.size,
                                    items = collectionItems
                                )
                            )
                        })
                    }
                    add(
                        (if (showDate) "Hide date" else "Show date") to {
                            AlbumPrefs.setShowDate(uiPrefs, sortKey, !showDate)
                            albumSortVersion++
                        }
                    )
                    if (!page.isNas) {
                        add("Slideshow" to { openViewer(collectionItems, 0, true) })
                    }
                    add("Refresh" to { if (page.isNas) reloadNas() else reloadAll() })
                }
                BackHeader(page.title, { back() }) {
                    OverflowMenu(menuItems)
                }
            }
            val canGroupByDate = showDate && (sortSpec.by == AlbumSortBy.TIME_SHOT || sortSpec.by == AlbumSortBy.TIME_CREATED)
            if (canGroupByDate) {
                val sections = remember(collectionItems, sortSpec.by) {
                    buildDaySections(collectionItems, useDateAdded = sortSpec.by == AlbumSortBy.TIME_CREATED)
                }
                Box(
                    modifier = Modifier.weight(1f).then(
                        if (selecting && !picking) Modifier else Modifier.navigationBarsPadding()
                    )
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        state = page.gridState,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        sections.forEach { section ->
                            item(key = "day-${section.day}", span = { GridItemSpan(maxLineSpan) }) {
                                DayHeader(section)
                            }
                            items(section.items.size, key = { section.items[it].id }) { offset ->
                                val item = section.items[offset]
                                val idx = section.start + offset
                                MediaThumb(
                                    item = item,
                                    imageLoader = imageLoader,
                                    selected = item.id in selectedIds,
                                    onClick = {
                                        if (selecting) toggleSelected(item.id)
                                        else openItemAt(idx)
                                    },
                                    onLongClick = { if (!page.isNas) startSelecting(item.id) },
                                    modifier = Modifier.animateItem(),
                                    selecting = selecting,
                                    onExpand = if (page.isNas) null else ({ openPreview(collectionItems, idx) })
                                )
                            }
                        }
                    }
                    FastScroller(state = page.gridState, itemCount = collectionItems.size + sections.size)
                }
            } else {
                MediaGrid(
                    items = collectionItems,
                    state = page.gridState,
                    selectedIds = selectedIds,
                    imageLoader = imageLoader,
                    onTap = { idx ->
                        if (selecting) toggleSelected(collectionItems[idx].id)
                        else openItemAt(idx)
                    },
                    onLongPress = { if (!page.isNas) startSelecting(it.id) },
                    modifier = Modifier.weight(1f).then(
                        if (selecting && !picking) Modifier else Modifier.navigationBarsPadding()
                    ),
                    selecting = selecting,
                    onExpand = if (page.isNas) null else ({ openPreview(collectionItems, it) })
                )
            }
            if (selecting && !picking) selectionBar()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = pages.size to (pages.lastOrNull() ?: Page.Home),
        transitionSpec = {
            if (targetState.first >= initialState.first) {
                slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 4 }
            } else {
                (slideInHorizontally { -it / 4 } togetherWith slideOutHorizontally { it })
                    .apply { targetContentZIndex = -1f }
            }
        },
        label = "page"
    ) { (_, page) ->
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            when (page) {
                Page.Home -> home()
                is Page.Collection -> collection(page)
                is Page.SelectCover -> {
                    val sourceMedia = when {
                        page.isNas -> nasMedia
                        page.hidden -> hiddenMedia
                        else -> visibleMedia
                    }
                    val albumItems = when (page.albumId) {
                        ALL_PHOTOS_ALBUM_ID -> sourceMedia
                        VIDEOS_ALBUM_ID -> sourceMedia.filter { it.isVideo }
                        FAVOURITES_ALBUM_ID -> sourceMedia.filter { it.isFavorite }
                        else -> sourceMedia.filter { it.bucketId == page.albumId }
                    }.sortedByDescending { it.timeMs }
                    val savedCover = remember(page.albumId, albumCoverVersion) {
                        AlbumPrefs.customCover(uiPrefs, page.albumId)
                    }
                    val currentCover = albumItems.firstOrNull { it.uri.toString() == savedCover }?.uri
                        ?: albumItems.firstOrNull()?.uri
                    SelectAlbumCoverScreen(
                        items = albumItems,
                        currentCoverUri = currentCover,
                        imageLoader = imageLoader,
                        onBack = { back() },
                        onSelect = { item ->
                            AlbumPrefs.setCustomCover(uiPrefs, page.albumId, item.uri)
                            albumCoverVersion++
                            Toast.makeText(context, "Album cover updated", Toast.LENGTH_SHORT).show()
                            back()
                        },
                        onReset = {
                            AlbumPrefs.clearCustomCover(uiPrefs, page.albumId)
                            albumCoverVersion++
                            Toast.makeText(context, "Album cover reset to latest", Toast.LENGTH_SHORT).show()
                            back()
                        }
                    )
                }
                Page.OtherAlbums -> OtherAlbumsScreen(
                    albums = orderedNasSections[AlbumSection.OTHERS].orEmpty(),
                    state = otherAlbumsGridState,
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onOpenAlbum = { album ->
                        open(Page.Collection(album.name, albumId = album.bucketId, isNas = true))
                    },
                    onChangeCover = { album ->
                        open(Page.SelectCover(album.name, album.bucketId, isNas = true))
                    },
                    onHideAlbum = { requestHideAlbum(it) }
                )
                Page.SortAlbums -> SortAlbumsScreen(
                    sections = orderedNasSections,
                    state = sortListState,
                    imageLoader = imageLoader,
                    orders = AlbumSection.entries.associateWith { AlbumPrefs.order(uiPrefs, it) },
                    onOrder = { section, order ->
                        AlbumPrefs.setOrder(uiPrefs, section, order)
                        albumOrderVersion++
                    },
                    onReorder = { section, ids ->
                        AlbumPrefs.saveCustom(uiPrefs, section, ids)
                        albumOrderVersion++
                    },
                    onReset = {
                        AlbumPrefs.reset(uiPrefs)
                        albumOrderVersion++
                    },
                    onBack = { back() }
                )
                Page.Hidden -> {
                    val hiddenAlbums = remember(allMedia, hiddenBuckets, albumCoverVersion) {
                        MediaRepository.groupAlbums(allMedia)
                            .filter { it.bucketId in hiddenBuckets }
                            .map { AlbumPrefs.applyCover(uiPrefs, it) }
                    }
                    HiddenItemsScreen(
                        media = hiddenMedia,
                        albums = hiddenAlbums,
                        imageLoader = imageLoader,
                        onBack = { back() },
                        onOpenAlbum = { album ->
                            val openHidden = {
                                open(Page.Collection(album.name, albumId = album.bucketId, hidden = true))
                            }
                            if (HiddenVault.isLockPerAlbumEnabled(context)) {
                                authenticateVault("Unlock ${album.name}") { openHidden() }
                            } else {
                                openHidden()
                            }
                        },
                        onUnhideAlbum = { bucketId ->
                            HiddenVault.toggleAlbumHidden(context, bucketId)
                            hiddenBuckets = HiddenVault.getHiddenBuckets(context)
                        },
                        onOpenMedia = { openViewer(hiddenMedia, it) },
                        onOpenVaultSettings = { open(Page.HiddenVaultSettings) }
                    )
                }
                Page.HiddenVaultSettings -> HiddenVaultSettingsScreen(
                    pinVersion = vaultPinVersion,
                    onBack = { back() },
                    onSetupOrChangePin = { showPinSetupDialog = true }
                )
                Page.Trash -> RecentlyDeletedScreen(
                    trashed = trashedMedia,
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onRestore = { list ->
                        launchIntentSender(MediaRepository.createTrashIntentSender(context, list.take(2000).map { it.uri }, false))
                    },
                    onDelete = { list ->
                        if (canManageMedia()) {
                            pendingPurge = list.take(2000)
                        } else {
                            launchIntentSender(MediaRepository.createDeleteIntentSender(context, list.take(2000).map { it.uri }))
                        }
                    }
                )
                Page.Settings -> SettingsScreen(
                    onBack = { back() },
                    entries = listOfNotNull(
                        "Hidden vault lock" to {
                            if (HiddenVault.hasPin(context) || hiddenMedia.isNotEmpty() || hiddenBuckets.isNotEmpty()) {
                                authenticateVault("Verify identity") { open(Page.HiddenVaultSettings) }
                            } else {
                                open(Page.HiddenVaultSettings)
                            }
                        },
                        "Synology Drive sync" to { open(Page.Sync) },
                        "Scan photos for people and things" to { runIndexing() },
                        "Refresh library" to { reloadAll() },
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            "Delete without system prompts" to {
                                runCatching { manageMediaLauncher.launch(manageMediaIntent()) }
                                Unit
                            }
                        } else {
                            null
                        }
                    )
                )
                Page.Sync -> SyncSettingsScreen(
                    onBack = { back() },
                    embedded = false,
                    onSaved = {
                        syncVersion++
                        isNasConfigured = SyncPrefs.load(context).isConfigured
                        if (isNasConfigured) reloadNas()
                    }
                )
                Page.About -> AboutScreen(onBack = { back() })
                Page.Search -> SearchScreen(
                    media = visibleMedia,
                    aiIndex = aiIndex,
                    imageLoader = imageLoader,
                    onBack = { back() },
                    query = searchQuery,
                    onQuery = { searchQuery = it },
                    onOpen = { list, idx -> openViewer(list, idx) }
                )
                Page.People -> PeopleScreen(
                    people = aiIndex.people,
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onOpen = { openCollection(it.name, ids = it.mediaIds.toSet()) },
                    onRename = { person, newName ->
                        AiIndexRepository.renamePerson(context, person.id, newName)
                        aiIndex = AiIndexRepository.loadCached(context)
                    }
                )
                Page.Categories -> CategoriesScreen(
                    groups = categoryGroups(visibleMedia, aiIndex),
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onOpen = { group -> openCollection(group.name, ids = group.items.map { it.id }.toSet()) }
                )
                Page.Places -> Column(modifier = Modifier.fillMaxSize()) {
                    BackHeader("Places", { back() })
                    Box(modifier = Modifier.weight(1f).clipToBounds().navigationBarsPadding()) {
                        MapTab(
                            items = visibleMedia,
                            imageLoader = imageLoader,
                            onOpenItem = { item ->
                                openViewer(visibleMedia, visibleMedia.indexOfFirst { it.id == item.id })
                            }
                        )
                    }
                }
                Page.Story, Page.Collage -> Column(modifier = Modifier.fillMaxSize()) {
                    val story = page == Page.Story
                    BackHeader(if (story) "Create story" else "Create collage", { back() })
                    Box(modifier = Modifier.weight(1f).navigationBarsPadding()) {
                        CreateStudioTab(
                            mode = if (story) 1 else 0,
                            items = visibleMedia.filter { !it.isVideo },
                            initialPicked = createSeed,
                            imageLoader = imageLoader,
                            onCreatedMedia = { reloadAll() }
                        )
                    }
                }
            }
        }
    }

    AnimatedContent(
        targetState = viewer,
        contentKey = { it != null },
        transitionSpec = {
            ((fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.85f)) togetherWith
                (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.9f))).using(null)
        },
        modifier = Modifier.fillMaxSize(),
        label = "viewer"
    ) { session ->
        if (session == null) {
            Box(modifier = Modifier.fillMaxSize())
        } else {
            val shown = session.ids.mapNotNull { mediaById[it] }
            LaunchedEffect(shown.isEmpty()) {
                if (shown.isEmpty()) viewer = null
            }
            ViewerScreen(
                items = shown,
                session = session,
                imageLoader = imageLoader,
                focusId = viewerFocus,
                onFocused = { viewerFocus = null },
                selectedIds = selectedIds,
                onToggleSelected = { toggleSelected(it) },
                hiddenMediaIds = hiddenMediaIds,
                onClose = { viewer = null },
                onShare = { shareItems = listOf(it) },
                onToggleFavourite = { item, favourite ->
                    launchIntentSender(MediaRepository.createFavoriteIntentSender(context, listOf(item.uri), favourite))
                },
                onEdit = { item -> editMedia(item) },
                onExternalEdit = { openExternalEditor(it) },
                onDelete = { requestDelete(listOf(it)) },
                onToggleHide = { item ->
                    val nowHidden = HiddenVault.toggleMediaHidden(context, item.id)
                    hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
                    Toast.makeText(
                        context,
                        if (nowHidden) "Moved to Hidden items" else "Unhidden",
                        Toast.LENGTH_SHORT
                    ).show()
                    viewer = null
                }
            )
        }
    }

    compareItems?.let { compared ->
        BackHandler { compareItems = null }
        CompareScreen(compared, imageLoader) { compareItems = null }
    }

    nasViewer?.let { (entries, startIndex) ->
        val activeSid = nasSid
        val cfg = remember(syncVersion) { SyncPrefs.load(context) }
        if (activeSid != null && cfg.isConfigured) {
            val nasClient = remember(cfg) { SynologyFileStationClient(cfg) }
            NasViewerOverlay(
                entries = entries,
                initialIndex = startIndex,
                sid = activeSid,
                client = nasClient,
                imageLoader = imageLoader,
                onClose = { nasViewer = null },
                onSaveLocal = { entry ->
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            nasClient.downloadToMediaStore(context, activeSid, entry)
                        }
                        res.onSuccess {
                            Toast.makeText(context, "Saved ${entry.name} to phone", Toast.LENGTH_SHORT).show()
                            reloadAll()
                        }.onFailure { err ->
                            Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }
    }

    videoSeed?.let { seed ->
        VideoEditorScreen(
            seed = seed,
            library = visibleMedia,
            imageLoader = imageLoader,
            onClose = { videoSeed = null },
            onExported = { reloadAll() }
        )
    }

    editItem?.let { target ->
        PhotoEditorScreen(
            item = target,
            onClose = { editItem = null },
            onSaved = { uri, replaced ->
                editItem = null
                val newId = ContentUris.parseId(uri)
                viewer = viewer?.let { session ->
                    val position = session.ids.indexOf(target.id).coerceAtLeast(0)
                    session.copy(ids = session.ids.toMutableList().apply { add(position, newId) })
                }
                viewerFocus = newId
                Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                reloadAll()
                if (replaced) {
                    launchIntentSender(MediaRepository.createTrashIntentSender(context, listOf(target.uri), true))
                }
            }
        )
    }
    }

    shareItems?.let { items ->
        ShareSheet(items, imageLoader) { shareItems = null }
    }

    pendingDelete?.let { items ->
        ConfirmSheet(deleteMessage(items), "DELETE", FolioDanger, { pendingDelete = null }) {
            pendingDelete = null
            performTrash(items)
        }
    }

    pendingPurge?.let { items ->
        ConfirmSheet(
            "Permanently delete ${formatCount(items.size)} ${if (items.size == 1) "item" else "items"}?",
            "DELETE",
            FolioDanger,
            { pendingPurge = null }
        ) {
            pendingPurge = null
            launchIntentSender(MediaRepository.createDeleteIntentSender(context, items.map { it.uri }))
        }
    }

    accessRequest?.let { items ->
        FolioSheet({ accessRequest = null }) {
            Text(
                "Allow Folio to manage media so you aren't asked a second time when deleting or replacing photos?",
                color = FolioText,
                fontSize = 15.sp,
                modifier = Modifier.padding(8.dp)
            )
            SheetButton("ALLOW", FolioBlue, Modifier.fillMaxWidth()) {
                uiPrefs.edit().putBoolean("asked_manage_media", true).apply()
                accessRequest = null
                awaitingAccess = items
                runCatching { manageMediaLauncher.launch(manageMediaIntent()) }
                    .onFailure {
                        awaitingAccess = null
                        performTrash(items)
                    }
            }
            SheetButton("NOT NOW", FolioBlue, Modifier.fillMaxWidth()) {
                uiPrefs.edit().putBoolean("asked_manage_media", true).apply()
                accessRequest = null
                performTrash(items)
            }
        }
    }

    if (showMoveDialog) {
        val taken = albumSections.values.flatten().map { it.name }.toSet()
        NewAlbumDialog(
            suggestedName = generateSequence(1) { it + 1 }.map { "New album $it" }.first { it !in taken },
            onDismiss = { showMoveDialog = false },
            onCreate = { name ->
                showMoveDialog = false
                moveSelected(name)
            }
        )
    }
}

@Composable
private fun MapTab(
    items: List<MediaItem>,
    imageLoader: ImageLoader,
    onOpenItem: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    var geotagged by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var scanning by remember { mutableStateOf(true) }
    var selectedPin by remember { mutableStateOf<MediaItem?>(null) }

    LaunchedEffect(items) {
        scanning = true
        val resolved = MediaRepository.resolveLocations(context, items.take(200))
        geotagged = resolved.filter { it.latitude != null && it.longitude != null }
        scanning = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    controller.setZoom(4.0)
                    controller.setCenter(GeoPoint(22.3193, 114.1694))
                }
            },
            update = { mapView ->
                mapView.overlays.clear()
                geotagged.forEach { item ->
                    val lat = item.latitude ?: return@forEach
                    val lon = item.longitude ?: return@forEach
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(lat, lon)
                        title = item.name
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setOnMarkerClickListener { _, _ ->
                            selectedPin = item
                            true
                        }
                    }
                    mapView.overlays.add(marker)
                }
                geotagged.firstOrNull()?.let { first ->
                    if (selectedPin == null) {
                        mapView.controller.setZoom(11.0)
                        mapView.controller.setCenter(GeoPoint(first.latitude!!, first.longitude!!))
                    }
                }
                mapView.invalidate()
            }
        )

        Card(
            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    if (scanning) "Reading photo GPS metadata..."
                    else "${geotagged.size} geotagged photo(s) on map",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        val pin = selectedPin
        if (pin != null) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clickable { onOpenItem(pin) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = pin.uri,
                        imageLoader = imageLoader,
                        contentDescription = pin.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pin.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            String.format(Locale.US, "%.5f, %.5f", pin.latitude ?: 0.0, pin.longitude ?: 0.0),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onOpenItem(pin) }) { Text("Open") }
                }
            }
        }
    }
}

@Composable
private fun CreateStudioTab(
    mode: Int,
    items: List<MediaItem>,
    initialPicked: List<Long>,
    imageLoader: ImageLoader,
    onCreatedMedia: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickedIds = remember {
        mutableStateListOf<Long>().apply { addAll(initialPicked.take(if (mode == 0) 6 else 20)) }
    }

    var collageLayout by remember { mutableStateOf(CollageLayout.GRID) }
    var collageAspect by remember { mutableStateOf(CollageAspect.SQUARE) }

    var movieTransition by remember { mutableStateOf(MovieTransition.KEN_BURNS) }
    var movieDurationSec by remember { mutableFloatStateOf(2.5f) }
    var movieTitle by remember { mutableStateOf("") }

    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (mode == 0) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CollageLayout.entries) { layout ->
                        FilterChip(
                            selected = collageLayout == layout,
                            onClick = { collageLayout = layout },
                            label = { Text(layout.label) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CollageAspect.entries) { aspect ->
                        FilterChip(
                            selected = collageAspect == aspect,
                            onClick = { collageAspect = aspect },
                            label = { Text(aspect.label) }
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = movieTitle,
                    onValueChange = { movieTitle = it },
                    label = { Text("Opening title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MovieTransition.entries) { tr ->
                        FilterChip(
                            selected = movieTransition == tr,
                            onClick = { movieTransition = tr },
                            label = { Text(tr.label) }
                        )
                    }
                }
                Text("Seconds per photo: ${String.format(Locale.US, "%.1fs", movieDurationSec)}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = movieDurationSec,
                    onValueChange = { movieDurationSec = it },
                    valueRange = 1.5f..4.5f
                )
            }

            if (isExporting) {
                LinearProgressIndicator(
                    progress = { exportProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Select 2–${if (mode == 0) 6 else 20} photos (${pickedIds.size} selected)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    enabled = pickedIds.size >= 2 && !isExporting,
                    onClick = {
                        val chosen = pickedIds.mapNotNull { id -> items.firstOrNull { it.id == id } }
                        scope.launch {
                            isExporting = true
                            exportProgress = 0.1f
                            val res = if (mode == 0) {
                                CollageMaker.createCollage(
                                    context = context,
                                    items = chosen,
                                    layout = collageLayout,
                                    aspect = collageAspect
                                )
                            } else {
                                MovieMaker.createMovie(
                                    context = context,
                                    items = chosen,
                                    secondsPerPhoto = movieDurationSec,
                                    transition = movieTransition,
                                    title = movieTitle,
                                    onProgress = { exportProgress = it }
                                )
                            }
                            isExporting = false
                            if (res.isSuccess) {
                                Toast.makeText(
                                    context,
                                    if (mode == 0) "Collage saved to Pictures/Folio/Collages"
                                    else "Movie saved to Movies/Folio",
                                    Toast.LENGTH_LONG
                                ).show()
                                pickedIds.clear()
                                onCreatedMedia()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Export failed: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) {
                    Text(if (mode == 0) "Export Collage" else "Export MP4 Movie")
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(items, key = { it.id }) { item ->
                val selIdx = pickedIds.indexOf(item.id)
                val maxAllowed = if (mode == 0) 6 else 20
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            if (selIdx >= 0) pickedIds.removeAt(selIdx)
                            else if (pickedIds.size < maxAllowed) pickedIds.add(item.id)
                        }
                ) {
                    AsyncImage(
                        model = item.uri,
                        imageLoader = imageLoader,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (selIdx >= 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x664D8DFF))
                                .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${selIdx + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncSettingsScreen(
    onBack: (() -> Unit)?,
    embedded: Boolean = false,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialConfig = remember { SyncPrefs.load(context) }
    val wasConfigured = initialConfig.isConfigured
    var config by remember { mutableStateOf(initialConfig) }
    var statusText by remember { mutableStateOf(SyncPrefs.getLastStatus(context)) }
    var testing by remember { mutableStateOf(false) }

    val content: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!wasConfigured) {
                Text(
                    "Folio requires a Synology NAS connection. Enter your NAS details to link and instantly upload your photos. You can choose whether to upload on Wi-Fi only below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Your NAS photos appear in the Albums tab. Photos taken on your phone are automatically uploaded according to your network settings below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = config.serverUrl,
                onValueChange = { config = config.copy(serverUrl = it) },
                label = { Text("NAS URL (e.g. https://nas.example.com:5001)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = config.username,
                onValueChange = { config = config.copy(username = it) },
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = config.password,
                onValueChange = { config = config.copy(password = it) },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = config.remoteFolder,
                onValueChange = { config = config.copy(remoteFolder = it) },
                label = { Text("Remote Folder") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Upload on Wi-Fi only")
                Switch(checked = config.wifiOnly, onCheckedChange = { config = config.copy(wifiOnly = it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Background Auto-Sync (every 6h)")
                Switch(checked = config.autoSyncEnabled, onCheckedChange = { config = config.copy(autoSyncEnabled = it) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Instant upload for new photos")
                    Text(
                        "Queue new camera shots automatically",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.instantCameraSync,
                    enabled = config.autoSyncEnabled,
                    onCheckedChange = { config = config.copy(instantCameraSync = it) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Upload new photos only")
                    Text(
                        "Skip existing old photos on your phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.syncNewOnly,
                    onCheckedChange = { enabled ->
                        config = config.copy(
                            syncNewOnly = enabled,
                            syncSinceSec = if (enabled) System.currentTimeMillis() / 1000L else 0L
                        )
                    }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (!config.isConfigured) {
                        Toast.makeText(context, "Enter NAS URL, username, and password", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val toSave = if (!wasConfigured) {
                        config.copy(
                            autoSyncEnabled = true,
                            instantCameraSync = true,
                            syncNewOnly = false,
                            syncSinceSec = 0L,
                            initialUploadDone = false
                        )
                    } else {
                        config
                    }
                    SyncPrefs.save(context, toSave)
                    SyncScheduler.schedule(context, toSave)
                    if (!wasConfigured || !toSave.initialUploadDone) {
                        SyncScheduler.syncNow(context, respectWifiOnly = toSave.wifiOnly)
                    }
                    statusText = SyncPrefs.getLastStatus(context)
                    onSaved()
                    if (!wasConfigured) {
                        val msg = if (toSave.wifiOnly) {
                            "Connected • Upload queued (Wi-Fi only)"
                        } else {
                            "Connected • Uploading photos to NAS…"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        onBack?.invoke()
                    } else {
                        Toast.makeText(context, "NAS settings saved", Toast.LENGTH_SHORT).show()
                    }
                }) { Text(if (wasConfigured) "Save" else "Connect & Upload") }

                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        scope.launch {
                            testing = true
                            val res = withContext(Dispatchers.IO) {
                                SynologyFileStationClient(config).login()
                            }
                            testing = false
                            statusText = if (res.isSuccess) "Connection verified!" else "Error: ${res.exceptionOrNull()?.message}"
                        }
                    }
                ) { Text(if (testing) "Testing..." else "Test Login") }
            }
            if (wasConfigured) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (!config.isConfigured) {
                            Toast.makeText(context, "Enter NAS URL, username, and password", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        SyncPrefs.save(context, config)
                        SyncScheduler.syncNow(context, respectWifiOnly = config.wifiOnly)
                        statusText = SyncPrefs.getLastStatus(context)
                        onSaved()
                    }) { Text("Sync Now") }

                    OutlinedButton(onClick = {
                        SyncPrefs.clearCredentials(context)
                        statusText = SyncPrefs.getLastStatus(context)
                        Toast.makeText(context, "Disconnected from NAS", Toast.LENGTH_SHORT).show()
                        onSaved()
                    }) { Text("Disconnect NAS") }
                }
            }
            Text("Status: $statusText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (embedded) {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            HeaderBar(title = "", titleSize = 26.sp) {}
            LargeTitle("NAS", Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp))
            content(Modifier.weight(1f))
        }
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (wasConfigured) "Synology NAS Settings" else "Link Synology NAS") },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        }
                    }
                )
            }
        ) { padding ->
            content(Modifier.padding(padding))
        }
    }
}

@Composable
private fun PinVaultDialog(
    hasExistingPin: Boolean,
    titleOverride: String? = null,
    onDismiss: () -> Unit,
    onAuthenticated: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    FolioSheet(onDismiss) {
        Text(
            titleOverride ?: if (hasExistingPin) "Enter Hidden Vault PIN" else "Create Hidden Vault PIN",
            color = FolioText,
            fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8) pin = it },
            label = { Text("Vault PIN (4–8 digits)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetButton("CANCEL", FolioBlue, Modifier.weight(1f), onDismiss)
            Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color(0xFF444444)))
            Box(modifier = Modifier.weight(1f)) {
                val enabled = pin.length >= 4
                SheetButton(
                    if (hasExistingPin) "UNLOCK" else "SET PIN",
                    if (enabled) FolioBlue else Color(0xFF555555),
                    Modifier.fillMaxWidth()
                ) {
                    if (enabled) onAuthenticated(pin)
                }
            }
        }
    }
}
