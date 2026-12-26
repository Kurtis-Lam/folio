package com.folio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import coil.ImageLoader
import coil.compose.AsyncImage
import kotlin.math.ceil

@Composable
internal fun HiddenItemsScreen(
    media: List<MediaItem>,
    albums: List<MediaAlbum>,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onOpenAlbum: (MediaAlbum) -> Unit,
    onUnhideAlbum: (String) -> Unit,
    onOpenMedia: (Int) -> Unit,
    onOpenVaultSettings: () -> Unit
) {
    val standaloneMedia = remember(media, albums) {
        val hiddenBucketIds = albums.map { it.bucketId }.toSet()
        media.filterNot { it.bucketId in hiddenBucketIds }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Hidden items", onBack) {
            OverflowMenu(listOf("Vault lock settings" to onOpenVaultSettings))
        }
        if (standaloneMedia.isEmpty() && albums.isEmpty()) {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlbum(album) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = album.coverUri,
                            imageLoader = imageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                album.name,
                                color = FolioText,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(formatCount(album.count), color = FolioSubtle, fontSize = 13.sp)
                        }
                        TextButton(onClick = { onUnhideAlbum(album.bucketId) }) { Text("Unhide") }
                    }
                }
                if (standaloneMedia.isNotEmpty()) {
                    items(standaloneMedia.size, key = { standaloneMedia[it].id }) { index ->
                        val item = standaloneMedia[index]
                        val mediaIndex = media.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                        MediaThumb(item, imageLoader, false, { onOpenMedia(mediaIndex) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun HiddenVaultSettingsScreen(
    pinVersion: Int,
    onBack: () -> Unit,
    onSetupOrChangePin: () -> Unit
) {
    val context = LocalContext.current
    var fingerprintEnabled by remember { mutableStateOf(HiddenVault.isFingerprintEnabled(context)) }
    var lockPerAlbum by remember { mutableStateOf(HiddenVault.isLockPerAlbumEnabled(context)) }
    var showHideWarning by remember { mutableStateOf(!HiddenVault.shouldSkipHideAlbumConfirm(context)) }
    var promptTitle by remember { mutableStateOf(HiddenVault.getPromptTitle(context)) }
    var promptSubtitle by remember { mutableStateOf(HiddenVault.getPromptSubtitle(context)) }
    val hasPin = remember(pinVersion) { HiddenVault.hasPin(context) }
    var keyInvalidated by remember { mutableStateOf(HiddenVault.isKeyInvalidated(context)) }
    val biometricReady = remember(context) { HiddenVault.canUseBiometric(context) }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader("Hidden vault lock", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(FolioCard)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = if (biometricReady) FolioBlue else FolioSubtle,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Require fingerprint", color = FolioText, fontSize = 16.sp)
                        Text(
                            when {
                                !biometricReady -> "No strong biometric enrolled on this device"
                                keyInvalidated -> "Fingerprints changed — re-bind below"
                                else -> "Uses Keystore-backed strong biometric lock"
                            },
                            color = FolioSubtle,
                            fontSize = 13.sp
                        )
                    }
                    Switch(
                        checked = fingerprintEnabled,
                        onCheckedChange = {
                            fingerprintEnabled = it
                            HiddenVault.setFingerprintEnabled(context, it)
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lock each hidden album", color = FolioText, fontSize = 16.sp)
                        Text("Prompt for fingerprint when opening an album inside Hidden items", color = FolioSubtle, fontSize = 13.sp)
                    }
                    Switch(
                        checked = lockPerAlbum,
                        onCheckedChange = {
                            lockPerAlbum = it
                            HiddenVault.setLockPerAlbumEnabled(context, it)
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show hide album reminder", color = FolioText, fontSize = 16.sp)
                        Text("Confirm before hiding an album", color = FolioSubtle, fontSize = 13.sp)
                    }
                    Switch(
                        checked = showHideWarning,
                        onCheckedChange = {
                            showHideWarning = it
                            HiddenVault.setSkipHideAlbumConfirm(context, !it)
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(FolioCard)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clickable { onSetupOrChangePin() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (hasPin) "Change Vault PIN" else "Set Vault PIN", color = FolioText, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF6A6A6A))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clickable {
                            val ok = HiddenVault.rebindFingerprintKey(context)
                            keyInvalidated = HiddenVault.isKeyInvalidated(context)
                            Toast.makeText(
                                context,
                                if (ok) "Vault fingerprint key refreshed" else "Unable to refresh fingerprint key",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Re-bind fingerprint key", color = FolioText, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF6A6A6A))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(FolioCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Customize fingerprint prompt", color = FolioText, fontSize = 16.sp)
                OutlinedTextField(
                    value = promptTitle,
                    onValueChange = { promptTitle = it },
                    label = { Text("Prompt title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = promptSubtitle,
                    onValueChange = { promptSubtitle = it },
                    label = { Text("Prompt subtitle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    onClick = {
                        HiddenVault.setPromptTitle(context, promptTitle)
                        HiddenVault.setPromptSubtitle(context, promptSubtitle)
                        promptTitle = HiddenVault.getPromptTitle(context)
                        promptSubtitle = HiddenVault.getPromptSubtitle(context)
                        Toast.makeText(context, "Fingerprint prompt saved", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Save prompt", color = FolioBlue, fontSize = 15.sp)
                }
            }

            Text(
                "Folio enforces a dedicated Keystore-backed strong biometric lock (fingerprint) paired with your custom Vault PIN. Android does not allow apps to read raw fingerprint templates or select an individual enrolled finger.",
                color = FolioSubtle,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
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