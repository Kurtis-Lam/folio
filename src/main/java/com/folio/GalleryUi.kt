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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val FolioBlue = Color(0xFF4D8DFF)
internal val FolioText = Color(0xFFE5E5E5)
internal val FolioSubtle = Color(0xFF999999)
internal val FolioField = Color(0xFF1A1A1A)
internal val FolioCard = Color(0xFF2F2F2F)
internal val FolioMenu = Color(0xFF202124)

internal const val ALL_PHOTOS_ALBUM_ID = "folio:all"
internal const val VIDEOS_ALBUM_ID = "folio:videos"
internal const val FAVOURITES_ALBUM_ID = "folio:favourites"

internal enum class MainTab(val label: String) {
    NAS("NAS"),
    PHOTOS("Photos"),
    ALBUMS("Albums"),
    DISCOVER("Discover")
}

internal enum class Glyph {
    BACK, ADD, LAYOUT, LAYOUT_ROWS, MORE, PIN, ALBUMS, DISCOVER, DRAG,
    CLOSE, SELECT_ALL, CHECK, EXPAND, SHARE, COMPARE, CREATE, TRASH, HEART, HEART_FILLED, EDIT, INFO,
    SAVE, ROTATE, MIRROR, CROP, ADJUST, MASK, FILTER, DOODLE, BLUR, PALETTE
}

