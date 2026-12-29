package com.folio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val RULER_TOP = 0
private const val CLIP_TOP = 20
private const val CLIP_HEIGHT = 52
private const val OVERLAY_TOP = 76
private const val AUDIO_TOP = 118
private const val LANE_HEIGHT = 19
private const val TIMELINE_HEIGHT = 160

private enum class Edge { START, END, BODY }

private class Lane(val id: Long, val start: Long, val end: Long, val lane: Int)

private fun lanes(items: List<Triple<Long, Long, Long>>): List<Lane> {
    val ends = longArrayOf(Long.MIN_VALUE, Long.MIN_VALUE)
    return items.sortedBy { it.second }.map { (id, start, end) ->
        val lane = if (ends[0] <= start) 0 else if (ends[1] <= start) 1 else if (ends[0] <= ends[1]) 0 else 1
        ends[lane] = max(ends[lane], end)
        Lane(id, start, end, lane)
    }
}

@Composable
internal fun VideoTimeline(state: VideoEditorState, modifier: Modifier) {
    val density = LocalDensity.current
    var pxPerSecond by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
    val measurer = rememberTextMeasurer(64)

    fun overlayLanes() = lanes(state.project.overlays.map { Triple(it.id, it.startMs, it.endMs) })
    fun audioLanes() = lanes(state.project.audio.map { Triple(it.id, it.startMs, it.endMs) })

    fun selectedSpan(): Triple<Long, Long, ClosedFloatingPointRange<Float>>? {
        val id = state.selected ?: return null
        val project = state.project
        val index = project.clips.indexOfFirst { it.id == id }
        fun row(top: Int, height: Int) = with(density) { top.dp.toPx()..(top + height).dp.toPx() }
        if (index >= 0) {
            val start = project.clipStart(index)
            return Triple(start, start + project.clips[index].durationMs, row(CLIP_TOP, CLIP_HEIGHT))
        }
        overlayLanes().firstOrNull { it.id == id }?.let {
            return Triple(it.start, it.end, row(OVERLAY_TOP + it.lane * (LANE_HEIGHT + 2), LANE_HEIGHT))
        }
        audioLanes().firstOrNull { it.id == id }?.let {
            return Triple(it.start, it.end, row(AUDIO_TOP + it.lane * (LANE_HEIGHT + 2), LANE_HEIGHT))
        }
        return null
    }

    fun drag(edge: Edge, deltaMs: Long) {
        val id = state.selected ?: return
        val project = state.project
        val total = project.durationMs
        val index = project.clips.indexOfFirst { it.id == id }
        if (index >= 0) {
            val clip = project.clips[index]
            val rate = if (clip.isImage) 1f else clip.speed
            val source = (deltaMs * rate).roundToLong()
            val next = when {
                clip.isImage -> {
                    val length = clip.trimmedMs + if (edge == Edge.END) deltaMs else -deltaMs
                    project.trim(id, clip.inMs, clip.inMs + length.coerceIn(200, 600_000))
                }
                edge == Edge.START -> project.trim(id, min(clip.inMs + source, clip.outMs - 200), clip.outMs)
                else -> project.trim(id, clip.inMs, max(clip.outMs + source, clip.inMs + 200))
            }
            val change = next.clips[index].durationMs - clip.durationMs
            state.apply(next, "trim$id$edge")
            if (edge == Edge.START) state.player.seek(state.time + change)
            return
        }
        project.overlays.firstOrNull { it.id == id }?.let { item ->
            state.editOverlay("move$edge") {
                when (edge) {
                    Edge.START -> it.copy(startMs = (item.startMs + deltaMs).coerceIn(0, item.endMs - 200))
                    Edge.END -> it.copy(endMs = (item.endMs + deltaMs).coerceIn(item.startMs + 200, max(total, item.startMs + 200)))
                    Edge.BODY -> {
                        val length = item.endMs - item.startMs
                        val start = (item.startMs + deltaMs).coerceIn(0, max(0, total - length))
                        it.copy(startMs = start, endMs = start + length)
                    }
                }
            }
        }
        project.audio.firstOrNull { it.id == id }?.let { item ->
            state.editTrack("move$edge") {
                when (edge) {
                    Edge.START -> {
                        val change = deltaMs.coerceIn(-min(item.inMs, item.startMs), item.durationMs - 200)
                        it.copy(startMs = item.startMs + change, inMs = item.inMs + change)
                    }
                    Edge.END -> it.copy(outMs = (item.outMs + deltaMs).coerceIn(item.inMs + 200, max(item.sourceMs, item.inMs + 200)))
                    Edge.BODY -> it.copy(startMs = (item.startMs + deltaMs).coerceIn(0, max(0, total - 200)))
                }
            }
        }
    }

    Box(modifier.height(TIMELINE_HEIGHT.dp).clipToBounds().background(Color(0xFF0B0B0B))) {
        Canvas(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val center = size.width / 2f
                        fun perMs() = pxPerSecond / 1000f
                        fun xOf(time: Long) = center + (time - state.time) * perMs()
                        val span = selectedSpan()
                        var edge: Edge? = null
                        if (span != null && down.position.y in span.third) {
                            val reach = 18.dp.toPx()
                            val x0 = xOf(span.first)
                            val x1 = xOf(span.second)
                            edge = when {
                                abs(down.position.x - x1) < reach -> Edge.END
                                abs(down.position.x - x0) < reach -> Edge.START
                                down.position.x in x0..x1 && state.selectedClip == null -> Edge.BODY
                                else -> null
                            }
                        }
                        var moved = false
                        var travelled = 0f
                        var scrub = state.time.toFloat()
                        var carry = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                moved = true
                                edge = null
                                pxPerSecond = (pxPerSecond * event.calculateZoom()).coerceIn(8.dp.toPx(), 320.dp.toPx())
                            } else {
                                val delta = pressed.first().positionChange()
                                travelled += abs(delta.x)
                                if (!moved && travelled > viewConfiguration.touchSlop) {
                                    moved = true
                                    state.player.pause()
                                }
                                if (moved) {
                                    val active = edge
                                    if (active == null) {
                                        scrub = (scrub - delta.x / perMs()).coerceIn(0f, state.project.durationMs.toFloat())
                                        state.player.seek(scrub.toLong())
                                    } else {
                                        carry += delta.x / perMs()
                                        val step = carry.toLong()
                                        if (abs(step) >= 20) {
                                            carry -= step
                                            drag(active, step)
                                        }
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                        if (!moved) {
                            val y = down.position.y
                            val time = state.time + ((down.position.x - center) / perMs()).toLong()
                            val project = state.project
                            val overlayTop = OVERLAY_TOP.dp.toPx()
                            val audioTop = AUDIO_TOP.dp.toPx()
                            val hit: Long? = when {
                                y >= CLIP_TOP.dp.toPx() && y < overlayTop -> {
                                    val boundary = (1 until project.clips.size).firstOrNull {
                                        abs(xOf(project.clipStart(it)) - down.position.x) < 12.dp.toPx()
                                    }
                                    if (boundary != null) {
                                        state.selected = project.clips[boundary].id
                                        state.panel = Panel.TRANSITION
                                        project.clips[boundary].id
                                    } else if (time >= 0 && time < project.durationMs) {
                                        project.clips.getOrNull(project.clipIndexAt(time))?.id
                                    } else null
                                }
                                y >= overlayTop && y < audioTop -> {
                                    val lane = ((y - overlayTop) / (LANE_HEIGHT + 2).dp.toPx()).toInt()
                                    overlayLanes().lastOrNull { it.lane == lane && time >= it.start && time < it.end }?.id
                                }
                                y >= audioTop -> {
                                    val lane = ((y - audioTop) / (LANE_HEIGHT + 2).dp.toPx()).toInt()
                                    audioLanes().lastOrNull { it.lane == lane && time >= it.start && time < it.end }?.id
                                }
                                else -> state.selected
                            }
                            if (hit != state.selected || hit == null) state.panel = null
                            state.selected = hit
                        }
                        state.commit()
                    }
                }
        ) {
            val project = state.project
            val time = state.time
            val perMs = pxPerSecond / 1000f
            val center = size.width / 2f
            fun x(t: Long) = center + (t - time) * perMs

            drawRuler(measurer, time, project.durationMs, perMs)

            var start = 0L
            val top = CLIP_TOP.dp.toPx()
            val height = CLIP_HEIGHT.dp.toPx()
            project.clips.forEach { clip ->
                val x0 = x(start)
                val x1 = x(start + clip.durationMs) - 2.dp.toPx()
                start += clip.durationMs
                if (x1 < 0 || x0 > size.width) return@forEach
                clipRect(x0, top, max(x1, x0 + 1f), top + height) {
                    drawRect(Color(0xFF262B33), Offset(x0, top), Size(x1 - x0, height))
                    val frames = state.thumbnails[state.thumbKey(clip)].orEmpty()
                    if (frames.isNotEmpty()) {
                        val tile = height
                        var at = x0 + max(0f, ((-x0) / tile).toInt() * tile)
                        while (at < x1 && at < size.width) {
                            val fraction = ((at - x0 + tile / 2) / (x1 - x0).coerceAtLeast(1f)).coerceIn(0f, 0.999f)
                            val source = clip.inMs + clip.sourceOffsetAt((fraction * clip.durationMs).toLong())
                            val image = frames[(source * frames.size / clip.sourceMs.coerceAtLeast(1)).toInt().coerceIn(0, frames.lastIndex)]
                            val side = min(image.width, image.height)
                            drawImage(
                                image,
                                srcOffset = IntOffset((image.width - side) / 2, (image.height - side) / 2),
                                srcSize = IntSize(side, side),
                                dstOffset = IntOffset(at.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(tile.roundToInt(), tile.roundToInt())
                            )
                            at += tile
                        }
                    }
                    val tags = buildList {
                        if (clip.curve != SpeedCurve.NONE) add(clip.curve.label)
                        else if (clip.speed != 1f) add(speedLabel(clip.speed))
                        if (clip.reversed) add("reversed")
                        if (!clip.isImage && clip.hasAudio && clip.volume == 0f) add("muted")
                        if (clip.effect != VideoEffect.NONE) add(clip.effect.label)
                        if (clip.look != Look.NONE) add(clip.look.label)
                    }
                    val label = (listOf(formatTimecode(clip.durationMs, true)) + tags).joinToString(" · ")
                    drawTag(measurer, label, Offset(max(x0, 0f) + 4.dp.toPx(), top + 3.dp.toPx()))
                }
                if (clip.id != project.clips.first().id) {
                    val half = 8.dp.toPx()
                    val mid = top + height / 2
                    val active = clip.transition != VideoTransition.NONE
                    drawRoundRect(
                        if (active) FolioBlue else Color(0xFFDDDDDD),
                        Offset(x0 - half - 1.dp.toPx(), mid - half),
                        Size(half * 2, half * 2),
                        CornerRadius(4.dp.toPx())
                    )
                    val ink = if (active) Color.White else Color.Black
                    drawLine(ink, Offset(x0 - 5.dp.toPx(), mid - 4.dp.toPx()), Offset(x0 + 3.dp.toPx(), mid + 4.dp.toPx()), 1.5.dp.toPx())
                    drawLine(ink, Offset(x0 - 5.dp.toPx(), mid + 4.dp.toPx()), Offset(x0 + 3.dp.toPx(), mid - 4.dp.toPx()), 1.5.dp.toPx())
                }
            }

            val laneHeight = LANE_HEIGHT.dp.toPx()
            overlayLanes().forEach { lane ->
                val item = project.overlays.first { it.id == lane.id }
                val y = (OVERLAY_TOP + lane.lane * (LANE_HEIGHT + 2)).dp.toPx()
                val x0 = x(lane.start)
                val x1 = x(lane.end)
                if (x1 < 0 || x0 > size.width) return@forEach
                val color = when (item.kind) {
                    OverlayKind.TEXT -> Color(0xFFB5652A)
                    OverlayKind.STICKER -> Color(0xFF7D4FB0)
                    OverlayKind.SHAPE -> Color(0xFF8D7B22)
                    OverlayKind.IMAGE, OverlayKind.VIDEO -> Color(0xFF1F7C86)
                }
                drawRoundRect(color, Offset(x0, y), Size(x1 - x0, laneHeight), CornerRadius(5.dp.toPx()))
                val name = when (item.kind) {
                    OverlayKind.TEXT, OverlayKind.STICKER -> item.text.replace('\n', ' ').take(28)
                    OverlayKind.SHAPE -> item.shape.label
                    OverlayKind.IMAGE -> "Photo overlay"
                    OverlayKind.VIDEO -> "Video overlay"
                }
                clipRect(x0, y, max(x1, x0 + 1f), y + laneHeight) {
                    drawTag(measurer, name, Offset(max(x0, 0f) + 4.dp.toPx(), y + 2.dp.toPx()), false)
                }
            }

            audioLanes().forEach { lane ->
                val item = project.audio.first { it.id == lane.id }
                val y = (AUDIO_TOP + lane.lane * (LANE_HEIGHT + 2)).dp.toPx()
                val x0 = x(lane.start)
                val x1 = x(lane.end)
                if (x1 < 0 || x0 > size.width) return@forEach
                drawRoundRect(Color(0xFF1E5B3A), Offset(x0, y), Size(x1 - x0, laneHeight), CornerRadius(5.dp.toPx()))
                clipRect(x0, y, max(x1, x0 + 1f), y + laneHeight) {
                    val wave = state.waveforms[item.uri]
                    if (wave != null && wave.energy.isNotEmpty()) {
                        var at = max(x0, 0f)
                        while (at < min(x1, size.width)) {
                            val source = item.inMs + ((at - x0) / perMs).toLong()
                            val value = wave.energy.getOrElse((source / wave.stepMs).toInt()) { 0f }
                            val half = (value * 2.4f).coerceIn(0.04f, 1f) * laneHeight / 2
                            drawLine(Color(0xFF63D297), Offset(at, y + laneHeight / 2 - half), Offset(at, y + laneHeight / 2 + half), 2f)
                            at += 3.dp.toPx()
                        }
                    }
                    item.beats.forEach { beat ->
                        if (beat in item.inMs..item.outMs) {
                            drawCircle(Color(0xFFFFD400), 2.5.dp.toPx(), Offset(x(item.startMs + beat - item.inMs), y + laneHeight - 3.dp.toPx()))
                        }
                    }
                    drawTag(measurer, item.label, Offset(max(x0, 0f) + 4.dp.toPx(), y + 2.dp.toPx()), false)
                }
            }

            selectedSpan()?.let { (from, to, rows) ->
                val x0 = x(from)
                val x1 = x(to)
                val rowTop = rows.start
                val rowHeight = rows.endInclusive - rows.start
                drawRoundRect(Color.White, Offset(x0, rowTop), Size(x1 - x0, rowHeight), CornerRadius(5.dp.toPx()), style = Stroke(2.dp.toPx()))
                val handle = 11.dp.toPx()
                listOf(x0 - handle, x1).forEach { left ->
                    drawRoundRect(Color.White, Offset(left, rowTop), Size(handle, rowHeight), CornerRadius(4.dp.toPx()))
                    drawLine(
                        Color.Black,
                        Offset(left + handle / 2, rowTop + rowHeight * 0.3f),
                        Offset(left + handle / 2, rowTop + rowHeight * 0.7f),
                        2.dp.toPx()
                    )
                }
            }

            drawLine(Color.White, Offset(center, RULER_TOP.dp.toPx() + 14.dp.toPx()), Offset(center, size.height), 2.dp.toPx())
        }

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(y = (CLIP_TOP + 6).dp)
                .padding(end = 8.dp)
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .clickable { state.picking = Picking.CLIPS },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, "Add media", tint = Color.Black)
        }
    }
}

