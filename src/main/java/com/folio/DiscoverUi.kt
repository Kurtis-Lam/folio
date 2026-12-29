package com.folio

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import java.io.File

internal data class MediaGroup(val name: String, val items: List<MediaItem>)

private val categoryLabels = linkedMapOf(
    "Food" to setOf("food", "cuisine", "cake", "bread", "fruit", "vegetable", "sushi", "pizza", "fast food", "lunch", "supper"),
    "Landscapes" to setOf("sky", "mountain", "beach", "lake", "river", "forest", "sunset", "skyline", "waterfall", "desert", "field"),
    "Documents" to setOf("paper", "poster", "newspaper", "document", "receipt", "menu"),
    "Sports" to setOf("sports", "stadium", "soccer", "basketball", "swimming", "running", "skiing", "surfboard", "racing")
)

internal fun categoryGroups(media: List<MediaItem>, index: AiIndexState): List<MediaGroup> =
    categoryLabels.mapNotNull { (name, labels) ->
        val matches = media.filter { item -> index.labelsByMediaId[item.id].orEmpty().any { it in labels } }
        if (matches.isEmpty()) null else MediaGroup(name, matches)
    }

@Composable
internal fun rememberPlaceGroups(media: List<MediaItem>): List<MediaGroup> {
    val context = LocalContext.current
    val groups by produceState(emptyList<MediaGroup>(), media) {
        val found = linkedMapOf<String, MutableList<MediaItem>>()
        fun snapshot() = found.map { MediaGroup(it.key, it.value.toList()) }.sortedByDescending { it.items.size }
        media.filterNot { it.isVideo }.take(200).forEachIndexed { index, item ->
            PlaceRepository.placeFor(context, item)?.let { found.getOrPut(it.city) { mutableListOf() }.add(item) }
            if (index % 20 == 19) value = snapshot()
        }
        value = snapshot()
    }
    return groups
}

@Composable
internal fun DiscoverScreen(
    media: List<MediaItem>,
    aiIndex: AiIndexState,
    scanStatus: String?,
    state: LazyListState,
    imageLoader: ImageLoader,
    menu: List<Pair<String, () -> Unit>>,
    onSearch: () -> Unit,
    onStory: () -> Unit,
    onClip: () -> Unit,
    onCollage: () -> Unit,
    onScan: () -> Unit,
    onPeople: () -> Unit,
    onPlaces: () -> Unit,
    onCategories: () -> Unit,
    onPerson: (PersonGroup) -> Unit,
    onGroup: (MediaGroup) -> Unit
) {
    val places = rememberPlaceGroups(media)
    val categories = remember(media, aiIndex) { categoryGroups(media, aiIndex) }
    val people = remember(media, aiIndex) {
        val visible = media.mapTo(HashSet()) { it.id }
        aiIndex.people.filter { person -> person.mediaIds.any { it in visible } }
    }
    LaunchedEffect(media) {
        val hasUnscanned = media.any { !it.isVideo && it.id !in aiIndex.scannedIds }
        if (hasUnscanned && scanStatus == null) onScan()
    }
    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBar(title = "Discover", titleSize = 26.sp) { OverflowMenu(menu) }
        LazyColumn(state = state, modifier = Modifier.weight(1f)) {
            item(key = "search") {
                SearchPill(onSearch, Modifier.padding(horizontal = 12.dp))
            }
            item(key = "tools") {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    ToolTile(Icons.Rounded.Movie, Color(0xFF5BB6E8), "Create story", onStory, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.ContentCut, Color(0xFFC86BD8), "Video editor", onClip, Modifier.weight(1f))
                    ToolTile(Icons.Rounded.Dashboard, Color(0xFFE8836F), "Create collage", onCollage, Modifier.weight(1f))
                }
            }
            item(key = "people") {
                SectionHeading("People", onPeople)
                if (scanStatus != null) {
                    Hint(scanStatus, null)
                } else if (people.isEmpty()) {
                    Hint(if (aiIndex.indexedCount == 0) "Scan photos to find people" else "No people found", onScan)
                } else {
                    Strip(people.take(4).map { Tile(File(it.thumbnailPath), null) { onPerson(it) } }, imageLoader)
                }
            }
            item(key = "places") {
                SectionHeading("Places", onPlaces)
                if (places.isEmpty()) {
                    Hint("No places yet", null)
                } else {
                    Strip(places.take(4).map { Tile(it.items.first().uri, it.name) { onGroup(it) } }, imageLoader)
                }
            }
            item(key = "misc") {
                SectionHeading("Miscellaneous", onCategories)
                if (categories.isEmpty()) {
                    Hint(if (aiIndex.indexedCount == 0) "Scan photos to sort them" else "Nothing to show yet", onScan)
                } else {
                    Strip(categories.map { Tile(it.items.first().uri, it.name) { onGroup(it) } }, imageLoader)
                }
            }
        }
    }
}