@Composable
internal fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 24f
        val line = 1.6f * u
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, point(x1, y1), point(x2, y2), strokeWidth = line, cap = StrokeCap.Round)
        fun box(x: Float, y: Float, width: Float, height: Float) = drawRoundRect(
            color = tint,
            topLeft = point(x, y),
            size = Size(width * u, height * u),
            cornerRadius = CornerRadius(2.8f * u),
            style = Stroke(line)
        )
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
            Glyph.LAYOUT -> {
                box(2.5f, 2.5f, 8f, 8f)
                box(13.5f, 2.5f, 8f, 8f)
                box(2.5f, 13.5f, 8f, 8f)
                box(13.5f, 13.5f, 8f, 8f)
            }
            Glyph.LAYOUT_ROWS -> {
                box(3f, 2.5f, 18f, 8f)
                box(3f, 13.5f, 18f, 8f)
            }
            Glyph.MORE -> listOf(6.5f to 6.5f, 17.5f to 6.5f, 6.5f to 17.5f, 17.5f to 17.5f).forEach { (x, y) ->
                drawCircle(tint, radius = 1.8f * u, center = point(x, y))
            }
            Glyph.PIN -> {
                val path = Path().apply {
                    moveTo(12f * u, 17f * u)
                    cubicTo(2f * u, 8f * u, 6f * u, 2f * u, 12f * u, 2f * u)
                    cubicTo(18f * u, 2f * u, 22f * u, 8f * u, 12f * u, 17f * u)
                    close()
                }
                drawPath(path, tint, style = Stroke(line))
                drawCircle(tint, radius = 2.4f * u, center = point(12f, 8f), style = Stroke(line))
                stroke(5f, 16f, 3f, 21.5f)
                stroke(3f, 21.5f, 21f, 21.5f)
                stroke(21f, 21.5f, 19f, 16f)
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
            Glyph.DRAG -> {
                stroke(3f, 9f, 21f, 9f)
                stroke(3f, 15f, 21f, 15f)
            }
            Glyph.CLOSE -> {
                stroke(4f, 4f, 20f, 20f)
                stroke(20f, 4f, 4f, 20f)
            }
            Glyph.SELECT_ALL -> {
                box(2.5f, 6f, 15.5f, 15.5f)
                stroke(7f, 2.5f, 18.5f, 2.5f)
                stroke(21.5f, 5.5f, 21.5f, 17f)
                stroke(6.5f, 13.5f, 9.5f, 16.5f)
                stroke(9.5f, 16.5f, 14.5f, 11.5f)
            }
            Glyph.CHECK -> {
                stroke(5f, 12.5f, 10f, 17f)
                stroke(10f, 17f, 19f, 7.5f)
            }
            Glyph.EXPAND -> {
                stroke(3f, 10f, 3f, 3f)
                stroke(3f, 3f, 10f, 3f)
                stroke(14f, 21f, 21f, 21f)
                stroke(21f, 21f, 21f, 14f)
            }
            Glyph.SHARE -> {
                drawCircle(tint, 2.6f * u, point(14f, 4.5f), style = Stroke(line))
                drawCircle(tint, 2.6f * u, point(4.5f, 19f), style = Stroke(line))
                drawCircle(tint, 2.6f * u, point(20f, 19f), style = Stroke(line))
                stroke(12.6f, 6.8f, 6f, 16.8f)
                stroke(7.2f, 19f, 17.3f, 19f)
            }
            Glyph.COMPARE -> {
                box(2.5f, 2.5f, 13f, 13f)
                box(8.5f, 8.5f, 13f, 13f)
            }
            Glyph.CREATE -> {
                drawArc(tint, 130f, 280f, false, point(6.5f, 4f), Size(11f * u, 11f * u), style = Stroke(line, cap = StrokeCap.Round))
                stroke(8.5f, 13.8f, 9.5f, 17f)
                stroke(15.5f, 13.8f, 14.5f, 17f)
                stroke(9.5f, 17f, 14.5f, 17f)
                stroke(9.5f, 19.5f, 14.5f, 19.5f)
                stroke(10.5f, 22f, 13.5f, 22f)
                stroke(12f, 0.5f, 12f, 1.5f)
                stroke(2f, 9.5f, 3.5f, 9.5f)
                stroke(20.5f, 9.5f, 22f, 9.5f)
                stroke(4.5f, 2.5f, 5.5f, 3.5f)
                stroke(19.5f, 2.5f, 18.5f, 3.5f)
            }
            Glyph.TRASH -> {
                stroke(3f, 5f, 21f, 5f)
                stroke(9f, 2.5f, 15f, 2.5f)
                val can = Path().apply {
                    moveTo(5f * u, 5f * u)
                    lineTo(6f * u, 19f * u)
                    quadraticTo(6.3f * u, 21.5f * u, 9f * u, 21.5f * u)
                    lineTo(15f * u, 21.5f * u)
                    quadraticTo(17.7f * u, 21.5f * u, 18f * u, 19f * u)
                    lineTo(19f * u, 5f * u)
                }
                drawPath(can, tint, style = Stroke(line, cap = StrokeCap.Round))
                stroke(10f, 10f, 10f, 16f)
                stroke(14f, 10f, 14f, 16f)
            }
            Glyph.HEART, Glyph.HEART_FILLED -> {
                val heart = Path().apply {
                    moveTo(12f * u, 21f * u)
                    cubicTo(5f * u, 16f * u, 2f * u, 12.5f * u, 2f * u, 8.5f * u)
                    cubicTo(2f * u, 2.5f * u, 9.5f * u, 1.5f * u, 12f * u, 6.5f * u)
                    cubicTo(14.5f * u, 1.5f * u, 22f * u, 2.5f * u, 22f * u, 8.5f * u)
                    cubicTo(22f * u, 12.5f * u, 19f * u, 16f * u, 12f * u, 21f * u)
                    close()
                }
                if (glyph == Glyph.HEART_FILLED) drawPath(heart, tint)
                drawPath(heart, tint, style = Stroke(line))
            }
            Glyph.EDIT -> {
                val frame = Path().apply {
                    moveTo(13f * u, 3f * u)
                    lineTo(6f * u, 3f * u)
                    quadraticTo(3f * u, 3f * u, 3f * u, 6f * u)
                    lineTo(3f * u, 18f * u)
                    quadraticTo(3f * u, 21f * u, 6f * u, 21f * u)
                    lineTo(18f * u, 21f * u)
                    quadraticTo(21f * u, 21f * u, 21f * u, 18f * u)
                    lineTo(21f * u, 11f * u)
                }
                drawPath(frame, tint, style = Stroke(line, cap = StrokeCap.Round))
                stroke(11f, 13f, 21f, 3f)
            }
            Glyph.INFO -> {
                drawCircle(tint, 10f * u, point(12f, 12f), style = Stroke(line))
                stroke(12f, 11f, 12f, 17f)
                drawCircle(tint, 1.1f * u, point(12f, 7.5f))
            }
            Glyph.SAVE -> {
                box(3f, 3f, 18f, 18f)
                stroke(7f, 13f, 17f, 13f)
                stroke(9f, 7.5f, 15f, 7.5f)
            }
            Glyph.ROTATE -> {
                box(7f, 9f, 13f, 13f)
                drawArc(tint, 180f, 90f, false, point(3f, 3f), Size(14f * u, 14f * u), style = Stroke(line, cap = StrokeCap.Round))
                stroke(3f, 10f, 1.5f, 7.5f)
                stroke(3f, 10f, 5.5f, 8.5f)
            }
            Glyph.MIRROR -> {
                stroke(12f, 3f, 12f, 21f)
                val left = Path().apply {
                    moveTo(2.5f * u, 7f * u)
                    lineTo(8.5f * u, 12f * u)
                    lineTo(2.5f * u, 17f * u)
                    close()
                }
                val right = Path().apply {
                    moveTo(21.5f * u, 7f * u)
                    lineTo(15.5f * u, 12f * u)
                    lineTo(21.5f * u, 17f * u)
                    close()
                }
                drawPath(left, tint, style = Stroke(line))
                drawPath(right, tint)
            }
            Glyph.CROP -> {
                stroke(7f, 2f, 7f, 17f)
                stroke(7f, 17f, 22f, 17f)
                stroke(2f, 7f, 17f, 7f)
                stroke(17f, 7f, 17f, 22f)
            }
            Glyph.ADJUST -> {
                stroke(2f, 7f, 13f, 7f)
                drawCircle(tint, 3f * u, point(16f, 7f), style = Stroke(line))
                stroke(19f, 7f, 22f, 7f)
                stroke(2f, 17f, 5f, 17f)
                drawCircle(tint, 3f * u, point(8f, 17f), style = Stroke(line))
                stroke(11f, 17f, 22f, 17f)
            }
            Glyph.MASK -> {
                drawCircle(tint, 9f * u, point(12f, 12f), style = Stroke(line))
                drawCircle(tint, 3f * u, point(12f, 12f))
                stroke(17f, 5f, 21f, 2f)
            }
            Glyph.FILTER -> {
                drawCircle(tint, 5.5f * u, point(12f, 8f), style = Stroke(line))
                drawCircle(tint, 5.5f * u, point(8f, 15f), style = Stroke(line))
                drawCircle(tint, 5.5f * u, point(16f, 15f), style = Stroke(line))
            }
            Glyph.DOODLE -> {
                stroke(9f, 13f, 19f, 3f)
                stroke(19f, 3f, 21f, 5f)
                stroke(21f, 5f, 11f, 15f)
                stroke(11f, 15f, 9f, 13f)
                drawCircle(tint, 3f * u, point(6.5f, 17.5f), style = Stroke(line))
            }
            Glyph.BLUR -> {
                val drop = Path().apply {
                    moveTo(12f * u, 3f * u)
                    cubicTo(12f * u, 3f * u, 5.5f * u, 10.5f * u, 5.5f * u, 14.5f * u)
                    cubicTo(5.5f * u, 18.2f * u, 8.4f * u, 21f * u, 12f * u, 21f * u)
                    cubicTo(15.6f * u, 21f * u, 18.5f * u, 18.2f * u, 18.5f * u, 14.5f * u)
                    cubicTo(18.5f * u, 10.5f * u, 12f * u, 3f * u, 12f * u, 3f * u)
                    close()
                }
                drawPath(drop, tint, style = Stroke(line))
                drawCircle(tint.copy(alpha = 0.55f), 2.6f * u, point(12f, 14.8f))
            }
            Glyph.PALETTE -> {
                drawCircle(tint, 9.2f * u, point(12f, 12f), style = Stroke(line))
                drawCircle(Color(0xFFF44336), 1.8f * u, point(8.5f, 9f))
                drawCircle(Color(0xFFFFEB3B), 1.8f * u, point(13.5f, 7.8f))
                drawCircle(Color(0xFF4CAF50), 1.8f * u, point(16.6f, 11.8f))
                drawCircle(Color(0xFF4D8DFF), 1.8f * u, point(13.2f, 16f))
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
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset((-12).dp, 0.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = FolioMenu
        ) {
            entries.forEachIndexed { index, (label, action) ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = Color(0x26FFFFFF)
                    )
                }
                DropdownMenuItem(
                    text = { Text(label, fontSize = 16.sp) },
                    modifier = Modifier.height(50.dp).widthIn(min = 158.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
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
    titleSize: TextUnit = 21.sp,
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
            fontSize = titleSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (navigation != null) 6.dp else 12.dp)
        )
        actions()
    }
}

