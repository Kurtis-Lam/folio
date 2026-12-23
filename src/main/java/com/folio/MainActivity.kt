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
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RotateRight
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.delay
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

    class Collection(val title: String, val albumId: String? = null, val ids: Set<Long>? = null) : Page {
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

    var activeTab by remember { mutableStateOf(MainTab.PHOTOS) }
    val pages = remember { mutableStateListOf<Page>() }
    var viewerItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var viewerIndex by remember { mutableIntStateOf(-1) }
    var slideshowActive by remember { mutableStateOf(false) }
    var inAppEditItem by remember { mutableStateOf<MediaItem?>(null) }
    var showPinDialog by remember { mutableStateOf(false) }

    val selectedIds = remember { mutableStateListOf<Long>() }

    val uiPrefs = remember { context.getSharedPreferences("folio_ui", Context.MODE_PRIVATE) }
    var albumColumns by remember { mutableIntStateOf(uiPrefs.getInt("album_columns", 2)) }
    var albumOrderVersion by remember { mutableIntStateOf(0) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf<String?>(null) }
    var pendingMove by remember { mutableStateOf<Pair<String, List<Uri>>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val photosGridState = rememberLazyGridState()
    val albumsGridState = rememberLazyGridState()
    val otherAlbumsGridState = rememberLazyGridState()
    val sortListState = rememberLazyListState()
    val highlightsListState = rememberLazyListState()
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
    val albumSections = remember(visibleMedia) { buildAlbumSections(visibleMedia) }
    val orderedSections = remember(albumSections, albumOrderVersion) { AlbumPrefs.apply(uiPrefs, albumSections) }

    fun open(page: Page) {
        selectedIds.clear()
        pages.add(page)
    }

    fun back() {
        selectedIds.clear()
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
            viewerItems = list
            viewerIndex = index
            slideshowActive = slideshow
        }
    }

    fun toggleSelected(id: Long) {
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
    }

    fun hideSelected() {
        val chosen = visibleMedia.filter { it.id in selectedIds }
        chosen.forEach { HiddenVault.toggleMediaHidden(context, it.id) }
        hiddenMediaIds = HiddenVault.getHiddenMediaIds(context)
        selectedIds.clear()
        Toast.makeText(context, "Moved ${chosen.size} item(s) to Hidden items", Toast.LENGTH_SHORT).show()
    }

    fun trashSelected() {
        val chosen = visibleMedia.filter { it.id in selectedIds }
        launchIntentSender(MediaRepository.createTrashIntentSender(context, chosen.map { it.uri }, true))
        selectedIds.clear()
    }

    fun hideAlbum(album: MediaAlbum) {
        HiddenVault.toggleAlbumHidden(context, album.bucketId)
        hiddenBuckets = HiddenVault.getHiddenBuckets(context)
        Toast.makeText(context, "Hidden album '${album.name}'", Toast.LENGTH_SHORT).show()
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
        if (hiddenMedia.isEmpty() && hiddenBuckets.isEmpty()) {
            open(Page.Hidden)
            return
        }
        HiddenVault.authenticate(
            activity = activity,
            onSuccess = { open(Page.Hidden) },
            onFallbackPin = { showPinDialog = true }
        )
    }

    fun launchVideoEditor() {
        val intent = context.packageManager.getLaunchIntentForPackage("com.huawei.videoeditor")
        if (intent != null) {
            context.startActivity(intent)
        } else {
            Toast.makeText(context, "Petal Clip is not installed", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(
        enabled = inAppEditItem != null || viewerIndex >= 0 || pages.isNotEmpty() || selectedIds.isNotEmpty()
    ) {
        when {
            inAppEditItem != null -> inAppEditItem = null
            viewerIndex >= 0 -> {
                viewerIndex = -1
                slideshowActive = false
            }
            selectedIds.isNotEmpty() && newAlbumName == null -> selectedIds.clear()
            else -> back()
        }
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
                    open(Page.Hidden)
                    showPinDialog = false
                } else if (HiddenVault.verifyPin(context, pin)) {
                    open(Page.Hidden)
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
            favouriteIds = allMedia.filter { it.isFavorite }.map { it.id }.toSet(),
            onToggleFavourite = { item, favourite ->
                launchIntentSender(MediaRepository.createFavoriteIntentSender(context, listOf(item.uri), favourite))
            },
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
                    if (nowHidden) "Moved to Hidden items" else "Unhidden",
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

    val settingsEntry: Pair<String, () -> Unit> = "Settings" to { open(Page.Settings) }
    val aboutEntry: Pair<String, () -> Unit> = "About" to { open(Page.About) }
    val openSearch = {
        searchQuery = ""
        open(Page.Search)
    }

    val home: @Composable () -> Unit = {
        Scaffold(
            containerColor = Color.Black,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                FolioBottomBar(selected = activeTab) { tab ->
                    if (tab != activeTab) selectedIds.clear()
                    activeTab = tab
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
                                HeaderBar(title = if (collapsed) "Photos" else "", titleSize = 26.sp) {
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
                                    if (selectedIds.isNotEmpty()) toggleSelected(visibleMedia[idx].id)
                                    else openViewer(visibleMedia, idx)
                                },
                                onLongPress = { toggleSelected(it.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        MainTab.ALBUMS -> AlbumsScreen(
                            sections = orderedSections,
                            trashCount = trashedMedia.size,
                            state = albumsGridState,
                            columns = albumColumns,
                            imageLoader = imageLoader,
                            menu = listOf(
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
                            onOpenAlbum = { openAlbum(it) },
                            onHideAlbum = { hideAlbum(it) },
                            onOpenOthers = { open(Page.OtherAlbums) },
                            onOpenTrash = { open(Page.Trash) }
                        )
                        MainTab.HIGHLIGHTS -> HighlightsScreen(
                            media = visibleMedia,
                            state = highlightsListState,
                            imageLoader = imageLoader,
                            menu = listOf(settingsEntry, aboutEntry),
                            onSearch = openSearch,
                            onPlay = { openViewer(it, 0, true) }
                        )
                        MainTab.DISCOVER -> DiscoverScreen(
                            media = visibleMedia,
                            aiIndex = aiIndex,
                            scanStatus = if (isIndexingAi) aiProgressText else null,
                            state = discoverListState,
                            imageLoader = imageLoader,
                            menu = listOf("Scan photos" to { runIndexing() }, settingsEntry, aboutEntry),
                            onSearch = openSearch,
                            onStory = { open(Page.Story) },
                            onClip = { launchVideoEditor() },
                            onCollage = { open(Page.Collage) },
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
        val collectionItems = when {
            page.ids != null -> visibleMedia.filter { it.id in page.ids }
            page.albumId == ALL_PHOTOS_ALBUM_ID -> visibleMedia
            page.albumId == VIDEOS_ALBUM_ID -> visibleMedia.filter { it.isVideo }
            page.albumId == FAVOURITES_ALBUM_ID -> visibleMedia.filter { it.isFavorite }
            else -> visibleMedia.filter { it.bucketId == page.albumId }
        }
        val picking = newAlbumName != null
        Column(modifier = Modifier.fillMaxSize()) {
            if (picking || selectedIds.isNotEmpty()) {
                HeaderBar(
                    title = if (picking && selectedIds.isEmpty()) "Select for $newAlbumName" else "${selectedIds.size} selected",
                    navigation = {
                        IconButton(onClick = { if (picking) back() else selectedIds.clear() }) {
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
                BackHeader(page.title, { back() }) {
                    OverflowMenu(
                        listOf(
                            "Slideshow" to { openViewer(collectionItems, 0, true) },
                            "Refresh" to { reloadAll() }
                        )
                    )
                }
            }
            MediaGrid(
                items = collectionItems,
                state = page.gridState,
                selectedIds = selectedIds,
                imageLoader = imageLoader,
                onTap = { idx ->
                    if (picking || selectedIds.isNotEmpty()) toggleSelected(collectionItems[idx].id)
                    else openViewer(collectionItems, idx)
                },
                onLongPress = { toggleSelected(it.id) },
                modifier = Modifier.weight(1f).navigationBarsPadding()
            )
        }
    }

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
                Page.OtherAlbums -> OtherAlbumsScreen(
                    albums = orderedSections[AlbumSection.OTHERS].orEmpty(),
                    state = otherAlbumsGridState,
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onOpenAlbum = { openAlbum(it) },
                    onHideAlbum = { hideAlbum(it) }
                )
                Page.SortAlbums -> SortAlbumsScreen(
                    sections = orderedSections,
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
                Page.Hidden -> HiddenItemsScreen(
                    media = hiddenMedia,
                    albums = MediaRepository.groupAlbums(allMedia).filter { it.bucketId in hiddenBuckets },
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onUnhideAlbum = { bucketId ->
                        HiddenVault.toggleAlbumHidden(context, bucketId)
                        hiddenBuckets = HiddenVault.getHiddenBuckets(context)
                    },
                    onOpenMedia = { openViewer(hiddenMedia, it) }
                )
                Page.Trash -> RecentlyDeletedScreen(
                    trashed = trashedMedia,
                    imageLoader = imageLoader,
                    onBack = { back() },
                    onRestore = { list ->
                        launchIntentSender(MediaRepository.createTrashIntentSender(context, list.take(2000).map { it.uri }, false))
                    },
                    onDelete = { list ->
                        launchIntentSender(MediaRepository.createDeleteIntentSender(context, list.take(2000).map { it.uri }))
                    }
                )
                Page.Settings -> SettingsScreen(
                    onBack = { back() },
                    entries = listOf(
                        "Synology Drive sync" to { open(Page.Sync) },
                        "Scan photos for people and things" to { runIndexing() },
                        "Refresh library" to { reloadAll() }
                    )
                )
                Page.Sync -> SyncSettingsScreen(onBack = { back() })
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
                            imageLoader = imageLoader,
                            onCreatedMedia = { reloadAll() }
                        )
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
    imageLoader: ImageLoader,
    onCreatedMedia: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickedIds = remember { mutableStateListOf<Long>() }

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
private fun MediaViewerScreen(
    items: List<MediaItem>,
    initialIndex: Int,
    slideshowInitiallyActive: Boolean,
    imageLoader: ImageLoader,
    hiddenMediaIds: Set<Long>,
    favouriteIds: Set<Long>,
    onToggleFavourite: (MediaItem, Boolean) -> Unit,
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
                val isFavourite = current.id in favouriteIds
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onToggleFavourite(current, !isFavourite) }.padding(6.dp)) {
                    Icon(if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, contentDescription = "Favourite")
                    Text("Favourite", style = MaterialTheme.typography.labelSmall)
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