package com.folio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.text.format.Formatter
import android.view.Surface as AndroidSurface
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.ImageLoader
import coil.compose.AsyncImage
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class ViewerSession(
    val ids: List<Long>,
    val startId: Long,
    val slideshow: Boolean = false,
    val preview: Boolean = false
)

private class PhotoInfo(
    val exposure: List<List<String>>,
    val focalLength: String?,
    val model: String?,
    val histogram: FloatArray?
)

private fun trimmed(value: Double): String = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

private suspend fun readInfo(context: Context, item: MediaItem): PhotoInfo = withContext(Dispatchers.IO) {
    if (item.isVideo) return@withContext PhotoInfo(emptyList(), null, null, null)
    val exif = PhotoExport.readExif(context, item.uri)
    val iso = exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
    val seconds = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0) ?: 0.0
    val aperture = exif?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0) ?: 0.0
    val bias = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, 0.0) ?: 0.0
    val shutter = when {
        seconds <= 0.0 -> null
        seconds < 1.0 -> "1/${(1.0 / seconds).roundToInt()} s"
        else -> "${trimmed(seconds)} s"
    }
    val balance = when (exif?.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)) {
        0 -> "AWB"
        1 -> "MWB"
        else -> null
    }
    val flash = exif?.getAttributeInt(ExifInterface.TAG_FLASH, -1) ?: -1
    val equivalent = exif?.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0) ?: 0
    val focal = exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0) ?: 0.0
    val rows = listOf(
        listOfNotNull(iso?.let { "ISO: $it" }, shutter?.let { "S: $it" }, balance),
        listOfNotNull(
            if (iso != null) "EV: ${trimmed(bias)}" else null,
            if (aperture > 0.0) "F: ${trimmed(aperture)}" else null,
            if (flash >= 0) if (flash and 1 == 1) "Flash on" else "Flash off" else null
        )
    ).filter { it.isNotEmpty() }
    val histogram = runCatching {
        val bitmap = PhotoExport.decode(context, item.uri, 200)
        val bins = FloatArray(64)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        pixels.forEach {
            val level = (((it shr 16) and 255) * 299 + ((it shr 8) and 255) * 587 + (it and 255) * 114) / 1000
            bins[level / 4] += 1f
        }
        bitmap.recycle()
        val peak = bins.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        FloatArray(bins.size) { bins[it] / peak }
    }.getOrNull()
    PhotoInfo(
        exposure = rows,
        focalLength = when {
            equivalent > 0 -> "Focal length: $equivalent mm (equivalent to 35 mm focal length film)"
            focal > 0.0 -> "Focal length: ${trimmed(focal)} mm"
            else -> null
        },
        model = exif?.getAttribute(ExifInterface.TAG_MODEL),
        histogram = histogram
    )
}

private suspend fun recognizeText(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = PhotoExport.decode(context, uri, 1600)
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        try {
            Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text.trim()
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
    }.getOrDefault("")
}