@Composable
internal fun BackHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    HeaderBar(title = title, navigation = { HeaderAction(Glyph.BACK, "Back", onBack) }, actions = actions)
}

@Composable
internal fun LargeTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = FolioText, fontSize = 34.sp, modifier = modifier)
}

@Composable
internal fun SearchPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(CircleShape)
            .background(FolioField)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = FolioSubtle, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text("Search", color = FolioSubtle, fontSize = 16.sp)
    }
}

@Composable
internal fun FolioBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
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
                val iconModifier = Modifier.size(26.dp)
                when (tab) {
                    MainTab.PHOTOS -> Icon(Icons.Rounded.Image, null, iconModifier, tint)
                    MainTab.ALBUMS -> GlyphIcon(Glyph.ALBUMS, tint, iconModifier)
                    MainTab.NAS -> Icon(Icons.Rounded.Cloud, null, iconModifier, tint)
                    MainTab.DISCOVER -> GlyphIcon(Glyph.DISCOVER, tint, iconModifier)
                }
                Text(tab.label, fontSize = 11.sp, color = if (active) FolioBlue else Color(0xFF8A8A8A), maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaThumb(
    item: MediaItem,
    imageLoader: ImageLoader,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    badge: String? = null,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    onExpand: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(FolioField)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        AsyncImage(
            model = item.thumbUri ?: item.uri,
            imageLoader = imageLoader,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (selected) Box(modifier = Modifier.fillMaxSize().background(Color(0x73FFFFFF)))
        val overlay = TextStyle(fontSize = 12.sp, shadow = Shadow(Color.Black, blurRadius = 6f))
        if (badge != null) {
            Text(
                badge,
                color = Color.White,
                style = overlay,
                modifier = Modifier.align(if (selecting) Alignment.BottomStart else Alignment.BottomEnd).padding(6.dp)
            )
        } else if (item.isVideo) {
            Text(
                formatDuration(item.durationMs),
                color = Color.White,
                style = overlay,
                modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
            )
        }
        if (selecting && onExpand != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clickable(onClick = onExpand)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x55000000)),
                contentAlignment = Alignment.Center
            ) {
                GlyphIcon(Glyph.EXPAND, Color.White, Modifier.size(14.dp).semantics { contentDescription = "Preview" })
            }
        }
        if (selecting) {
            SelectBox(selected, Modifier.align(Alignment.BottomEnd).padding(7.dp))
        }
    }
}

