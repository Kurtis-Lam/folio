package com.folio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import kotlin.math.ceil

@Composable
internal fun HiddenItemsScreen(
    media: List<MediaItem>,
    albums: List<MediaAlbum>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onUnhideAlbum: (String) -> Unit,
    onOpenMedia: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Hidden items", onBack)
        if (media.isEmpty() && albums.isEmpty()) {
            EmptyState("No photos or videos")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f).navigationBarsPadding()
            ) {
                items(albums, key = { "album-${it.bucketId}" }, span = { GridItemSpan(maxLineSpan) }) { album ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${album.name} (${formatCount(album.count)})", color = FolioText, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onUnhideAlbum(album.bucketId) }) { Text("Unhide") }
                    }
                }
                items(media.size, key = { media[it].id }) { index ->
                    MediaThumb(media[index], imageLoader, false, { onOpenMedia(index) })
                }
            }
        }
    }
}

private fun daysLeft(item: MediaItem): String {
    val remaining = item.expiresSec * 1000L - System.currentTimeMillis()
    val days = ceil(remaining / 86_400_000.0).toInt().coerceAtLeast(0)
    return if (days == 1) "1 day" else "$days days"
}

@Composable
internal fun RecentlyDeletedScreen(
    trashed: List<MediaItem>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onRestore: (List<MediaItem>) -> Unit,
    onDelete: (List<MediaItem>) -> Unit
) {
    val selected = remember { mutableStateListOf<Long>() }
    val chosen = trashed.filter { it.id in selected }
    BackHandler(enabled = chosen.isNotEmpty()) { selected.clear() }
    Column(modifier = Modifier.fillMaxSize()) {
        if (chosen.isEmpty()) {
            BackHeader("Recently deleted", onBack)
        } else {
            BackHeader("${chosen.size} selected", { selected.clear() }) {
                IconButton(onClick = {
                    onRestore(chosen)
                    selected.clear()
                }) {
                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore")
                }
                IconButton(onClick = {
                    onDelete(chosen)
                    selected.clear()
                }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete forever")
                }
            }
        }
        if (trashed.isEmpty()) {
            EmptyState("No photos or videos")
        } else {
            Box(modifier = Modifier.weight(1f).navigationBarsPadding()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Photos and videos will be permanently deleted after the number of days shown (up to 30 days).",
                            color = FolioSubtle,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                        )
                    }
                    items(trashed.size, key = { trashed[it].id }) { index ->
                        val item = trashed[index]
                        val toggle = {
                            if (item.id in selected) selected.remove(item.id) else selected.add(item.id)
                            Unit
                        }
                        MediaThumb(item, imageLoader, item.id in selected, toggle, toggle, daysLeft(item), selecting = chosen.isNotEmpty())
                    }
                }
                Text(
                    "CLEAR ALL",
                    color = FolioBlue,
                    fontSize = 17.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp)
                        .clip(CircleShape)
                        .background(FolioField)
                        .clickable { onDelete(trashed) }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
internal fun SettingsScreen(onBack: () -> Unit, entries: List<Pair<String, () -> Unit>>) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Settings", onBack)
        Column(
            modifier = Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(22.dp)).background(FolioCard)
        ) {
            entries.forEach { (label, action) ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(60.dp).clickable(onClick = action).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = FolioText, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF6A6A6A))
                }
            }
        }
    }
}

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("About", onBack)
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Folio", color = FolioText, fontSize = 28.sp)
            Text("Version ${AppUpdater.currentVersion(context)}", color = FolioSubtle, fontSize = 15.sp)
            Text("MIT License", color = FolioSubtle, fontSize = 15.sp)
        }
    }
}