@Composable
internal fun ViewerScreen(
    items: List<MediaItem>,
    session: ViewerSession,
    imageLoader: ImageLoader,
    focusId: Long?,
    onFocused: () -> Unit,
    selectedIds: List<Long>,
    onToggleSelected: (Long) -> Unit,
    hiddenMediaIds: Set<Long>,
    onClose: () -> Unit,
    onShare: (MediaItem) -> Unit,
    onToggleFavourite: (MediaItem, Boolean) -> Unit,
    onEdit: (MediaItem) -> Unit,
    onInAppEdit: (MediaItem) -> Unit,
    onExternalEdit: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
    onToggleHide: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    val pager = rememberPagerState(
        initialPage = items.indexOfFirst { it.id == session.startId }.coerceAtLeast(0)
    ) { items.size }
    var playing by remember { mutableStateOf(session.slideshow) }
    var chrome by remember { mutableStateOf(!session.slideshow) }
    var showInfo by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    val dismissedText = remember { mutableStateListOf<Long>() }
    var playingVideoId by remember { mutableStateOf<Long?>(null) }
    var videoPaused by remember { mutableStateOf(false) }
    var videoMuted by remember { mutableStateOf(false) }
    var videoPosMs by remember { mutableLongStateOf(0L) }
    var videoDurationMs by remember { mutableLongStateOf(0L) }
    var seekRequestMs by remember { mutableStateOf<Long?>(null) }

    BackHandler { onClose() }
    BackHandler(enabled = showInfo) { showInfo = false }

    LaunchedEffect(focusId, items) {
        val index = items.indexOfFirst { it.id == focusId }
        if (index >= 0) {
            pager.scrollToPage(index)
            onFocused()
        }
    }
    val current = items.getOrNull(pager.currentPage.coerceAtMost(items.lastIndex)) ?: return
    LaunchedEffect(current.id) {
        if (playingVideoId != null && playingVideoId != current.id) {
            playingVideoId = null
            videoPaused = false
            videoPosMs = 0L
            videoDurationMs = 0L
            seekRequestMs = null
        }
    }
    LaunchedEffect(playing, pager.currentPage, items.size, playingVideoId) {
        if (playing && items.size > 1 && playingVideoId != current.id) {
            delay(3000L)
            pager.animateScrollToPage((pager.currentPage + 1) % items.size)
        }
    }
    val place by produceState<PlaceName?>(null, current.id) {
        value = null
        value = PlaceRepository.placeFor(context, current)
    }
    val info by produceState<PhotoInfo?>(null, current.id, showInfo) {
        value = null
        if (showInfo) value = readInfo(context, current)
    }
    val text by produceState("", current.id, playing) {
        value = ""
        if (!current.isVideo && !session.preview && !playing) {
            delay(700L)
            value = recognizeText(context, current.uri)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pager,
                key = { items.getOrNull(it)?.id ?: it.toLong() },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = items.getOrNull(page) ?: return@HorizontalPager
                Box(
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures {
                            when {
                                showInfo -> showInfo = false
                                playing -> {
                                    playing = false
                                    chrome = true
                                }
                                else -> chrome = !chrome
                            }
                        }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    val isPlayingThisVideo = item.isVideo && playingVideoId == item.id && page == pager.currentPage
                    if (isPlayingThisVideo) {
                        VideoPlayerSurface(
                            uri = item.uri,
                            initialAspect = if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height else 16f / 9f,
                            paused = videoPaused,
                            muted = videoMuted,
                            seekToMs = seekRequestMs,
                            onSeekConsumed = { seekRequestMs = null },
                            onProgress = { pos, dur ->
                                videoPosMs = pos
                                if (dur > 0L) videoDurationMs = dur
                            },
                            onPauseChanged = { videoPaused = it },
                            onComplete = {
                                playingVideoId = null
                                videoPaused = false
                                videoPosMs = 0L
                                chrome = true
                            },
                            onError = {
                                Toast.makeText(context, "Can't play this video", Toast.LENGTH_SHORT).show()
                                playingVideoId = null
                                videoPaused = false
                                chrome = true
                            }
                        )
                    } else {
                        AsyncImage(
                            model = item.uri,
                            imageLoader = imageLoader,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (item.isVideo) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99000000))
                                        .clickable {
                                            playing = false
                                            playingVideoId = item.id
                                            videoPaused = false
                                            videoPosMs = 0L
                                            videoDurationMs = item.durationMs
                                            chrome = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Play video",
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                                Text(
                                    formatDuration(item.durationMs),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x99000000))
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (chrome) {
                Column(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black)
                            .statusBarsPadding()
                            .height(60.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderAction(Glyph.BACK, "Back", onClose)
                        val taken = Instant.ofEpochMilli(current.timeMs).atZone(ZoneId.systemDefault())
                        val where = place?.let {
                            if (it.district == it.city) it.district else "${it.district} ${it.city}"
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                            Text(
                                taken.format(DateTimeFormatter.ofPattern("d MMMM yyyy")),
                                color = FolioText,
                                fontSize = 19.sp,
                                maxLines = 1
                            )
                            Text(
                                listOfNotNull(taken.format(DateTimeFormatter.ofPattern("HH:mm")), where).joinToString(" "),
                                color = FolioSubtle,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (session.preview) {
                            SelectBox(
                                current.id in selectedIds,
                                Modifier.clickable { onToggleSelected(current.id) }.padding(8.dp)
                            )
                        } else {
                            HeaderAction(Glyph.INFO, "Details") { showInfo = !showInfo }
                        }
                    }
                    if (showInfo) InfoPanel(current, info)
                }

                if (!session.preview) {
                    Column(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (text.length >= 12 && current.id !in dismissedText) {
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 14.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xE62A2A2A)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Extract text",
                                    color = FolioText,
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable { showText = true }.padding(start = 18.dp, top = 10.dp, bottom = 10.dp, end = 10.dp)
                                )
                                Text(
                                    "✕",
                                    color = FolioSubtle,
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable { dismissedText.add(current.id) }.padding(start = 6.dp, top = 10.dp, bottom = 10.dp, end = 16.dp)
                                )
                            }
                        }
                        if (current.isVideo && playingVideoId == current.id) {
                            val totalMs = videoDurationMs.coerceAtLeast(current.durationMs).coerceAtLeast(1L)
                            VideoControlBar(
                                positionMs = videoPosMs.coerceIn(0L, totalMs),
                                durationMs = totalMs,
                                paused = videoPaused,
                                muted = videoMuted,
                                onTogglePause = { videoPaused = !videoPaused },
                                onToggleMute = { videoMuted = !videoMuted },
                                onSeek = { target ->
                                    videoPosMs = target
                                    seekRequestMs = target
                                }
                            )
                        }
                        ViewerActions(
                            item = current,
                            hidden = current.id in hiddenMediaIds,
                            onShare = {
                                videoPaused = true
                                onShare(current)
                            },
                            onToggleFavourite = { onToggleFavourite(current, !current.isFavorite) },
                            onEdit = {
                                videoPaused = true
                                onEdit(current)
                            },
                            onDelete = {
                                videoPaused = true
                                onDelete(current)
                            },
                            onSlideshow = {
                                playingVideoId = null
                                showInfo = false
                                chrome = false
                                playing = true
                            },
                            onToggleHide = {
                                videoPaused = true
                                onToggleHide(current)
                            },
                            onInAppEdit = {
                                videoPaused = true
                                onInAppEdit(current)
                            },
                            onExternalEdit = {
                                videoPaused = true
                                onExternalEdit(current)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showText) {
        FolioSheet({ showText = false }) {
            SelectionContainer {
                Text(
                    text,
                    color = FolioText,
                    fontSize = 15.sp,
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(8.dp)
                )
            }
            SheetButton("COPY ALL", FolioBlue, Modifier.fillMaxWidth()) {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Folio", text))
                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                showText = false
            }
        }
    }
}

@Composable
private fun ViewerActions(
    item: MediaItem,
    hidden: Boolean,
    onShare: () -> Unit,
    onToggleFavourite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSlideshow: () -> Unit,
    onToggleHide: () -> Unit,
    onInAppEdit: () -> Unit,
    onExternalEdit: () -> Unit
) {
    val burst = remember { Animatable(1f) }
    val pop = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(item.id to item.isFavorite) }
    LaunchedEffect(item.id, item.isFavorite) {
        val became = seen.first == item.id && !seen.second && item.isFavorite
        seen = item.id to item.isFavorite
        if (became) {
            pop.snapTo(0.5f)
            burst.snapTo(0f)
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow))
            burst.animateTo(1f, tween(350))
        } else {
            pop.snapTo(1f)
            burst.snapTo(1f)
        }
    }
    val heart = Modifier
        .drawBehind {
            val progress = burst.value
            if (progress < 1f) {
                repeat(8) { index ->
                    val angle = index * Math.PI / 4
                    val radius = size.width * (0.55f + progress * 0.4f)
                    drawCircle(
                        FolioBlue.copy(alpha = 1f - progress),
                        1.8.dp.toPx(),
                        Offset(center.x + (cos(angle) * radius).toFloat(), center.y + (sin(angle) * radius).toFloat())
                    )
                }
            }
        }
        .graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        }

    ActionBar(
        listOf(
            BarAction(Glyph.SHARE, "Share", onClick = onShare),
            BarAction(
                if (item.isFavorite) Glyph.HEART_FILLED else Glyph.HEART,
                if (item.isFavorite) "Unfavourite" else "Favourite",
                active = item.isFavorite,
                iconModifier = heart,
                onClick = onToggleFavourite
            ),
            BarAction(Glyph.EDIT, "Edit", onClick = onEdit),
            BarAction(Glyph.TRASH, "Delete", onClick = onDelete),
            BarAction(
                Glyph.MORE,
                "More",
                menu = buildList {
                    add("Slideshow" to onSlideshow)
                    add((if (hidden) "Unhide" else "Hide") to onToggleHide)
                    if (!item.isVideo) add("Edit in Folio" to onInAppEdit)
                    add("Open in another editor" to onExternalEdit)
                }
            )
        )
    )
}

@Composable
private fun InfoPanel(item: MediaItem, info: PhotoInfo?) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xD9222222))
    ) {
        val histogram = info?.histogram
        if (histogram != null) {
            Canvas(modifier = Modifier.matchParentSize().padding(horizontal = 24.dp, vertical = 72.dp)) {
                val path = Path().apply {
                    moveTo(0f, size.height)
                    histogram.forEachIndexed { index, value ->
                        lineTo(size.width * index / (histogram.size - 1), size.height * (1f - value))
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path, Color(0x26FFFFFF))
            }
        }
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                item.name.substringBeforeLast('.'),
                color = FolioText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            )
            info?.exposure?.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    row.forEach { value ->
                        Text(value, color = FolioText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(4.dp))
                }
            }
            info?.focalLength?.let { Text(it, color = FolioText, fontSize = 13.sp) }
            Spacer(Modifier.height(72.dp))
            val details = listOfNotNull(
                if (item.width > 0) "${item.width}×${item.height}  ${Formatter.formatFileSize(context, item.sizeBytes)}"
                else Formatter.formatFileSize(context, item.sizeBytes),
                if (item.isVideo) "Duration:  ${formatDuration(item.durationMs)}" else null,
                info?.model?.let { "Device model:  $it" },
                "Path:  Internal storage/${item.relativePath}${item.name}"
            )
            details.forEach { Text(it, color = FolioText, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun VideoControlBar(
    positionMs: Long,
    durationMs: Long,
    paused: Boolean,
    muted: Boolean,
    onTogglePause: () -> Unit,
    onToggleMute: () -> Unit,
    onSeek: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xD91A1A1A))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onTogglePause, modifier = Modifier.size(36.dp)) {
            Icon(
                if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = if (paused) "Play" else "Pause",
                tint = FolioText
            )
        }
        Text(formatDuration(positionMs), color = FolioText, fontSize = 12.sp)
        Slider(
            value = positionMs.toFloat(),
            valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
            onValueChange = { onSeek(it.toLong()) },
            colors = SliderDefaults.colors(
                thumbColor = FolioBlue,
                activeTrackColor = FolioBlue,
                inactiveTrackColor = Color(0x55FFFFFF)
            ),
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
        )
        Text(formatDuration(durationMs), color = FolioSubtle, fontSize = 12.sp)
        IconButton(onClick = onToggleMute, modifier = Modifier.size(36.dp)) {
            Icon(
                if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                contentDescription = if (muted) "Unmute" else "Mute",
                tint = FolioText
            )
        }
    }
}

