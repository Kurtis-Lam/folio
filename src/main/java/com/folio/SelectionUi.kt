package com.folio

import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.ImageLoader
import coil.compose.AsyncImage

internal val FolioDanger = Color(0xFFE0353B)

@Composable
internal fun FolioSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setGravity(Gravity.BOTTOM) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(FolioMenu)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            content = content
        )
    }
}

@Composable
internal fun SheetButton(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 16.sp)
    }
}

@Composable
internal fun ConfirmSheet(
    message: String,
    confirmLabel: String,
    confirmColor: Color,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    FolioSheet(onDismiss) {
        Text(
            message,
            color = FolioText,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetButton("CANCEL", FolioBlue, Modifier.weight(1f), onDismiss)
            Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color(0xFF444444)))
            SheetButton(confirmLabel, confirmColor, Modifier.weight(1f), onConfirm)
        }
    }
}

internal fun deleteMessage(items: List<MediaItem>): String {
    val single = items.singleOrNull()
    return when {
        single != null && single.isVideo -> "Delete this video?"
        single != null -> "Delete this photo?"
        else -> "Delete ${formatCount(items.size)} items?"
    }
}

@Composable
internal fun SelectionHeader(count: Int, onClose: () -> Unit, onSelectAll: () -> Unit) {
    val title = when (count) {
        0 -> "None selected"
        1 -> "1 item selected"
        else -> "${formatCount(count)} items selected"
    }
    HeaderBar(title = title, navigation = { HeaderAction(Glyph.CLOSE, "Cancel selection", onClose) }) {
        HeaderAction(Glyph.SELECT_ALL, "Select all", onSelectAll)
    }
}

internal class BarAction(
    val glyph: Glyph,
    val label: String,
    val enabled: Boolean = true,
    val active: Boolean = false,
    val menu: List<Pair<String, () -> Unit>> = emptyList(),
    val iconModifier: Modifier = Modifier,
    val onClick: () -> Unit = {}
)

@Composable
internal fun ActionBar(actions: List<BarAction>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .navigationBarsPadding()
            .height(60.dp)
    ) {
        actions.forEach { action -> ActionBarItem(action, Modifier.weight(1f)) }
    }
}

@Composable
private fun ActionBarItem(action: BarAction, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val tint = when {
        !action.enabled -> Color(0xFF555555)
        action.active -> FolioBlue
        else -> FolioText
    }
    Box(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = action.enabled) {
                if (action.menu.isEmpty()) action.onClick() else expanded = true
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(action.glyph, tint, Modifier.size(22.dp).then(action.iconModifier))
            Spacer(Modifier.height(5.dp))
            Text(action.label, color = tint, fontSize = 11.sp, maxLines = 1)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = FolioMenu
        ) {
            action.menu.forEach { (label, run) ->
                DropdownMenuItem(
                    text = { Text(label, fontSize = 16.sp) },
                    onClick = {
                        expanded = false
                        run()
                    }
                )
            }
        }
    }
}

@Composable
internal fun CompareScreen(items: List<MediaItem>, imageLoader: ImageLoader, onBack: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val rows = if (items.size == 2) items.chunked(1) else items.chunked(2)
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Column {
            BackHeader("Compare", onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .navigationBarsPadding()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            val limit = size.width * (scale - 1f) / 2f
                            offset = if (scale == 1f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    (offset.x + pan.x).coerceIn(-limit, limit),
                                    (offset.y + pan.y).coerceIn(-limit, limit)
                                )
                            }
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rows.forEach { row ->
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { item ->
                            Box(modifier = Modifier.weight(1f).fillMaxSize().clipToBounds()) {
                                AsyncImage(
                                    model = item.uri,
                                    imageLoader = imageLoader,
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
