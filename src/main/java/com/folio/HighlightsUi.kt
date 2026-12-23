package com.folio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class Memory(val day: LocalDate, val items: List<MediaItem>)

private fun buildMemories(media: List<MediaItem>): List<Memory> {
    val days = media.filterNot { it.isVideo }.groupBy(::dayOf).map { Memory(it.key, it.value) }
    val large = days.filter { it.items.size >= 4 }
    return (large.ifEmpty { days }).take(20)
}

@Composable
internal fun HighlightsScreen(
    media: List<MediaItem>,
    state: LazyListState,
    imageLoader: ImageLoader,
    menu: List<Pair<String, () -> Unit>>,
    onSearch: () -> Unit,
    onPlay: (List<MediaItem>) -> Unit
) {
    val memories = remember(media) { buildMemories(media) }
    val formatter = remember { DateTimeFormatter.ofPattern("yyyy/MM/dd") }
    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBar(title = "Highlights", titleSize = 26.sp) { OverflowMenu(menu) }
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f)
        ) {
            item(key = "search") {
                SearchPill(onSearch, Modifier.padding(horizontal = 12.dp))
            }
            if (memories.isEmpty()) {
                item(key = "empty") { EmptyState("No highlights yet", Modifier.height(360.dp)) }
            }
            itemsIndexed(memories, key = { _, memory -> memory.day.toString() }) { index, memory ->
                val poster = index % 2 == 0
                Box(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .fillMaxWidth()
                        .aspectRatio(0.75f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(FolioField)
                        .clickable { onPlay(memory.items) }
                ) {
                    AsyncImage(
                        model = memory.items[memory.items.size / 2].uri,
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(if (poster) Alignment.TopEnd else Alignment.BottomCenter)
                            .padding(24.dp)
                    ) {
                        val shadow = Shadow(Color(0x99000000), blurRadius = 10f)
                        Text(
                            if (poster) "MEMORIES" else "Little moments",
                            color = Color.White,
                            style = TextStyle(
                                fontSize = if (poster) 32.sp else 28.sp,
                                fontWeight = if (poster) FontWeight.Light else FontWeight.Normal,
                                shadow = shadow
                            )
                        )
                        Text(memory.day.format(formatter), color = Color.White, style = TextStyle(fontSize = 14.sp, shadow = shadow))
                    }
                }
            }
        }
    }
}