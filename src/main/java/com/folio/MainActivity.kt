package com.folio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

private enum class UtilityScreen {
    NONE,
    HIDDEN,
    TRASH,
    SYNC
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

    var activeTab by remember { mutableStateOf(MainTab.PHOTOS) }
    var utilityScreen by remember { mutableStateOf(UtilityScreen.NONE) }
    var openedAlbum by remember { mutableStateOf<MediaAlbum?>(null) }
    var openedPerson by remember { mutableStateOf<PersonGroup?>(null) }
    var viewerItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var viewerIndex by remember { mutableIntStateOf(-1) }
    var slideshowActive by remember { mutableStateOf(false) }
    var inAppEditItem by remember { mutableStateOf<MediaItem?>(null) }
    var hiddenUnlocked by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }

    val selectedIds = remember { mutableStateListOf<Long>() }

    val uiPrefs = remember { context.getSharedPreferences("folio_ui", Context.MODE_PRIVATE) }
    var highlightsSeen by remember { mutableStateOf(uiPrefs.getBoolean("highlights_seen", false)) }
    var albumColumns by remember { mutableIntStateOf(uiPrefs.getInt("album_columns", 2)) }
    var discoverMap by remember { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf<String?>(null) }
    var pendingMove by remember { mutableStateOf<Pair<String, List<Uri>>?>(null) }
    val photosGridState = rememberLazyGridState()
    val albumsGridState = rememberLazyGridState()
    val detailGridState = remember(openedAlbum?.bucketId, openedPerson?.id) { LazyGridState() }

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

    LaunchedEffect(hasPermissions) {
        if (hasPermissions) {
            reloadAll()
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    val visibleMedia = remember(allMedia, hiddenBuckets, hiddenMediaIds) {
        allMedia.filterNot { HiddenVault.isItemHidden(it, hiddenBuckets, hiddenMediaIds) }
    }
    val hiddenMedia = remember(allMedia, hiddenBuckets, hiddenMediaIds) {
        allMedia.filter { HiddenVault.isItemHidden(it, hiddenBuckets, hiddenMediaIds) }
    }
    val visibleAlbums = remember(visibleMedia) { MediaRepository.groupAlbums(visibleMedia) }
    val allPhotosAlbum = remember(visibleMedia) {
        MediaAlbum(ALL_PHOTOS_ALBUM_ID, "All photos", visibleMedia.firstOrNull()?.uri ?: Uri.EMPTY, visibleMedia.size, visibleMedia)
    }
    val albumCards = remember(visibleMedia, visibleAlbums) {
        val camera = visibleAlbums.firstOrNull { it.name == "Camera" }
        val videos = visibleMedia.filter { it.isVideo }
        buildList {
            camera?.let { add(it) }
            if (videos.isNotEmpty()) {
                add(MediaAlbum(VIDEOS_ALBUM_ID, "Videos", videos.first().uri, videos.size, videos))
            }
            addAll(visibleAlbums.filterNot { it.bucketId == camera?.bucketId })
        }
    }

    fun closeCollection() {
        selectedIds.clear()
        newAlbumName = null
        openedAlbum = null
        openedPerson = null
    }

    fun toggleSelected(id: Long) {
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
    }

    fun hideSelected() {
        val chosen = visibleMedia.filter { it.id in selectedIds }
        chosen.forEach { HiddenVault.toggleMediaHidden(context, it.id) }
        hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
        selectedIds.clear()
        Toast.makeText(context, "Moved ${chosen.size} item(s) to Hidden Vault", Toast.LENGTH_SHORT).show()
    }

    fun trashSelected() {
        val chosen = visibleMedia.filter { it.id in selectedIds }
        launchIntentSender(MediaRepository.createTrashIntentSender(context, chosen.map { it.uri }, true))
        selectedIds.clear()
    }

    fun moveSelectedToNewAlbum() {
        val name = newAlbumName ?: return
        val uris = visibleMedia.filter { it.id in selectedIds }.map { it.uri }
        val sender = MediaRepository.createWriteIntentSender(context, uris) ?: return
        pendingMove = name to uris
        writeAccessLauncher.launch(IntentSenderRequest.Builder(sender).build())
        closeCollection()
    }

    BackHandler(
        enabled = inAppEditItem != null || viewerIndex >= 0 || utilityScreen != UtilityScreen.NONE ||
            selectedIds.isNotEmpty() || openedAlbum != null || openedPerson != null
    ) {
        when {
            inAppEditItem != null -> inAppEditItem = null
            viewerIndex >= 0 -> {
                viewerIndex = -1
                slideshowActive = false
            }
            utilityScreen != UtilityScreen.NONE -> utilityScreen = UtilityScreen.NONE
            selectedIds.isNotEmpty() && newAlbumName == null -> selectedIds.clear()
            else -> closeCollection()
        }
    }

    if (showNewAlbumDialog) {
        NewAlbumDialog(
            onDismiss = { showNewAlbumDialog = false },
            onCreate = { name ->
                showNewAlbumDialog = false
                selectedIds.clear()
                newAlbumName = name
                openedAlbum = allPhotosAlbum
            }
        )
    }

    fun openHiddenVault() {
        if (hiddenUnlocked) {
            utilityScreen = UtilityScreen.HIDDEN
            return
        }
        HiddenVault.authenticate(
            activity = activity,
            onSuccess = {
                hiddenUnlocked = true
                utilityScreen = UtilityScreen.HIDDEN
            },
            onFallbackPin = {
                showPinDialog = true
            }
        )
    }

    if (showPinDialog) {
        PinVaultDialog(
            hasExistingPin = HiddenVault.hasPin(context),
            onDismiss = { showPinDialog = false },
            onAuthenticated = { pin ->
                if (!HiddenVault.hasPin(context)) {
                    HiddenVault.setPin(context, pin)
                    hiddenUnlocked = true
                    utilityScreen = UtilityScreen.HIDDEN
                    showPinDialog = false
                } else if (HiddenVault.verifyPin(context, pin)) {
                    hiddenUnlocked = true
                    utilityScreen = UtilityScreen.HIDDEN
                    showPinDialog = false
                } else {
                    Toast.makeText(context, "Incorrect PIN", Toast.LENGTH_SHORT).show()
                }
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

    // Full-screen in-app editor overlay
    val editTarget = inAppEditItem
    if (editTarget != null) {
        InAppEditorScreen(
            item = editTarget,
            imageLoader = imageLoader,
            onClose = { inAppEditItem = null },
            onSaved = {
                inAppEditItem = null
                Toast.makeText(context, "Saved edited photo to Folio/Edited", Toast.LENGTH_SHORT).show()
                reloadAll()
            }
        )
        return
    }

    // Full-screen viewer / slideshow overlay
    if (viewerIndex in viewerItems.indices) {
        MediaViewerScreen(
            items = viewerItems,
            initialIndex = viewerIndex,
            slideshowInitiallyActive = slideshowActive,
            imageLoader = imageLoader,
            hiddenMediaIds = hiddenMediaIds,
            onClose = {
                viewerIndex = -1
                slideshowActive = false
            },
            onEditHuawei = { item ->
                val result = HuaweiEditorBridge.launchEditor(context, item)
                when (result) {
                    EditorLaunchResult.LAUNCHED_HUAWEI_EDITOR ->
                        Toast.makeText(context, "Opened Huawei Editor", Toast.LENGTH_SHORT).show()
                    EditorLaunchResult.LAUNCHED_SYSTEM_EDITOR ->
                        Toast.makeText(context, "Opened System Editor", Toast.LENGTH_SHORT).show()
                    EditorLaunchResult.UNAVAILABLE -> {
                        if (!item.isVideo) {
                            inAppEditItem = item
                        } else {
                            Toast.makeText(context, "No video editor installed", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onEditInApp = { item ->
                if (!item.isVideo) {
                    inAppEditItem = item
                } else {
                    Toast.makeText(context, "Use Huawei/System Editor for video editing", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleHide = { item ->
                val nowHidden = HiddenVault.toggleMediaHidden(context, item.id)
                hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
                Toast.makeText(
                    context,
                    if (nowHidden) "Moved to Hidden Vault" else "Unhidden",
                    Toast.LENGTH_SHORT
                ).show()
                viewerIndex = -1
            },
            onTrash = { item ->
                launchIntentSender(MediaRepository.createTrashIntentSender(context, listOf(item.uri), true))
                viewerIndex = -1
            }
        )
        return
    }

    // Utility screens (Hidden Vault, Trash, Sync Settings)
    when (utilityScreen) {
        UtilityScreen.HIDDEN -> {
            HiddenVaultScreen(
                hiddenMedia = hiddenMedia,
                hiddenBuckets = hiddenBuckets,
                allAlbums = MediaRepository.groupAlbums(allMedia),
                imageLoader = imageLoader,
                onBack = { utilityScreen = UtilityScreen.NONE },
                onLock = {
                    hiddenUnlocked = false
                    utilityScreen = UtilityScreen.NONE
                },
                onUnhideAlbum = { bucketId ->
                    HiddenVault.toggleAlbumHidden(context, bucketId)
                    hiddenBuckets = HiddenVault.getHiddenBuckets(context)
                },
                onUnhideMedia = { item ->
                    HiddenVault.toggleMediaHidden(context, item.id)
                    hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
                },
                onOpenMedia = { list, idx ->
                    viewerItems = list
                    viewerIndex = idx
                    slideshowActive = false
                }
            )
            return
        }
        UtilityScreen.TRASH -> {
            TrashScreen(
                trashed = trashedMedia,
                imageLoader = imageLoader,
                onBack = { utilityScreen = UtilityScreen.NONE },
                onRestore = { item ->
                    launchIntentSender(MediaRepository.createTrashIntentSender(context, listOf(item.uri), false))
                },
                onDeleteForever = { item ->
                    launchIntentSender(MediaRepository.createDeleteIntentSender(context, listOf(item.uri)))
                }
            )
            return
        }
        UtilityScreen.SYNC -> {
            SyncSettingsScreen(
                onBack = { utilityScreen = UtilityScreen.NONE }
            )
            return
        }
        UtilityScreen.NONE -> Unit
    }

    // Album detail or Person detail drill-down
    val currentAlbum = openedAlbum
    val currentPerson = openedPerson
    if (currentAlbum != null || currentPerson != null) {
        val collectionItems = when {
            currentAlbum == null -> {
                val ids = currentPerson?.mediaIds.orEmpty().toSet()
                visibleMedia.filter { it.id in ids }
            }
            currentAlbum.bucketId == ALL_PHOTOS_ALBUM_ID -> visibleMedia
            currentAlbum.bucketId == VIDEOS_ALBUM_ID -> visibleMedia.filter { it.isVideo }
            else -> visibleMedia.filter { it.bucketId == currentAlbum.bucketId }
        }
        val picking = newAlbumName != null
        Column(modifier = Modifier.fillMaxSize()) {
            if (picking || selectedIds.isNotEmpty()) {
                HeaderBar(
                    title = if (picking && selectedIds.isEmpty()) "Select for $newAlbumName" else "${selectedIds.size} selected",
                    navigation = {
                        IconButton(onClick = { if (picking) closeCollection() else selectedIds.clear() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                        }
                    }
                ) {
                    if (picking) {
                        IconButton(enabled = selectedIds.isNotEmpty(), onClick = { moveSelectedToNewAlbum() }) {
                            Icon(Icons.Rounded.Check, contentDescription = "Move to album")
                        }
                    } else {
                        SelectionActions(onHide = { hideSelected() }, onTrash = { trashSelected() })
                    }
                }
            } else {
                HeaderBar(
                    title = currentAlbum?.name ?: currentPerson?.name.orEmpty(),
                    navigation = { HeaderAction(Glyph.BACK, "Back") { closeCollection() } }
                ) {
                    OverflowMenu(
                        listOf(
                            "Slideshow" to {
                                if (collectionItems.isNotEmpty()) {
                                    viewerItems = collectionItems
                                    viewerIndex = 0
                                    slideshowActive = true
                                }
                            },
                            "Refresh" to { reloadAll() }
                        )
                    )
                }
            }
            MediaGrid(
                items = collectionItems,
                state = detailGridState,
                selectedIds = selectedIds,
                imageLoader = imageLoader,
                onTap = { idx ->
                    if (picking || selectedIds.isNotEmpty()) {
                        toggleSelected(collectionItems[idx].id)
                    } else {
                        viewerItems = collectionItems
                        viewerIndex = idx
                        slideshowActive = false
                    }
                },
                onLongPress = { toggleSelected(it.id) },
                modifier = Modifier.weight(1f).navigationBarsPadding()
            )
        }
        return
    }

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            FolioBottomBar(selected = activeTab, showHighlightsDot = !highlightsSeen) { tab ->
                if (tab != activeTab) selectedIds.clear()
                activeTab = tab
                focusSearch = false
                if (tab == MainTab.HIGHLIGHTS && !highlightsSeen) {
                    highlightsSeen = true
                    uiPrefs.edit().putBoolean("highlights_seen", true).apply()
                }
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
                        if (selectedIds.isNotEmpty()) {
                            HeaderBar(
                                title = "${selectedIds.size} selected",
                                navigation = {
                                    IconButton(onClick = { selectedIds.clear() }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                                    }
                                }
                            ) {
                                SelectionActions(onHide = { hideSelected() }, onTrash = { trashSelected() })
                            }
                        } else {
                            HeaderBar(title = if (collapsed) "Photos" else "") {
                                OverflowMenu(
                                    listOf(
                                        "Slideshow" to {
                                            if (visibleMedia.isNotEmpty()) {
                                                viewerItems = visibleMedia
                                                viewerIndex = 0
                                                slideshowActive = true
                                            }
                                        },
                                        "Synology Drive sync" to { utilityScreen = UtilityScreen.SYNC },
                                        "Refresh" to { reloadAll() }
                                    )
                                )
                            }
                        }
                        MediaGrid(
                            items = visibleMedia,
                            state = photosGridState,
                            selectedIds = selectedIds,
                            imageLoader = imageLoader,
                            onTap = { idx ->
                                if (selectedIds.isNotEmpty()) {
                                    toggleSelected(visibleMedia[idx].id)
                                } else {
                                    viewerItems = visibleMedia
                                    viewerIndex = idx
                                    slideshowActive = false
                                }
                            },
                            onLongPress = { toggleSelected(it.id) },
                            modifier = Modifier.weight(1f),
                            title = "Photos"
                        )
                    }
                    MainTab.ALBUMS -> AlbumsScreen(
                        allPhotos = allPhotosAlbum,
                        albums = albumCards,
                        state = albumsGridState,
                        columns = albumColumns,
                        imageLoader = imageLoader,
                        menu = listOf(
                            "Hidden albums (${hiddenMedia.size})" to { openHiddenVault() },
                            "Recently deleted (${trashedMedia.size})" to { utilityScreen = UtilityScreen.TRASH },
                            "Synology Drive sync" to { utilityScreen = UtilityScreen.SYNC },
                            "Refresh" to { reloadAll() }
                        ),
                        onNewAlbum = { showNewAlbumDialog = true },
                        onToggleColumns = {
                            albumColumns = if (albumColumns == 2) 3 else 2
                            uiPrefs.edit().putInt("album_columns", albumColumns).apply()
                        },
                        onSearch = {
                            discoverMap = false
                            focusSearch = true
                            activeTab = MainTab.DISCOVER
                        },
                        onOpenAlbum = { openedAlbum = it },
                        onHideAlbum = { album ->
                            HiddenVault.toggleAlbumHidden(context, album.bucketId)
                            hiddenBuckets = HiddenVault.getHiddenBuckets(context)
                            Toast.makeText(context, "Hidden album '${album.name}'", Toast.LENGTH_SHORT).show()
                        }
                    )
                    MainTab.HIGHLIGHTS -> Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        LargeTitle("Highlights", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            CreateStudioTab(
                                items = visibleMedia.filter { !it.isVideo },
                                imageLoader = imageLoader,
                                onCreatedMedia = { reloadAll() }
                            )
                        }
                    }
                    MainTab.DISCOVER -> Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        LargeTitle("Discover", Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !discoverMap,
                                onClick = { discoverMap = false },
                                label = { Text("People & things") }
                            )
                            FilterChip(
                                selected = discoverMap,
                                onClick = {
                                    discoverMap = true
                                    focusSearch = false
                                },
                                label = { Text("Places") }
                            )
                        }
                        Box(modifier = Modifier.weight(1f).clipToBounds()) {
                            if (discoverMap) {
                                MapTab(
                                    items = visibleMedia,
                                    imageLoader = imageLoader,
                                    onOpenItem = { item ->
                                        val idx = visibleMedia.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                        viewerItems = visibleMedia
                                        viewerIndex = idx
                                        slideshowActive = false
                                    }
                                )
                            } else {
                                AiSearchAndPeopleTab(
                                    items = visibleMedia,
                                    aiIndex = aiIndex,
                                    isIndexing = isIndexingAi,
                                    progressText = aiProgressText,
                                    imageLoader = imageLoader,
                                    autoFocus = focusSearch,
                                    onRunIndexing = {
                                        if (!isIndexingAi) {
                                            scope.launch {
                                                isIndexingAi = true
                                                aiIndex = AiIndexRepository.indexPhotos(context, visibleMedia) { done, total ->
                                                    aiProgressText = "Analyzing $done / $total photos..."
                                                }
                                                isIndexingAi = false
                                                aiProgressText = ""
                                            }
                                        }
                                    },
                                    onOpenPerson = { openedPerson = it },
                                    onRenamePerson = { person, newName ->
                                        AiIndexRepository.renamePerson(context, person.id, newName)
                                        aiIndex = AiIndexRepository.loadCached(context)
                                    },
                                    onOpenItem = { list, idx ->
                                        viewerItems = list
                                        viewerIndex = idx
                                        slideshowActive = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionActions(onHide: () -> Unit, onTrash: () -> Unit) {
    IconButton(onClick = onHide) {
        Icon(Icons.Rounded.VisibilityOff, contentDescription = "Hide selected")
    }
    IconButton(onClick = onTrash) {
        Icon(Icons.Rounded.Delete, contentDescription = "Trash selected")
    }
}

@Composable
private fun NewAlbumDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val cleaned = name.filterNot { it in "/\\:*?\"<>|" }.trim().trimStart('.')
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New album") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Album name") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(enabled = cleaned.isNotEmpty(), onClick = { onCreate(cleaned) }) { Text("Next") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AiSearchAndPeopleTab(
    items: List<MediaItem>,
    aiIndex: AiIndexState,
    isIndexing: Boolean,
    progressText: String,
    imageLoader: ImageLoader,
    autoFocus: Boolean,
    onRunIndexing: () -> Unit,
    onOpenPerson: (PersonGroup) -> Unit,
    onRenamePerson: (PersonGroup, String) -> Unit,
    onOpenItem: (List<MediaItem>, Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<PersonGroup?>(null) }
    var renameText by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) searchFocus.requestFocus()
    }

    val filtered = remember(query, items, aiIndex) {
        AiIndexRepository.search(query, items, aiIndex)
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Name Person") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    renameTarget?.let { onRenamePerson(it, renameText) }
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search scenes, objects, people, albums...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isIndexing) progressText else "AI Indexed: ${aiIndex.indexedCount} photos • ${aiIndex.people.size} people",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onRunIndexing, enabled = !isIndexing) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isIndexing) "Indexing..." else "Scan Photos")
            }
        }

        if (isIndexing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (aiIndex.people.isNotEmpty()) {
            Text("People (Face Grouping)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(aiIndex.people, key = { it.id }) { person ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(76.dp).clickable { onOpenPerson(person) }
                    ) {
                        val thumbFile = File(person.thumbnailPath)
                        if (thumbFile.exists()) {
                            AsyncImage(
                                model = thumbFile,
                                imageLoader = imageLoader,
                                contentDescription = person.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Face, contentDescription = null)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            person.name,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                renameTarget = person
                                renameText = person.name
                            }
                        )
                        Text(
                            "${person.mediaIds.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Text(
            if (query.isBlank()) "All Photos (${filtered.size})" else "Results (${filtered.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered.size, key = { filtered[it].id }) { idx ->
                val item = filtered[idx]
                AsyncImage(
                    model = item.uri,
                    imageLoader = imageLoader,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpenItem(filtered, idx) }
                )
            }
        }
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
    items: List<MediaItem>,
    imageLoader: ImageLoader,
    onCreatedMedia: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Collage, 1 = Movie
    val pickedIds = remember { mutableStateListOf<Long>() }

    var collageLayout by remember { mutableStateOf(CollageLayout.GRID) }
    var collageAspect by remember { mutableStateOf(CollageAspect.SQUARE) }

    var movieTransition by remember { mutableStateOf(MovieTransition.KEN_BURNS) }
    var movieDurationSec by remember { mutableFloatStateOf(2.5f) }
    var movieTitle by remember { mutableStateOf("") }

    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = modeTab) {
            Tab(
                selected = modeTab == 0,
                onClick = { modeTab = 0 },
                text = { Text("Collage Maker") },
                icon = { Icon(Icons.Rounded.GridView, contentDescription = null) }
            )
            Tab(
                selected = modeTab == 1,
                onClick = { modeTab = 1 },
                text = { Text("Movie Maker") },
                icon = { Icon(Icons.Rounded.Movie, contentDescription = null) }
            )
        }

        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (modeTab == 0) {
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
                    "Select 2–${if (modeTab == 0) 6 else 20} photos (${pickedIds.size} selected)",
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
                            val res = if (modeTab == 0) {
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
                                    if (modeTab == 0) "Collage saved to Pictures/Folio/Collages"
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
                    Text(if (modeTab == 0) "Export Collage" else "Export MP4 Movie")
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
                val maxAllowed = if (modeTab == 0) 6 else 20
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
private fun MediaViewerScreen(
    items: List<MediaItem>,
    initialIndex: Int,
    slideshowInitiallyActive: Boolean,
    imageLoader: ImageLoader,
    hiddenMediaIds: Set<Long>,
    onClose: () -> Unit,
    onEditHuawei: (MediaItem) -> Unit,
    onEditInApp: (MediaItem) -> Unit,
    onToggleHide: (MediaItem) -> Unit,
    onTrash: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    var index by remember { mutableIntStateOf(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) }
    var playingSlideshow by remember { mutableStateOf(slideshowInitiallyActive) }
    val current = items.getOrNull(index) ?: return
    val hasHuawei = remember(current.isVideo) { HuaweiEditorBridge.hasHuaweiEditor(context, current.isVideo) }

    LaunchedEffect(playingSlideshow, index) {
        if (playingSlideshow && items.size > 1) {
            delay(3000L)
            index = (index + 1) % items.size
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(current.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(formatDate(current.dateTakenMs.takeIf { it > 0 } ?: current.dateAddedSec * 1000L), style = MaterialTheme.typography.labelSmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { playingSlideshow = !playingSlideshow }) {
                        Icon(
                            if (playingSlideshow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Slideshow"
                        )
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xDD000000))
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onEditHuawei(current) }.padding(6.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Huawei Edit")
                    Text(if (hasHuawei) "Huawei Edit" else "Edit", style = MaterialTheme.typography.labelSmall)
                }
                if (!current.isVideo) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onEditInApp(current) }.padding(6.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Adjust")
                        Text("Adjust", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onToggleHide(current) }.padding(6.dp)) {
                    val isHidden = current.id in hiddenMediaIds
                    Icon(if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = "Hide")
                    Text(if (isHidden) "Unhide" else "Hide", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onTrash(current) }.padding(6.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Trash")
                    Text("Trash", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = current.uri,
                imageLoader = imageLoader,
                contentDescription = current.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            if (items.size > 1) {
                IconButton(
                    onClick = { index = if (index > 0) index - 1 else items.lastIndex },
                    modifier = Modifier.align(Alignment.CenterStart).background(Color(0x66000000), CircleShape)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous", tint = Color.White)
                }
                IconButton(
                    onClick = { index = (index + 1) % items.size },
                    modifier = Modifier.align(Alignment.CenterEnd).background(Color(0x66000000), CircleShape)
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next", tint = Color.White)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InAppEditorScreen(
    item: MediaItem,
    imageLoader: ImageLoader,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adj by remember { mutableStateOf(PhotoAdjustments()) }
    var saving by remember { mutableStateOf(false) }

    val composeMatrix = remember(adj) {
        val androidCm = InAppPhotoEditor.buildColorMatrix(adj)
        ColorMatrix(androidCm.array)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Adjust Photo") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                    }
                },
                actions = {
                    IconButton(onClick = { adj = adj.copy(rotationDegrees = (adj.rotationDegrees + 90) % 360) }) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 90°")
                    }
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            scope.launch {
                                saving = true
                                val res = InAppPhotoEditor.saveEditedCopy(context, item, adj)
                                saving = false
                                if (res.isSuccess) onSaved()
                                else Toast.makeText(context, "Save failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) { Text(if (saving) "Saving..." else "Save Copy") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = item.uri,
                    imageLoader = imageLoader,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(composeMatrix),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = adj.rotationDegrees.toFloat() }
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FilterPreset.entries) { preset ->
                        FilterChip(
                            selected = adj.preset == preset,
                            onClick = { adj = adj.copy(preset = preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
                Text("Brightness", style = MaterialTheme.typography.labelSmall)
                Slider(value = adj.brightness, onValueChange = { adj = adj.copy(brightness = it) }, valueRange = -80f..80f)
                Text("Contrast", style = MaterialTheme.typography.labelSmall)
                Slider(value = adj.contrast, onValueChange = { adj = adj.copy(contrast = it) }, valueRange = 0.6f..1.6f)
                Text("Saturation", style = MaterialTheme.typography.labelSmall)
                Slider(value = adj.saturation, onValueChange = { adj = adj.copy(saturation = it) }, valueRange = 0f..2f)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HiddenVaultScreen(
    hiddenMedia: List<MediaItem>,
    hiddenBuckets: Set<String>,
    allAlbums: List<MediaAlbum>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onLock: () -> Unit,
    onUnhideAlbum: (String) -> Unit,
    onUnhideMedia: (MediaItem) -> Unit,
    onOpenMedia: (List<MediaItem>, Int) -> Unit
) {
    val lockedAlbums = allAlbums.filter { it.bucketId in hiddenBuckets }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hidden Vault") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = onLock) { Icon(Icons.Rounded.LockOpen, contentDescription = "Lock Vault") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (lockedAlbums.isNotEmpty()) {
                item { Text("Hidden Albums", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                items(lockedAlbums, key = { it.bucketId }) { album ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${album.name} (${album.count})", modifier = Modifier.weight(1f))
                            TextButton(onClick = { onUnhideAlbum(album.bucketId) }) { Text("Unhide") }
                        }
                    }
                }
            }
            item { Text("Hidden Items (${hiddenMedia.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            if (hiddenMedia.isEmpty()) {
                item { Text("No hidden photos or albums yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(hiddenMedia.chunked(3)) { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { item ->
                            val idx = hiddenMedia.indexOf(item)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onOpenMedia(hiddenMedia, idx) }
                            ) {
                                AsyncImage(
                                    model = item.uri,
                                    imageLoader = imageLoader,
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { onUnhideMedia(item) },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Icon(Icons.Rounded.Visibility, contentDescription = "Unhide", tint = Color.White)
                                }
                            }
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrashScreen(
    trashed: List<MediaItem>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onRestore: (MediaItem) -> Unit,
    onDeleteForever: (MediaItem) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Trash (${trashed.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        if (trashed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Trash is empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(trashed, key = { it.id }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = item.uri,
                                imageLoader = imageLoader,
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(item.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { onRestore(item) }) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore")
                            }
                            IconButton(onClick = { onDeleteForever(item) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete forever")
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
private fun SyncSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(SyncPrefs.load(context)) }
    var statusText by remember { mutableStateOf(SyncPrefs.getLastStatus(context)) }
    var testing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Synology Drive Sync") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    SyncPrefs.save(context, config)
                    SyncScheduler.schedule(context, config)
                    Toast.makeText(context, "Sync settings saved", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }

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

                OutlinedButton(onClick = {
                    SyncPrefs.save(context, config)
                    SyncScheduler.syncNow(context)
                    statusText = "Background sync queued..."
                }) { Text("Sync Now") }
            }
            Text("Status: $statusText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PinVaultDialog(
    hasExistingPin: Boolean,
    onDismiss: () -> Unit,
    onAuthenticated: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hasExistingPin) "Enter Hidden Vault PIN" else "Create Hidden Vault PIN") },
        text = {
            OutlinedTextField(
                value = pin,
                onValueChange = { if (it.length <= 8) pin = it },
                label = { Text("PIN (4+ digits)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
        },
        confirmButton = {
            Button(enabled = pin.length >= 4, onClick = { onAuthenticated(pin) }) {
                Text(if (hasExistingPin) "Unlock" else "Set PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatDate(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timeMs))
}