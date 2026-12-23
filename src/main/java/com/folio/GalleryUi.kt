package com.folio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

internal val FolioBlue = Color(0xFF4D8DFF)
internal val FolioText = Color(0xFFE5E5E5)
internal val FolioSubtle = Color(0xFF999999)
internal val FolioField = Color(0xFF1A1A1A)

internal const val ALL_PHOTOS_ALBUM_ID = "folio:all"
internal const val VIDEOS_ALBUM_ID = "folio:videos"

internal enum class MainTab(val label: String) {
    PHOTOS("Photos"),
    ALBUMS("Albums"),
    HIGHLIGHTS("Highlights"),
    DISCOVER("Discover")
}

internal enum class Glyph { BACK, ADD, LAYOUT, MORE, ALBUMS, DISCOVER }

@Composable
internal fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 24f
        val line = 1.6f * u
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, point(x1, y1), point(x2, y2), strokeWidth = line, cap = StrokeCap.Round)
        when (glyph) {
            Glyph.BACK -> {
                stroke(3f, 12f, 22f, 12f)
                stroke(3f, 12f, 10f, 5f)
                stroke(3f, 12f, 10f, 19f)
            }
            Glyph.ADD -> {
                stroke(12f, 2f, 12f, 22f)
                stroke(2f, 12f, 22f, 12f)
            }
            Glyph.LAYOUT -> listOf(2.5f to 2.5f, 13.5f to 2.5f, 2.5f to 13.5f, 13.5f to 13.5f).forEach { (x, y) ->
                drawRoundRect(
                    color = tint,
                    topLeft = point(x, y),
                    size = Size(8f * u, 8f * u),
                    cornerRadius = CornerRadius(2.8f * u),
                    style = Stroke(line)
                )
            }
            Glyph.MORE -> listOf(6.5f to 6.5f, 17.5f to 6.5f, 6.5f to 17.5f, 17.5f to 17.5f).forEach { (x, y) ->
                drawCircle(tint, radius = 1.8f * u, center = point(x, y))
            }
            Glyph.ALBUMS -> {
                drawRoundRect(tint.copy(alpha = 0.6f), point(6f, 2f), Size(16f * u, 16f * u), CornerRadius(4f * u))
                drawRoundRect(
                    color = Color.Black,
                    topLeft = point(2f, 6f),
                    size = Size(16f * u, 16f * u),
                    cornerRadius = CornerRadius(4f * u),
                    style = Stroke(2.4f * u)
                )
                drawRoundRect(tint, point(2f, 6f), Size(16f * u, 16f * u), CornerRadius(4f * u))
            }
            Glyph.DISCOVER -> {
                drawCircle(tint, radius = 9f * u, center = point(12f, 12f))
                rotate(degrees = 55f, pivot = point(12f, 12f)) {
                    drawOval(Color.Black, point(0f, 8.5f), Size(24f * u, 7f * u), style = Stroke(3.2f * u))
                    drawOval(tint, point(0f, 8.5f), Size(24f * u, 7f * u), style = Stroke(1.4f * u))
                }
            }
        }
    }
}

@Composable
internal fun HeaderAction(glyph: Glyph, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        GlyphIcon(glyph, FolioText, Modifier.size(22.dp).semantics { contentDescription = label })
    }
}

@Composable
internal fun OverflowMenu(entries: List<Pair<String, () -> Unit>>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        HeaderAction(Glyph.MORE, "More options") { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            entries.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        action()
                    }
                )
            }
        }
    }
}

@Composable
internal fun HeaderBar(
    title: String,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        navigation?.invoke()
        Text(
            title,
            color = FolioText,
            fontSize = 21.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (navigation != null) 6.dp else 12.dp)
        )
        actions()
    }
}

@Composable
internal fun LargeTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = FolioText, fontSize = 34.sp, modifier = modifier)
}

@Composable
internal fun FolioBottomBar(
    selected: MainTab,
    showHighlightsDot: Boolean,
    onSelect: (MainTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .navigationBarsPadding()
            .height(60.dp)
    ) {
        MainTab.entries.forEach { tab ->
            val active = tab == selected
            val tint = if (active) FolioBlue else Color(0xFF5C5C5C)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box {
                    val iconModifier = Modifier.size(26.dp)
                    when (tab) {
                        MainTab.PHOTOS -> Icon(Icons.Rounded.Image, null, iconModifier, tint)
                        MainTab.ALBUMS -> GlyphIcon(Glyph.ALBUMS, tint, iconModifier)
                        MainTab.HIGHLIGHTS -> Icon(Icons.Rounded.Star, null, iconModifier, tint)
                        MainTab.DISCOVER -> GlyphIcon(Glyph.DISCOVER, tint, iconModifier)
                    }
                    if (tab == MainTab.HIGHLIGHTS && showHighlightsDot) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = (-2).dp)
                                .size(7.dp)
                                .background(Color(0xFFE5252A), CircleShape)
                        )
                    }
                }
                Text(tab.label, fontSize = 11.sp, color = if (active) FolioBlue else Color(0xFF8A8A8A), maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaGrid(
    items: List<MediaItem>,
    state: LazyGridState,
    selectedIds: List<Long>,
    imageLoader: ImageLoader,
    onTap: (Int) -> Unit,
    onLongPress: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null
) {
    Box(modifier = modifier) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            state = state,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (title != null) {
                item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                    LargeTitle(title, Modifier.padding(start = 24.dp, top = 4.dp, bottom = 16.dp))
                }
            }
            items(items.size, key = { items[it].id }) { index ->
                val item = items[index]
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .background(FolioField)
                        .combinedClickable(
                            onClick = { onTap(index) },
                            onLongClick = { onLongPress(item) }
                        )
                ) {
                    AsyncImage(
                        model = item.uri,
                        imageLoader = imageLoader,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.isVideo) {
                        Text(
                            formatDuration(item.durationMs),
                            color = Color.White,
                            style = TextStyle(fontSize = 12.sp, shadow = Shadow(Color.Black, blurRadius = 6f)),
                            modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
                        )
                    }
                    if (item.id in selectedIds) {
                        Box(modifier = Modifier.fillMaxSize().background(Color(0x664D8DFF))) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                            )
                        }
                    }
                }
            }
        }
        FastScroller(state = state, itemCount = items.size + if (title != null) 1 else 0)
    }
}

