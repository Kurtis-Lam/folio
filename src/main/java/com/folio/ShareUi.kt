package com.folio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.print.PrintHelper
import coil.ImageLoader
import coil.compose.AsyncImage
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HUAWEI_SHARE_PACKAGE = "com.huawei.android.instantshare"
internal const val SHARE_LIMIT = 500

private fun mimeOf(items: List<MediaItem>): String = when {
    items.all { it.mimeType == items.first().mimeType } -> items.first().mimeType
    items.all { !it.isVideo } -> "image/*"
    items.all { it.isVideo } -> "video/*"
    else -> "*/*"
}

private fun sendIntent(mime: String, uris: List<Uri>): Intent {
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    return intent.setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

private fun sanitizedCopy(context: Context, item: MediaItem, keepLocation: Boolean, keepDetails: Boolean): Uri {
    val directory = File(context.cacheDir, "share/${UUID.randomUUID()}").apply { mkdirs() }
    val png = item.mimeType == "image/png"
    val file = File(directory, item.name.substringBeforeLast('.') + if (png) ".png" else ".jpg")
    val bitmap = PhotoExport.decode(context, item.uri, 6000)
    file.outputStream().use {
        check(bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it))
    }
    bitmap.recycle()
    if (keepLocation || keepDetails) {
        PhotoExport.readExif(context, item.uri)?.let { source ->
            PhotoExport.writeExif(file, source, keepDetails, keepLocation)
        }
    }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private suspend fun prepareUris(
    context: Context,
    items: List<MediaItem>,
    removeLocation: Boolean,
    removeDetails: Boolean
): Result<List<Uri>> = withContext(Dispatchers.IO) {
    runCatching {
        if (!removeLocation && !removeDetails) return@runCatching items.map { it.uri }
        require(items.none { it.isVideo }) {
            "Privacy options can't be applied to videos. Deselect videos or turn the options off."
        }
        val expiry = System.currentTimeMillis() - 86_400_000L
        File(context.cacheDir, "share").listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.deleteRecursively() }
        items.map { sanitizedCopy(context, it, !removeLocation, !removeDetails) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareSheet(items: List<MediaItem>, imageLoader: ImageLoader, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("folio_ui", Context.MODE_PRIVATE) }
    val checked = remember { mutableStateListOf<Long>().apply { addAll(items.map { it.id }) } }
    val chosen = items.filter { it.id in checked }
    var showPrivacy by remember { mutableStateOf(false) }
    var removeLocation by remember { mutableStateOf(prefs.getBoolean("share_remove_location", false)) }
    var removeDetails by remember { mutableStateOf(prefs.getBoolean("share_remove_details", false)) }
    var working by remember { mutableStateOf(false) }

    val place by produceState<String?>(null, chosen.firstOrNull()?.id) {
        value = chosen.firstOrNull()?.let { PlaceRepository.placeFor(context, it)?.city }
    }
    val targetKey = chosen.map { it.mimeType }.distinct().sorted().joinToString() + (chosen.size > 1)
    val targets by produceState(emptyList<ResolveInfo>(), targetKey) {
        value = if (chosen.isEmpty()) {
            emptyList()
        } else {
            val probe = Intent(if (chosen.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
                .setType(mimeOf(chosen))
            withContext(Dispatchers.IO) {
                context.packageManager.queryIntentActivities(probe, 0)
                    .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
                    .sortedBy { it.loadLabel(context.packageManager).toString().lowercase() }
            }
        }
    }
    val huawei = targets.firstOrNull { it.activityInfo.packageName == HUAWEI_SHARE_PACKAGE }

    LaunchedEffect(removeLocation, removeDetails) {
        prefs.edit()
            .putBoolean("share_remove_location", removeLocation)
            .putBoolean("share_remove_details", removeDetails)
            .apply()
    }

    fun withUris(action: (List<Uri>) -> Unit) {
        if (working) return
        if (chosen.isEmpty()) {
            Toast.makeText(context, "Select at least one item", Toast.LENGTH_SHORT).show()
            return
        }
        val selection = chosen
        scope.launch {
            working = true
            prepareUris(context, selection, removeLocation, removeDetails)
                .mapCatching { action(it) }
                .onSuccess { onDismiss() }
                .onFailure { Toast.makeText(context, it.message ?: "Couldn't share", Toast.LENGTH_LONG).show() }
            working = false
        }
    }

    fun send(target: ResolveInfo?) {
        val mime = if (chosen.isEmpty()) "*/*" else mimeOf(chosen)
        withUris { uris ->
            val intent = sendIntent(mime, uris)
            if (target == null) {
                context.startActivity(Intent.createChooser(intent, null))
            } else {
                intent.component = ComponentName(target.activityInfo.packageName, target.activityInfo.name)
                context.startActivity(intent)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1F1F1F),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Drag to resize",
                tint = FolioSubtle,
                modifier = Modifier.padding(top = 4.dp).size(32.dp)
            )
        }
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text(
                if (working) "Preparing…" else "${formatCount(chosen.size)} selected",
                color = FolioText,
                fontSize = 22.sp,
                modifier = Modifier.padding(start = 24.dp)
            )
            Row(modifier = Modifier.padding(start = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val shownPlace = place
                if (shownPlace != null && !removeLocation) {
                    Text(shownPlace, color = FolioSubtle, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    "Privacy options",
                    color = FolioBlue,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { showPrivacy = !showPrivacy }.padding(vertical = 4.dp)
                )
            }
            if (showPrivacy) {
                PrivacyRow("Remove location info", removeLocation) { removeLocation = it }
                PrivacyRow("Remove shooting details", removeDetails) { removeDetails = it }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(220.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val ratio = if (item.width > 0 && item.height > 0) {
                        (item.width.toFloat() / item.height).coerceIn(0.65f, 1.4f)
                    } else {
                        0.75f
                    }
                    Box(
                        modifier = Modifier
                            .height(220.dp)
                            .aspectRatio(ratio)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .clickable { if (item.id in checked) checked.remove(item.id) else checked.add(item.id) }
                    ) {
                        AsyncImage(
                            model = item.uri,
                            imageLoader = imageLoader,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        SelectBox(item.id in checked, Modifier.align(Alignment.BottomEnd).padding(10.dp))
                    }
                }
            }
            if (huawei != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { send(huawei) }.padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF1592FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, tint = Color.White)
                    }
                    Column(modifier = Modifier.padding(start = 16.dp)) {
                        Text("Huawei Share", color = FolioText, fontSize = 17.sp)
                        Text("Send to nearby devices", color = FolioSubtle, fontSize = 14.sp)
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = Color(0xFF383838))
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                items(targets.filter { it !== huawei }, key = { "${it.activityInfo.packageName}/${it.activityInfo.name}" }) { target ->
                    val label = remember(target) { target.loadLabel(context.packageManager).toString() }
                    val icon = remember(target) { target.loadIcon(context.packageManager) }
                    ShareTarget(label, onClick = { send(target) }) {
                        AsyncImage(
                            model = icon,
                            imageLoader = imageLoader,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                        )
                    }
                }
                item(key = "more") {
                    ShareTarget("More", onClick = { send(null) }) { RoundIcon(Icons.Rounded.MoreHoriz) }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = Color(0xFF383838))
            Row(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                ShareTarget("Copy", onClick = {
                    withUris { uris ->
                        val clip = ClipData.newUri(context.contentResolver, "Folio", uris.first())
                        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                }) { RoundIcon(Icons.Rounded.ContentCopy) }
                if (chosen.size == 1 && !chosen.first().isVideo) {
                    val photo = chosen.first()
                    ShareTarget("Print", onClick = {
                        runCatching {
                            PrintHelper(context).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }
                                .printBitmap(photo.name, photo.uri)
                        }.onSuccess { onDismiss() }
                            .onFailure { Toast.makeText(context, "Couldn't print", Toast.LENGTH_SHORT).show() }
                    }) { RoundIcon(Icons.Rounded.Print) }
                }
            }
        }
    }
}

@Composable
private fun PrivacyRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = FolioText, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ShareTarget(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        modifier = Modifier.width(78.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon()
        Spacer(Modifier.height(8.dp))
        Text(label, color = FolioText, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RoundIcon(icon: ImageVector) {
    Box(
        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF333333)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = FolioText)
    }
}
