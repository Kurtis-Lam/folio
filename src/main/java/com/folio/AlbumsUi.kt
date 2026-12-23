package com.folio

import android.content.SharedPreferences
import android.net.Uri
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import coil.ImageLoader
import coil.compose.AsyncImage

internal enum class AlbumSection(val title: String) {
    GENERAL("General"),
    MORE("More albums"),
    OTHERS("Others")
}

internal enum class AlbumOrder(val label: String) {
    CUSTOM("Custom order"),
    NAME("Name"),
    COUNT("Item count")
}

private val generalNames = listOf("camera", "screenshots", "huawei share", "screenrecorder", "screen recordings")
private val appNames = listOf(
    "instagram", "snapchat", "whatsapp", "wechat", "weixin", "telegram",
    "messenger", "facebook", "twitter", "tiktok", "reddit"
)

private fun virtualAlbum(id: String, name: String, items: List<MediaItem>) =
    MediaAlbum(id, name, items.firstOrNull()?.uri ?: Uri.EMPTY, items.size, items)

private fun sectionOf(album: MediaAlbum): AlbumSection {
    val name = album.name.lowercase()
    val path = album.items.firstOrNull()?.relativePath.orEmpty().lowercase()
    return when {
        name in generalNames -> AlbumSection.GENERAL
        appNames.any { it in name || it in path } -> AlbumSection.OTHERS
        path.startsWith("pictures/") && !path.startsWith("pictures/folio/") -> AlbumSection.MORE
        else -> AlbumSection.OTHERS
    }
}

internal fun buildAlbumSections(media: List<MediaItem>): Map<AlbumSection, List<MediaAlbum>> {
    val grouped = MediaRepository.groupAlbums(media).groupBy(::sectionOf)
    val named = grouped[AlbumSection.GENERAL].orEmpty()
        .sortedBy { generalNames.indexOf(it.name.lowercase()) }
    val videos = media.filter { it.isVideo }
    val favourites = media.filter { it.isFavorite }
    val general = buildList {
        add(virtualAlbum(ALL_PHOTOS_ALBUM_ID, "All photos", media))
        addAll(named.filter { it.name.equals("camera", ignoreCase = true) })
        if (videos.isNotEmpty()) add(virtualAlbum(VIDEOS_ALBUM_ID, "Videos", videos))
        addAll(named.filter { it.name.equals("screenshots", ignoreCase = true) })
        if (favourites.isNotEmpty()) add(virtualAlbum(FAVOURITES_ALBUM_ID, "My favourites", favourites))
        addAll(named.filterNot { it.name.lowercase() == "camera" || it.name.lowercase() == "screenshots" })
    }
    return mapOf(
        AlbumSection.GENERAL to general,
        AlbumSection.MORE to grouped[AlbumSection.MORE].orEmpty(),
        AlbumSection.OTHERS to grouped[AlbumSection.OTHERS].orEmpty()
    )
}

internal object AlbumPrefs {
    fun order(prefs: SharedPreferences, section: AlbumSection): AlbumOrder =
        AlbumOrder.entries.firstOrNull { it.name == prefs.getString("album_sort_${section.name}", null) }
            ?: AlbumOrder.CUSTOM

    fun setOrder(prefs: SharedPreferences, section: AlbumSection, order: AlbumOrder) {
        prefs.edit().putString("album_sort_${section.name}", order.name).apply()
    }

    fun saveCustom(prefs: SharedPreferences, section: AlbumSection, ids: List<String>) {
        prefs.edit()
            .putString("album_order_${section.name}", ids.joinToString("\n"))
            .putString("album_sort_${section.name}", AlbumOrder.CUSTOM.name)
            .apply()
    }

    fun reset(prefs: SharedPreferences) {
        val editor = prefs.edit()
        AlbumSection.entries.forEach {
            editor.remove("album_order_${it.name}").remove("album_sort_${it.name}")
        }
        editor.apply()
    }