@Composable
private fun VideoPlayerSurface(
    uri: Uri,
    initialAspect: Float,
    paused: Boolean,
    muted: Boolean,
    seekToMs: Long?,
    onSeekConsumed: () -> Unit,
    onProgress: (Long, Long) -> Unit,
    onPauseChanged: (Boolean) -> Unit,
    onComplete: () -> Unit,
    onError: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestPaused by rememberUpdatedState(paused)
    val latestMuted by rememberUpdatedState(muted)
    val latestOnComplete by rememberUpdatedState(onComplete)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnPauseChanged by rememberUpdatedState(onPauseChanged)

    var aspect by remember(uri) { mutableFloatStateOf(initialAspect.coerceIn(0.25f, 4f)) }
    var playerRef by remember(uri) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(uri) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                playerRef?.let { mp ->
                    runCatching {
                        if (mp.isPlaying) {
                            mp.pause()
                            latestOnPauseChanged(true)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(playerRef, prepared, paused) {
        val mp = playerRef ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        runCatching {
            if (paused) {
                if (mp.isPlaying) mp.pause()
            } else {
                if (!mp.isPlaying) mp.start()
            }
        }
    }

    LaunchedEffect(playerRef, prepared, muted) {
        val mp = playerRef ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        val vol = if (muted) 0f else 1f
        runCatching { mp.setVolume(vol, vol) }
    }

    LaunchedEffect(playerRef, prepared, seekToMs) {
        val target = seekToMs ?: return@LaunchedEffect
        val mp = playerRef ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        runCatching { mp.seekTo(target.toInt()) }
        onSeekConsumed()
    }

    LaunchedEffect(playerRef, prepared) {
        val mp = playerRef ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        while (true) {
            runCatching {
                latestOnProgress(mp.currentPosition.toLong(), mp.duration.toLong())
            }
            delay(250L)
        }
    }

    DisposableEffect(uri) {
        onDispose {
            prepared = false
            playerRef?.let { mp ->
                runCatching {
                    mp.stop()
                }
                runCatching {
                    mp.release()
                }
            }
            playerRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.aspectRatio(aspect),
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var surface: AndroidSurface? = null

                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            val s = AndroidSurface(st)
                            surface = s
                            val mp = MediaPlayer()
                            playerRef = mp
                            runCatching {
                                mp.setDataSource(context, uri)
                                mp.setSurface(s)
                                mp.setOnVideoSizeChangedListener { _, w, h ->
                                    if (w > 0 && h > 0) aspect = (w.toFloat() / h).coerceIn(0.25f, 4f)
                                }
                                mp.setOnPreparedListener { ready ->
                                    prepared = true
                                    val vol = if (latestMuted) 0f else 1f
                                    ready.setVolume(vol, vol)
                                    latestOnProgress(0L, ready.duration.toLong())
                                    if (!latestPaused) ready.start()
                                }
                                mp.setOnCompletionListener { latestOnComplete() }
                                mp.setOnErrorListener { _, _, _ ->
                                    latestOnError()
                                    true
                                }
                                mp.prepareAsync()
                            }.onFailure {
                                latestOnError()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            prepared = false
                            playerRef?.let { mp ->
                                runCatching { mp.release() }
                            }
                            playerRef = null
                            surface?.release()
                            surface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            }
        )
    }
}