@Composable
internal fun SelectBox(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(shape)
            .background(if (checked) FolioBlue else Color(0x33000000))
            .border(1.5.dp, if (checked) FolioBlue else Color.White, shape),
        contentAlignment = Alignment.Center
    ) {
        if (checked) GlyphIcon(Glyph.CHECK, Color.White, Modifier.size(16.dp).semantics { contentDescription = "Selected" })
    }
}

@Composable
internal fun MediaGrid(
    items: List<MediaItem>,
    state: LazyGridState,
    selectedIds: List<Long>,
    imageLoader: ImageLoader,
    onTap: (Int) -> Unit,
    onLongPress: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    onExpand: ((Int) -> Unit)? = null
) {
    Box(modifier = modifier) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            state = state,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items.size, key = { items[it].id }) { index ->
                val item = items[index]
                MediaThumb(
                    item = item,
                    imageLoader = imageLoader,
                    selected = item.id in selectedIds,
                    onClick = { onTap(index) },
                    onLongClick = { onLongPress(item) },
                    modifier = Modifier.animateItem(),
                    selecting = selecting,
                    onExpand = onExpand?.let { expand -> { expand(index) } }
                )
            }
        }
        FastScroller(state = state, itemCount = items.size)
    }
}

@Composable
internal fun FastScroller(state: LazyGridState, itemCount: Int) {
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
internal fun EmptyState(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(width = 96.dp, height = 76.dp)) {
            val u = size.width / 96f
            rotate(degrees = 18f, pivot = Offset(62f * u, 36f * u)) {
                drawRoundRect(Color(0xFF2A2A2A), Offset(40f * u, 16f * u), Size(46f * u, 40f * u), CornerRadius(5f * u))
            }
            rotate(degrees = -14f, pivot = Offset(36f * u, 36f * u)) {
                drawRoundRect(Color(0xFF4A4A4A), Offset(12f * u, 14f * u), Size(48f * u, 42f * u), CornerRadius(5f * u))
                val hills = Path().apply {
                    moveTo(16f * u, 50f * u)
                    lineTo(30f * u, 32f * u)
                    lineTo(40f * u, 44f * u)
                    lineTo(46f * u, 38f * u)
                    lineTo(56f * u, 50f * u)
                    close()
                }
                drawPath(hills, Color(0xFF2A2A2A))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(message, color = FolioSubtle, fontSize = 14.sp)
    }
}

internal fun formatCount(count: Int): String = NumberFormat.getIntegerInstance().format(count)

internal fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
}