    fun apply(
        prefs: SharedPreferences,
        sections: Map<AlbumSection, List<MediaAlbum>>
    ): Map<AlbumSection, List<MediaAlbum>> = sections.mapValues { (section, albums) ->
        when (order(prefs, section)) {
            AlbumOrder.NAME -> albums.sortedBy { it.name.lowercase() }
            AlbumOrder.COUNT -> albums.sortedByDescending { it.count }
            AlbumOrder.CUSTOM -> {
                val saved = prefs.getString("album_order_${section.name}", null)?.split("\n").orEmpty()
                val positions = saved.withIndex().associate { it.value to it.index }
                albums.sortedBy { positions[it.bucketId] ?: Int.MAX_VALUE }
            }
        }
    }
}

private fun isVirtual(album: MediaAlbum) = album.bucketId.startsWith("folio:")

@Composable
internal fun AlbumsScreen(
    sections: Map<AlbumSection, List<MediaAlbum>>,
    trashCount: Int,
    state: LazyGridState,
    columns: Int,
    imageLoader: ImageLoader,
    menu: List<Pair<String, () -> Unit>>,
    onNewAlbum: () -> Unit,
    onToggleColumns: () -> Unit,
    onSearch: () -> Unit,
    onOpenAlbum: (MediaAlbum) -> Unit,
    onHideAlbum: (MediaAlbum) -> Unit,
    onOpenOthers: () -> Unit,
    onOpenTrash: () -> Unit
) {
    val collapsed by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    val general = sections[AlbumSection.GENERAL].orEmpty()
    val more = sections[AlbumSection.MORE].orEmpty()
    val others = sections[AlbumSection.OTHERS].orEmpty()
    val compact = columns == 3
    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBar(title = if (collapsed) "Albums" else "", titleSize = 26.sp) {
            HeaderAction(Glyph.ADD, "New album", onNewAlbum)
            HeaderAction(if (compact) Glyph.LAYOUT_ROWS else Glyph.LAYOUT, "Change layout", onToggleColumns)
            OverflowMenu(menu)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
            modifier = Modifier.weight(1f)
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                LargeTitle("Albums", Modifier.padding(start = 12.dp, top = 8.dp))
            }
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                SearchPill(onSearch, Modifier.padding(bottom = 3.dp))
            }
            itemsIndexed(
                general,
                key = { _, album -> album.bucketId },
                span = { index, album ->
                    val hero = !compact && index == 0 && album.bucketId == ALL_PHOTOS_ALBUM_ID
                    GridItemSpan(if (hero) maxLineSpan else 1)
                }
            ) { index, album ->
                val hero = !compact && index == 0 && album.bucketId == ALL_PHOTOS_ALBUM_ID
                AlbumCard(
                    album = album,
                    imageLoader = imageLoader,
                    compact = compact,
                    ratio = if (hero) 1.55f else 0.75f,
                    onOpen = { onOpenAlbum(album) },
                    onHide = if (isVirtual(album)) null else ({ onHideAlbum(album) })
                )
            }
            item(key = "more-header", span = { GridItemSpan(maxLineSpan) }) {
                Text("More albums", color = FolioText, fontSize = 17.sp, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
            }
            if (compact) {
                items(more, key = { it.bucketId }) { album ->
                    AlbumCard(album, imageLoader, true, 1f, { onOpenAlbum(album) }, { onHideAlbum(album) })
                }
                if (others.isNotEmpty()) {
                    item(key = "others-card") {
                        IconCard(Icons.Rounded.FilterNone, "Others", others.size, onOpenOthers)
                    }
                }
                item(key = "trash-card") {
                    IconCard(Icons.Rounded.DeleteOutline, "Recently deleted", trashCount, onOpenTrash)
                }
            } else {
                if (more.isNotEmpty() || others.isNotEmpty()) {
                    item(key = "more-list", span = { GridItemSpan(maxLineSpan) }) {
                        Column(modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(FolioCard)) {
                            more.forEach { album ->
                                AlbumRow(album, imageLoader, { onOpenAlbum(album) }, { onHideAlbum(album) })
                            }
                            if (others.isNotEmpty()) {
                                IconRow(Icons.Rounded.FilterNone, "Others", null, onOpenOthers)
                            }
                        }
                    }
                }
                item(key = "trash-row", span = { GridItemSpan(maxLineSpan) }) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(FolioCard)) {
                        IconRow(Icons.Rounded.DeleteOutline, "Recently deleted", trashCount, onOpenTrash)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumRow(album: MediaAlbum, imageLoader: ImageLoader, onOpen: () -> Unit, onHide: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = album.coverUri,
            imageLoader = imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(16.dp))
        Text(album.name, color = FolioText, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(formatCount(album.count), color = FolioSubtle, fontSize = 15.sp)
        HideMenu(menuOpen, { menuOpen = false }, onHide)
    }
}

@Composable
private fun IconRow(icon: ImageVector, label: String, count: Int?, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(88.dp).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF3A3A3A)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = FolioSubtle)
        }
        Spacer(Modifier.width(16.dp))
        Text(label, color = FolioText, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (count != null) {
            Text(formatCount(count), color = FolioSubtle, fontSize = 15.sp)
        } else {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF6A6A6A))
        }
    }
}

