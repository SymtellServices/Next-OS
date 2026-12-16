package com.symtell.nex

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*
import kotlinx.coroutines.delay

private data class Channel(val path: Path, val measure: PathMeasure, val direction: Int)

private fun channel(start: Offset, end: Offset, bend: Float, side: Int): Channel {
    val path =
        Path().apply {
            moveTo(start.x, start.y)
            cubicTo(
                start.x + (end.x - start.x) * .38f,
                start.y + bend,
                start.x + (end.x - start.x) * .6f,
                end.y - bend,
                end.x,
                end.y,
            )
        }
    return Channel(path, PathMeasure().apply { setPath(path, false) }, side)
}

// The frame clock is read only during drawing. Static policy has no repeating frame work.
@Composable
internal fun Immersion(
    device: Device,
    eco: String,
    accent: Color,
    allowed: Boolean,
    notice: Boolean,
    priority: Boolean,
    modifier: Modifier,
    open: () -> Unit,
) {
    var inView by remember { mutableStateOf(false) }
    val motion = allowed && inView
    val frame = remember { mutableLongStateOf(0L) }
    var contact by remember { mutableStateOf(Offset.Zero) }
    var touched by remember { mutableLongStateOf(-10000L) }
    val inbound = (device.rx ?: 0f) > .1f
    val outbound = (device.tx ?: 0f) > .1f
    val activity = notice || device.charging || inbound || outbound
    val idle =
        when (eco) {
            "Performance" -> 30
            "Adaptive" -> 15
            else -> 0
        }
    val peak = if (eco == "Efficiency") 30 else 60
    LaunchedEffect(motion, activity, idle, touched) {
        if (!motion) {
            frame.longValue = 0
            return@LaunchedEffect
        }
        while (true) {
            val active = activity || SystemClock.elapsedRealtime() - touched < 900L
            val fps = if (active) peak else idle
            if (fps == 0) break
            frame.longValue = SystemClock.elapsedRealtime()
            delay((1000L + fps - 1) / fps)
        }
    }
    val tint = if (notice && priority) Amber else accent
    Box(
        modifier
            .clipToBounds()
            .onGloballyPositioned { inView = !it.boundsInWindow().isEmpty }
            .pointerInput(motion) {
                if (motion)
                    awaitPointerEventScope {
                        while (true) {
                            val change =
                                awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {
                                    it.changedToDownIgnoreConsumed()
                                }
                            if (change != null) {
                                contact = change.position
                                touched = SystemClock.elapsedRealtime()
                            }
                        }
                    }
            }
            .clickable(
                role = Role.Button,
                onClickLabel = if (notice) "Open notifications" else "Open Device Core",
                onClick = open,
            )
            .drawWithCache {
                val w = size.width
                val h = size.height
                val r = min(min(w * .31f, h * .355f), 210.dp.toPx())
                val c = Offset(w * .5f, h * .5f - 10.dp.toPx())
                val halo =
                    Brush.radialGradient(
                        listOf(tint.copy(.25f), tint.copy(.12f), Color.Transparent),
                        c,
                        r * 1.65f,
                    )
                val lens =
                    Brush.radialGradient(
                        listOf(Color(0xFF050D1C), Color(0xFF0B1A31), Color(0xFF193958)),
                        c,
                        r,
                    )
                val stroke =
                    Brush.sweepGradient(listOf(tint, Violet, tint.copy(.42f), tint, Ice, tint), c)
                val glass =
                    Brush.radialGradient(
                        listOf(Color(0xFF122A45), Color(0xFF061224), Color(0xFF030B1D)),
                        c - Offset(.22f * r, .38f * r),
                        r * 1.03f,
                    )
                val corona =
                    Brush.radialGradient(
                        0f to Color.Transparent,
                        .74f to Color.Transparent,
                        .9f to tint.copy(.10f),
                        .94f to tint.copy(.18f),
                        1f to Color.Transparent,
                        center = c,
                        radius = r * 1.08f,
                    )
                val etching = Path()
                for (i in 0..179) {
                    val a = i * PI / 90
                    val u = Offset(cos(a).toFloat(), sin(a).toFloat())
                    val inner = c + u * (r * .68f)
                    val outer = c + u * (r * (.735f + .019f * cos(6 * a).toFloat()))
                    etching.moveTo(inner.x, inner.y)
                    etching.lineTo(outer.x, outer.y)
                }
                val plane = Path()
                val horizon = c.y + r * .36f
                for (i in -10..10) {
                    plane.moveTo(c.x + i * w * .018f, horizon)
                    plane.lineTo(c.x + i * w * .145f, h)
                }
                for (i in 1..11) {
                    val y = horizon + (h - horizon) * i * i / 121f
                    plane.moveTo(0f, y)
                    plane.lineTo(w, y)
                }
                val floor =
                    Brush.verticalGradient(
                        listOf(Color.Transparent, tint.copy(.16f), Color.Transparent),
                        horizon,
                        h,
                    )
                val channels = buildList {
                    for (side in listOf(-1, 1)) for (j in -3..3) {
                        add(
                            channel(
                                Offset(c.x + side * w * .5f, c.y + r * j * .31f),
                                c + Offset(side * r * .78f, r * j * .1f),
                                j * r * .14f,
                                side,
                            )
                        )
                    }
                }
                val dial = Path()
                for (i in 0..119) {
                    val a = i * PI / 60
                    val unit = Offset(cos(a).toFloat(), sin(a).toFloat())
                    val p = c + unit * r
                    val q = c + unit * (r * (if (i % 10 == 0) 1.075f else 1.025f))
                    dial.moveTo(p.x, p.y)
                    dial.lineTo(q.x, q.y)
                }
                val base = c + Offset(0f, r * 1.21f)
                val pool =
                    Brush.radialGradient(listOf(tint.copy(.48f), Color.Transparent), base, r * 1.3f)
                val hair = Stroke(.9.dp.toPx())
                val wire = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
                val diameter = Size(2 * r, 2 * r)
                onDrawBehind {
                    val time = frame.longValue
                    val angle = (time % 24000L) * .015f
                    val wave = (time % 3000L) / 3000f
                    drawRect(halo)
                    drawPath(plane, floor, style = hair)
                    scale(1f, .12f, base) { drawCircle(pool, r * 1.3f, base) }
                    for (i in 1..3) {
                        val v = Offset(r * (.27f + i * .16f), r * (.03f + i * .024f))
                        drawOval(
                            tint.copy(.35f / i),
                            base - v,
                            Size(v.x * 2, v.y * 2),
                            style = hair,
                        )
                    }
                    channels.forEachIndexed { i, ch ->
                        val color = if (ch.direction < 0) accent else Violet
                        val live = if (ch.direction < 0) inbound else outbound
                        drawPath(ch.path, color.copy(if (live) .28f else .12f), style = hair)
                        if (live) drawPath(ch.path, color.copy(.07f), style = Stroke(4.dp.toPx()))
                        if (live && i % 2 == 0) {
                            val f = (wave + i * .21f) % 1f
                            val p =
                                ch.measure.getPosition(
                                    ch.measure.length * if (ch.direction < 0) f else 1 - f
                                )
                            drawCircle(color.copy(.2f), 5.dp.toPx(), p)
                            drawCircle(color, 1.8.dp.toPx(), p)
                        }
                    }
                    if (notice && motion)
                        drawCircle(
                            tint.copy((1 - wave) * .65f),
                            r * (1.08f + wave * .54f),
                            c,
                            style = wire,
                        )
                    // Split the inclined ellipses around the opaque lens to give the orbits depth.
                    fun orbit(front: Boolean) {
                        for (i in 0..1) rotate(if (i == 0) -19f else 23f, c) {
                            val v = Offset(r * (1.45f - i * .12f), r * (.34f + i * .15f))
                            val color = if (i == 0) tint else Violet
                            drawArc(
                                color.copy(if (front) .48f else .25f),
                                if (front) 0f else 180f,
                                180f,
                                false,
                                c - v,
                                Size(v.x * 2, v.y * 2),
                                style = hair,
                            )
                            val a = ((angle + i * 158) % 360) * PI / 180
                            if ((sin(a) > 0) == front) {
                                val p = c + Offset(v.x * cos(a).toFloat(), v.y * sin(a).toFloat())
                                drawCircle(color.copy(.14f), 6.dp.toPx(), p)
                                drawCircle(color, 2.dp.toPx(), p)
                            }
                        }
                    }
                    orbit(false)
                    drawCircle(lens, r * .96f, c)
                    drawCircle(corona, r * 1.08f, c)
                    drawCircle(stroke, r * .975f, c, style = hair)
                    drawCircle(tint.copy(.38f), r * .85f, c, style = hair)
                    drawPath(etching, tint.copy(.35f), style = hair)
                    drawPath(dial, tint.copy(.6f), style = hair)
                    drawCircle(tint.copy(.15f), r * .92f, c, style = Stroke(r * .085f))
                    if (device.battery in 0..100) {
                        drawArc(
                            tint.copy(.15f),
                            -90f,
                            device.battery * 3.6f,
                            false,
                            c - Offset(r * .92f, r * .92f),
                            diameter * .92f,
                            style = Stroke(r * .105f),
                        )
                        drawArc(
                            stroke,
                            -90f,
                            device.battery * 3.6f,
                            false,
                            c - Offset(r * .92f, r * .92f),
                            diameter * .92f,
                            style = Stroke(r * .036f, cap = StrokeCap.Round),
                        )
                    }
                    for (i in 0..3) drawArc(
                        tint.copy(.5f),
                        angle * .5f + i * 90,
                        54f,
                        false,
                        c - Offset(r * .81f, r * .81f),
                        diameter * .81f,
                        style = wire,
                    )
                    if (device.charging)
                        drawArc(
                            Mint,
                            angle * 4,
                            78f,
                            false,
                            c - Offset(r * .74f, r * .74f),
                            diameter * .74f,
                            style = wire,
                        )
                    orbit(true)
                    drawCircle(glass, r * .63f, c)
                    drawArc(
                        stroke,
                        207f,
                        124f,
                        false,
                        c - Offset(r * .63f, r * .63f),
                        diameter * .63f,
                        style = hair,
                    )
                    drawArc(
                        tint.copy(.53f),
                        56f,
                        68f,
                        false,
                        c - Offset(r * .59f, r * .59f),
                        diameter * .59f,
                        style = hair,
                    )
                    drawCircle(tint.copy(.28f), r * .64f, c, style = hair)
                    val progress = (time - touched) / 900f
                    if (motion && progress in 0f..1f)
                        drawCircle(
                            tint.copy((1 - progress) * .7f),
                            progress * r * 1.8f,
                            contact,
                            style = wire,
                        )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = (-10).dp),
        ) {
            Caption(if (notice) "PULSE" else "Device Core", tint)
            Text(
                if (notice) "Open" else if (device.battery < 0) "—" else "${device.battery}%",
                fontFamily = Display,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 39.sp,
            )
            Caption(
                when {
                    notice && priority -> "Priority"
                    notice -> "Notification"
                    device.charging -> "Charging"
                    else -> "Battery"
                },
                if (device.charging) Mint else Mist,
            )
        }
    }
}