private class Tile(val model: Any, val label: String?, val onClick: () -> Unit)

@Composable
private fun ToolTile(icon: ImageVector, color: Color, label: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.height(112.dp).clip(RoundedCornerShape(22.dp)).background(FolioCard).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(10.dp))
        Text(label, color = FolioText, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun SectionHeading(title: String, onMore: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = FolioText, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Row(modifier = Modifier.clickable(onClick = onMore).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("More", color = FolioSubtle, fontSize = 15.sp)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = FolioSubtle)
        }
    }
}

@Composable
private fun Hint(text: String, onClick: (() -> Unit)?) {
    Box(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(FolioField)
            .clickable(enabled = onClick != null) { onClick?.invoke() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = FolioSubtle, fontSize = 14.sp)
    }
}

@Composable
private fun Strip(tiles: List<Tile>, imageLoader: ImageLoader) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp).height(120.dp).clip(RoundedCornerShape(22.dp)),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        tiles.forEach { tile ->
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(FolioField).clickable(onClick = tile.onClick)) {
                AsyncImage(
                    model = tile.model,
                    imageLoader = imageLoader,
                    contentDescription = tile.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                tile.label?.let {
                    Text(
                        it,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontSize = 14.sp, shadow = Shadow(Color.Black, blurRadius = 8f)),
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    )
                }
            }
        }
        repeat(4 - tiles.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
internal fun SearchScreen(
    media: List<MediaItem>,
    aiIndex: AiIndexState,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (List<MediaItem>, Int) -> Unit
) {
    val focus = remember { FocusRequester() }
    val results = remember(query, media, aiIndex) { AiIndexRepository.search(query, media, aiIndex) }
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.statusBarsPadding().height(56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderAction(Glyph.BACK, "Back", onBack)
            Box(
                modifier = Modifier.weight(1f).height(42.dp).clip(CircleShape).background(FolioField).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) Text("Search", color = FolioSubtle, fontSize = 16.sp)
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = FolioText, fontSize = 16.sp),
                    cursorBrush = SolidColor(FolioBlue),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
            }
        }
        if (results.isEmpty()) {
            EmptyState("No photos or videos")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f).navigationBarsPadding()
            ) {
                items(results.size, key = { results[it].id }) { index ->
                    MediaThumb(results[index], imageLoader, false, { onOpen(results, index) })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PeopleScreen(
    people: List<PersonGroup>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onOpen: (PersonGroup) -> Unit,
    onRename: (PersonGroup, String) -> Unit
) {
    var target by remember { mutableStateOf<PersonGroup?>(null) }
    var name by remember { mutableStateOf("") }
    target?.let { person ->
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text("Name person") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    onRename(person, name)
                    target = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { target = null }) { Text("Cancel") } }
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("People", onBack)
        if (people.isEmpty()) {
            EmptyState("No people found")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
                modifier = Modifier.weight(1f).navigationBarsPadding()
            ) {
                items(people, key = { it.id }) { person ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.combinedClickable(
                            onClick = { onOpen(person) },
                            onLongClick = {
                                name = person.name
                                target = person
                            }
                        )
                    ) {
                        AsyncImage(
                            model = File(person.thumbnailPath),
                            imageLoader = imageLoader,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
                        )
                        Text(person.name, color = FolioText, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CategoriesScreen(
    groups: List<MediaGroup>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onOpen: (MediaGroup) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Miscellaneous", onBack)
        if (groups.isEmpty()) {
            EmptyState("No photos or videos")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
                modifier = Modifier.weight(1f).navigationBarsPadding()
            ) {
                items(groups, key = { it.name }) { group ->
                    Box(modifier = Modifier.aspectRatio(0.75f).clip(RoundedCornerShape(22.dp)).clickable { onOpen(group) }) {
                        AsyncImage(
                            model = group.items.first().uri,
                            imageLoader = imageLoader,
                            contentDescription = group.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            "${group.name}\n${formatCount(group.items.size)}",
                            color = Color.White,
                            style = TextStyle(fontSize = 15.sp, shadow = Shadow(Color.Black, blurRadius = 8f)),
                            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}