@Composable
private fun IconCard(icon: ImageVector, label: String, count: Int, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(FolioCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = FolioSubtle, modifier = Modifier.size(36.dp))
        }
        Text(label, color = FolioText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        Text(formatCount(count), color = FolioSubtle, fontSize = 14.sp)
    }
}

@Composable
private fun HideMenu(expanded: Boolean, onDismiss: () -> Unit, onHide: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = FolioMenu) {
        DropdownMenuItem(
            text = { Text("Hide album") },
            onClick = {
                onDismiss()
                onHide()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    album: MediaAlbum,
    imageLoader: ImageLoader,
    compact: Boolean,
    ratio: Float,
    onOpen: () -> Unit,
    onHide: (() -> Unit)?
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(if (compact) 16.dp else 22.dp)
    val badge = when (album.bucketId) {
        VIDEOS_ALBUM_ID -> Icons.Rounded.Videocam
        FAVOURITES_ALBUM_ID -> Icons.Rounded.Favorite
        else -> null
    }
    Column(
        modifier = Modifier.combinedClickable(
            onClick = onOpen,
            onLongClick = if (onHide != null) ({ menuOpen = true }) else null
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (compact) 1f else ratio)
                .clip(shape)
                .background(FolioField)
        ) {
            val rows = if (compact) 4 else 3
            if (album.bucketId == ALL_PHOTOS_ALBUM_ID && album.items.size >= 4 * rows) {
                Mosaic(album.items, 4, rows, imageLoader)
            } else {
                AsyncImage(
                    model = album.coverUri,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (!compact) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xA6000000)))
                        .border(0.5.dp, Color(0x1FFFFFFF), shape)
                )
                Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 40.dp, bottom = 8.dp)) {
                    Text(album.name, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatCount(album.count), color = Color(0xD9FFFFFF), fontSize = 13.sp)
                }
            }
            if (badge != null) {
                Icon(
                    badge,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(if (compact) Alignment.BottomStart else Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(if (compact) 20.dp else 24.dp)
                )
            }
        }
        if (compact) {
            Text(album.name, color = FolioText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
            Text(formatCount(album.count), color = FolioSubtle, fontSize = 14.sp)
        }
        if (onHide != null) HideMenu(menuOpen, { menuOpen = false }, onHide)
    }
}