private fun DrawScope.drawRuler(measurer: TextMeasurer, time: Long, total: Long, perMs: Float) {
    val spacing = 72.dp.toPx()
    val step = listOf(200L, 500L, 1000L, 2000L, 5000L, 10_000L, 30_000L, 60_000L, 300_000L).firstOrNull { it * perMs >= spacing } ?: 600_000L
    val center = size.width / 2f
    var at = max(0L, ((time - center / perMs) / step).toLong() * step)
    while (at <= total + step && center + (at - time) * perMs < size.width) {
        val x = center + (at - time) * perMs
        val layout = measurer.measure(formatTimecode(at, step < 1000), TextStyle(fontSize = 9.sp, color = Color(0xFF777777)))
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, 2.dp.toPx()))
        drawCircle(Color(0xFF555555), 1.5.dp.toPx(), Offset(x + step * perMs / 2, 8.dp.toPx()))
        at += step
    }
}

private fun DrawScope.drawTag(measurer: TextMeasurer, text: String, at: Offset, plate: Boolean = true) {
    if (text.isEmpty()) return
    val layout = measurer.measure(text, TextStyle(fontSize = 10.sp, color = Color.White), maxLines = 1, softWrap = false)
    if (plate) {
        drawRoundRect(
            Color(0x99000000),
            Offset(at.x - 2.dp.toPx(), at.y),
            Size(layout.size.width + 4.dp.toPx(), layout.size.height.toFloat()),
            CornerRadius(3.dp.toPx())
        )
    }
    drawText(layout, topLeft = at)
}
