package com.folio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class DaySection(val day: LocalDate, val items: List<MediaItem>, val start: Int)

internal fun dayOf(item: MediaItem): LocalDate =
    Instant.ofEpochMilli(item.timeMs).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun buildDaySections(items: List<MediaItem>, useDateAdded: Boolean = false): List<DaySection> {
    var start = 0
    return items.groupBy { item ->
        val ms = if (useDateAdded) item.dateAddedSec * 1000L else item.timeMs
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    }.map { (day, list) ->
        DaySection(day, list, start).also { start += list.size }
    }
}

private fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when {
        day == today -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day.year == today.year -> day.format(DateTimeFormatter.ofPattern("MMMM d"))
        else -> day.format(DateTimeFormatter.ofPattern("MMMM d, yyyy"))
    }
}

private fun summary(items: List<MediaItem>): String {
    val videos = items.count { it.isVideo }
    val photos = items.size - videos
    val photoText = "${formatCount(photos)} ${if (photos == 1) "photo" else "photos"}"
    val videoText = "${formatCount(videos)} ${if (videos == 1) "video" else "videos"}"
    return "$photoText and $videoText"
}

@Composable
internal fun PhotosGrid(
    items: List<MediaItem>,
    state: LazyGridState,
    selectedIds: List<Long>,
    imageLoader: ImageLoader,
    onSearch: () -> Unit,
    onTap: (Int) -> Unit,
    onLongPress: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    onExpand: ((Int) -> Unit)? = null
) {
    val sections = remember(items) { buildDaySections(items) }
    Box(modifier = modifier) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            state = state,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                LargeTitle("Photos", Modifier.padding(start = 24.dp, top = 8.dp))
            }
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                SearchPill(onSearch, Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp))
            }
            item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    summary(items),
                    color = FolioSubtle,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 30.dp)
                )
            }
            sections.forEach { section ->
                item(key = "day-${section.day}", span = { GridItemSpan(maxLineSpan) }) {
                    DayHeader(section)
                }
                items(section.items.size, key = { section.items[it].id }) { offset ->
                    val item = section.items[offset]
                    MediaThumb(
                        item = item,
                        imageLoader = imageLoader,
                        selected = item.id in selectedIds,
                        onClick = { onTap(section.start + offset) },
                        onLongClick = { onLongPress(item) },
                        modifier = Modifier.animateItem(),
                        selecting = selecting,
                        onExpand = onExpand?.let { expand -> { expand(section.start + offset) } }
                    )
                }
            }
        }
        FastScroller(state = state, itemCount = items.size + sections.size + 3)
    }
}

@Composable
internal fun DayHeader(section: DaySection) {
    val context = LocalContext.current
    val place by produceState<String?>(null, section.items) {
        value = PlaceRepository.districtFor(context, section.items)
    }
    Column(modifier = Modifier.padding(start = 24.dp, top = 10.dp, bottom = 8.dp)) {
        Text(dayLabel(section.day), color = FolioText, fontSize = 18.sp)
        place?.let { name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = FolioSubtle, fontSize = 15.sp)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = FolioSubtle, modifier = Modifier.size(14.dp))
            }
        }
    }
}