@Composable
private fun Mosaic(items: List<MediaItem>, columns: Int, rows: Int, imageLoader: ImageLoader) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
        repeat(rows) { row ->
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                repeat(columns) { column ->
                    AsyncImage(
                        model = items[row * columns + column].uri,
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
internal fun OtherAlbumsScreen(
    albums: List<MediaAlbum>,
    state: LazyGridState,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onOpenAlbum: (MediaAlbum) -> Unit,
    onHideAlbum: (MediaAlbum) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Others", onBack)
        if (albums.isEmpty()) {
            EmptyState("No albums")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = state,
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
                modifier = Modifier.weight(1f).navigationBarsPadding()
            ) {
                items(albums, key = { it.bucketId }) { album ->
                    AlbumCard(album, imageLoader, true, 1f, { onOpenAlbum(album) }, { onHideAlbum(album) })
                }
            }
        }
    }
}

@Composable
internal fun SortAlbumsScreen(
    sections: Map<AlbumSection, List<MediaAlbum>>,
    state: LazyListState,
    imageLoader: ImageLoader,
    orders: Map<AlbumSection, AlbumOrder>,
    onOrder: (AlbumSection, AlbumOrder) -> Unit,
    onReorder: (AlbumSection, List<String>) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    val lists = remember(sections) { sections.mapValues { it.value.toMutableStateList() } }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val step = with(LocalDensity.current) { 76.dp.toPx() }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Sort albums", onBack) { OverflowMenu(listOf("Reset order" to onReset)) }
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).navigationBarsPadding()
        ) {
            AlbumSection.entries.forEach { section ->
                val list = lists[section] ?: return@forEach
                if (list.isEmpty()) return@forEach
                item(key = "header-${section.name}") {
                    SectionOrderHeader(section.title, orders[section] ?: AlbumOrder.CUSTOM) { onOrder(section, it) }
                }
                items(list, key = { it.bucketId }) { album ->
                    val dragging = draggingId == album.bucketId
                    val movement = if (dragging) {
                        Modifier.zIndex(1f).graphicsLayer { translationY = dragOffset }
                    } else {
                        Modifier.animateItem()
                    }
                    fun finish() {
                        draggingId = null
                        dragOffset = 0f
                        onReorder(section, list.map { it.bucketId })
                    }
                    Row(
                        modifier = movement
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (dragging) Color(0xFF3D3D3D) else FolioCard),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .fillMaxHeight()
                                .pointerInput(album.bucketId, list) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingId = album.bucketId
                                            dragOffset = 0f
                                        },
                                        onDragEnd = { finish() },
                                        onDragCancel = { finish() }
                                    ) { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val from = list.indexOfFirst { it.bucketId == album.bucketId }
                                        val to = when {
                                            dragOffset > step / 2 && from < list.lastIndex -> from + 1
                                            dragOffset < -step / 2 && from > 0 -> from - 1
                                            else -> from
                                        }
                                        if (from >= 0 && to != from) {
                                            state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
                                            list.add(to, list.removeAt(from))
                                            dragOffset -= (to - from) * step
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            GlyphIcon(Glyph.DRAG, FolioSubtle, Modifier.size(24.dp).semantics { contentDescription = "Reorder" })
                        }
                        Spacer(Modifier.width(6.dp))
                        AsyncImage(
                            model = album.coverUri,
                            imageLoader = imageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(album.name, color = FolioText, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionOrderHeader(title: String, order: AlbumOrder, onOrder: (AlbumOrder) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = FolioText, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Box {
            Row(modifier = Modifier.clickable { expanded = true }, verticalAlignment = Alignment.CenterVertically) {
                Text(order.label, color = FolioSubtle, fontSize = 15.sp)
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = FolioSubtle)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = FolioMenu) {
                AlbumOrder.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label, color = if (option == order) FolioBlue else FolioText) },
                        onClick = {
                            expanded = false
                            onOrder(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun NewAlbumDialog(suggestedName: String, onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(suggestedName, TextRange(0, suggestedName.length))) }
    val cleaned = value.text.filterNot { it in "/\\:*?\"<>|" }.trim().trimStart('.')
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setGravity(Gravity.BOTTOM)
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(FolioMenu)
                .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 10.dp)
        ) {
            Text("New album", color = FolioText, fontSize = 20.sp)
            Spacer(Modifier.height(22.dp))
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(color = FolioText, fontSize = 16.sp),
                cursorBrush = SolidColor(FolioBlue),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (cleaned.isNotEmpty()) onCreate(cleaned) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = Color(0xFF555555))
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("CANCEL", fontSize = 16.sp)
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color(0xFF444444)))
                TextButton(enabled = cleaned.isNotEmpty(), onClick = { onCreate(cleaned) }, modifier = Modifier.weight(1f)) {
                    Text("OK", fontSize = 16.sp)
                }
            }
        }
    }
}