@Composable
private fun FastScroller(state: LazyGridState, itemCount: Int) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(true) }
    val scrollable by remember(itemCount) {
        derivedStateOf { itemCount > state.layoutInfo.visibleItemsInfo.size }
    }
    val lastStart by remember(itemCount) {
        derivedStateOf { (itemCount - state.layoutInfo.visibleItemsInfo.size).coerceAtLeast(1) }
    }

    LaunchedEffect(state.isScrollInProgress, dragging) {
        if (state.isScrollInProgress || dragging) {
            visible = true
        } else {
            delay(1500L)
            visible = false
        }
    }

    if (!scrollable || !visible) return

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val handleHeight = 48.dp
        val travel = with(LocalDensity.current) { (maxHeight - handleHeight).toPx() }.coerceAtLeast(1f)
        val scrollFraction = (state.firstVisibleItemIndex.toFloat() / lastStart).coerceIn(0f, 1f)
        val fraction = if (dragging) dragFraction else scrollFraction
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, (fraction * travel).roundToInt()) }
                .padding(end = 4.dp)
                .size(width = 22.dp, height = handleHeight)
                .background(Color(0x99000000), CircleShape)
                .border(2.dp, Color(0xFF6A6A6A), CircleShape)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        dragFraction = (dragFraction + delta / travel).coerceIn(0f, 1f)
                        val target = (dragFraction * lastStart).roundToInt()
                        scope.launch { state.scrollToItem(target) }
                    },
                    onDragStarted = {
                        dragFraction = scrollFraction
                        dragging = true
                    },
                    onDragStopped = { dragging = false }
                )
        )
    }
}

@Composable
internal fun AlbumsScreen(
    allPhotos: MediaAlbum,
    albums: List<MediaAlbum>,
    state: LazyGridState,
    columns: Int,
    imageLoader: ImageLoader,
    menu: List<Pair<String, () -> Unit>>,
    onNewAlbum: () -> Unit,
    onToggleColumns: () -> Unit,
    onSearch: () -> Unit,
    onOpenAlbum: (MediaAlbum) -> Unit,
    onHideAlbum: (MediaAlbum) -> Unit
) {
    val collapsed by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBar(title = if (collapsed) "Albums" else "") {
            HeaderAction(Glyph.ADD, "New album", onNewAlbum)
            HeaderAction(Glyph.LAYOUT, "Change layout", onToggleColumns)
            OverflowMenu(menu)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                LargeTitle("Albums", Modifier.padding(start = 12.dp, top = 4.dp))
            }
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 4.dp)
                        .fillMaxWidth()
                        .height(41.dp)
                        .clip(CircleShape)
                        .background(FolioField)
                        .clickable(onClick = onSearch)
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = FolioSubtle)
                    Spacer(Modifier.width(12.dp))
                    Text("Search", color = FolioSubtle, fontSize = 16.sp)
                }
            }
            item(key = ALL_PHOTOS_ALBUM_ID, span = { GridItemSpan(maxLineSpan) }) {
                AlbumCard(allPhotos, imageLoader, Modifier.fillMaxWidth().aspectRatio(1.56f), onOpenAlbum, null)
            }
            items(albums, key = { it.bucketId }) { album ->
                val virtual = album.bucketId == VIDEOS_ALBUM_ID
                AlbumCard(
                    album = album,
                    imageLoader = imageLoader,
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
                    onOpen = onOpenAlbum,
                    onHide = if (virtual) null else onHideAlbum
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    album: MediaAlbum,
    imageLoader: ImageLoader,
    modifier: Modifier,
    onOpen: (MediaAlbum) -> Unit,
    onHide: ((MediaAlbum) -> Unit)?
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(FolioField)
            .combinedClickable(
                onClick = { onOpen(album) },
                onLongClick = if (onHide != null) ({ menuOpen = true }) else null
            )
    ) {
        AsyncImage(
            model = album.coverUri,
            imageLoader = imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0x99000000)))
                .border(0.5.dp, Color(0x1FFFFFFF), shape)
        )
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 40.dp, bottom = 8.dp)) {
            Text(album.name, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                NumberFormat.getIntegerInstance().format(album.count),
                color = Color(0xD9FFFFFF),
                fontSize = 13.sp
            )
        }
        if (album.bucketId == VIDEOS_ALBUM_ID) {
            Icon(
                Icons.Rounded.Videocam,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(26.dp)
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Hide album") },
                onClick = {
                    menuOpen = false
                    onHide?.invoke(album)
                }
            )
        }
    }
}

internal fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
}