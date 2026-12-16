package com.symtell.nex

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

internal fun environmentFps(allowed: Boolean, eco: String, active: Boolean) =
    when {
        !allowed || eco == "Ultra Saver" -> 0
        active -> if (eco == "Efficiency") 30 else 60
        eco == "Performance" -> 30
        eco == "Adaptive" -> 15
        else -> 0
    }

internal fun motionAllowed(
    visible: Boolean,
    home: Boolean,
    motion: Boolean,
    animations: Boolean,
    constrained: Boolean,
    battery: Int,
    profile: String,
    eco: String,
) =
    visible &&
        home &&
        motion &&
        animations &&
        !constrained &&
        battery > 20 &&
        eco != "Ultra Saver" &&
        profile !in listOf("Night", "Privacy", "Low power")

internal class HomeField {
    val frame = mutableLongStateOf(0L)
    var contact by mutableStateOf(Offset.Zero)
    var touched by mutableLongStateOf(-10000L)
    var coreVisible by mutableStateOf(false)

    fun touch(position: Offset, width: Int, height: Int, now: Long) {
        if (position.x in 0f..width.toFloat() && position.y in 0f..height.toFloat()) {
            contact = position
            touched = now
        }
    }
}

@Composable
internal fun rememberHomeField(
    allowed: Boolean,
    eco: String,
    device: Device,
    notice: Boolean,
): HomeField {
    val field = remember { HomeField() }
    val active =
        field.coreVisible &&
            (notice || device.charging || (device.rx ?: 0f) > .1f || (device.tx ?: 0f) > .1f)
    LaunchedEffect(allowed, eco, active, field.touched, field.coreVisible) {
        if (!allowed) {
            field.frame.longValue = 0
            field.touched = -10000L
            return@LaunchedEffect
        }
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val touch = now - field.touched < 1100L
            val fps = environmentFps(field.coreVisible || touch, eco, active || touch)
            // One final draw clears the fading front even in static Efficiency mode.
            field.frame.longValue = now
            if (fps == 0) break
            delay((1000L + fps - 1) / fps)
        }
    }
    return field
}

// Pointer and light field share viewport pixels. The scrollable content and the core
// move independently. Never consume a child's click, long press or scroll gesture.
internal fun Modifier.homeField(field: HomeField, allowed: Boolean, accent: Color) =
    clipToBounds()
        .pointerInput(allowed, field) {
            if (allowed)
                awaitPointerEventScope {
                    while (true) {
                        val down =
                            awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {
                                it.changedToDownIgnoreConsumed()
                            }
                        if (down != null)
                            field.touch(
                                down.position,
                                size.width,
                                size.height,
                                SystemClock.elapsedRealtime(),
                            )
                    }
                }
        }
        .drawWithCache {
            val w = size.width
            val h = size.height
            val focus = Offset(w * .5f, h * .46f)
            val wash =
                Brush.radialGradient(listOf(accent.copy(.14f), Color.Transparent), focus, w * .76f)
            val horizon = Offset(w * .5f, h * .415f)
            val aurora =
                Brush.radialGradient(
                    listOf(Violet.copy(.13f), Color.Transparent),
                    Offset(w * .96f, h * .30f),
                    w * .65f,
                )
            val vault =
                List(8) { i ->
                    val z = (i + 2) / 10f
                    val reach = w * (.41f + z * z * .5f)
                    val height = h * (.15f + .22f * z * z)
                    Path().apply {
                        moveTo(horizon.x - reach, horizon.y)
                        cubicTo(
                            horizon.x - reach * .84f,
                            horizon.y - height,
                            horizon.x + reach * .84f,
                            horizon.y - height,
                            horizon.x + reach,
                            horizon.y,
                        )
                    }
                }
            val streams = buildList {
                for (side in listOf(-1, 1)) for (i in 0..10) {
                    val start =
                        Offset(
                            w * (.5f + side * (.55f - i * .039f)),
                            if (i % 2 == 0) -h * .12f else h * 1.08f,
                        )
                    add(
                        channel(
                            start,
                            focus + Offset(w * side * .08f, h * (i - 5) * .017f),
                            h * (if (i % 2 == 0) .48f else -.4f),
                            side,
                        )
                    )
                }
            }
            val hair = Stroke(.7.dp.toPx())
            val range = min(w, h) * .78f
            val positions =
                streams.map { ch ->
                    List(24) { ch.measure.getPosition(ch.measure.length * it / 24f) }
                }
            val gleam = Path()
            onDrawBehind {
                drawRect(wash)
                drawRect(aurora)
                val time = field.frame.longValue
                val drift = if (allowed) sin((time % 18000L) * 2.0 * PI / 18000L).toFloat() else 0f
                vault.forEachIndexed { i, path ->
                    translate(0f, drift * i * .85.dp.toPx()) {
                        drawPath(path, accent.copy(.018f + .009f * (7 - i)), style = hair)
                    }
                }
                val age = (field.frame.longValue - field.touched) / 1100f
                val reactive = allowed && age in 0f..1f
                val fade = (1f - age).coerceIn(0f, 1f)
                val center = field.contact
                val front = age * range
                streams.forEachIndexed { i, ch ->
                    val tint = if (ch.direction < 0) accent else Violet
                    drawPath(ch.path, tint.copy(.045f + .016f * (i % 4)), style = hair)
                    drawCircle(tint.copy(.28f), 1.4.dp.toPx(), positions[i][(i * 7) % 22])
                    if (reactive) {
                        // Wave hits each path at a different distance from the original contact.
                        positions[i].forEachIndexed { j, p ->
                            val delta = abs((p - center).getDistance() - front)
                            val light = fade * (1f - delta / (range * .18f)).coerceIn(0f, 1f)
                            if (light > 0f) {
                                gleam.reset()
                                ch.measure.getSegment(
                                    ch.measure.length * j / 24f,
                                    ch.measure.length * (j + 1) / 24f,
                                    gleam,
                                    true,
                                )
                                drawPath(
                                    gleam,
                                    tint.copy(light * .22f),
                                    style = Stroke(5.dp.toPx()),
                                )
                                drawPath(
                                    gleam,
                                    tint.copy(light * .9f),
                                    style = Stroke(1.4.dp.toPx()),
                                )
                            }
                        }
                    }
                }
                if (reactive) {
                    drawRect(
                        Brush.radialGradient(
                            listOf(
                                Ice.copy(.35f * fade),
                                accent.copy(.25f * fade),
                                Color.Transparent,
                            ),
                            center,
                            range * (.22f + age * .65f),
                        )
                    )
                    drawCircle(accent.copy(fade * .65f), front, center, style = hair)
                    drawCircle(
                        accent.copy(fade * .14f),
                        front * .95f,
                        center,
                        style = Stroke(8.dp.toPx()),
                    )
                }
            }
        }

@Composable
internal fun Immersion(
    device: Device,
    field: HomeField,
    accent: Color,
    allowed: Boolean,
    notice: Boolean,
    priority: Boolean,
    modifier: Modifier,
    open: () -> Unit,
) {
    val inbound = (device.rx ?: 0f) > .1f
    val outbound = (device.tx ?: 0f) > .1f
    val tint = if (notice && priority) Amber else accent
    BoxWithConstraints(
        modifier
            .clipToBounds()
            .onGloballyPositioned { field.coreVisible = !it.boundsInWindow().isEmpty }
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
                // Receding translucent contour bands under the suspended lens.
                val floorColor = if (device.charging) Mint else tint
                val floor =
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        .25f to floorColor,
                        .73f to floorColor,
                        1f to Color.Transparent,
                    )
                val planes =
                    List(12) { i ->
                        val depth = i * i / 121f
                        val y = c.y + r * (.46f + depth * .92f)
                        Path().apply {
                            moveTo(0f, y - r * .38f)
                            cubicTo(w * .24f, y + r * .21f, w * .68f, y - r * .23f, w, y - r * .55f)
                        }
                    }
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
                val streamColors =
                    listOf(accent, Violet).map { color ->
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            .14f to color,
                            .86f to color,
                            1f to Color.Transparent,
                        )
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
                    val time = field.frame.longValue
                    val angle = (time % 24000L) * .015f
                    val wave = (time % 3000L) / 3000f
                    drawRect(halo)
                    planes.forEachIndexed { i, path ->
                        val shimmer =
                            if (allowed && device.charging)
                                (1f - abs(i / 11f - (1 - wave)) * 4f).coerceAtLeast(0f)
                            else 0f
                        drawPath(
                            path,
                            floor,
                            alpha = .055f + i * .009f + shimmer * .25f,
                            style = hair,
                        )
                    }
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
                        drawPath(
                            ch.path,
                            streamColors[if (ch.direction < 0) 0 else 1],
                            alpha = if (live) .35f else .18f,
                            style = hair,
                        )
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
                    if (notice && allowed)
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
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val radius = minOf(maxWidth * .31f, maxHeight * .355f, 210.dp)
        Box(
            Modifier.offset(y = (-10).dp)
                .size(radius * 1.98f)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (notice) "Open notifications" else "Open Device Core",
                    onClick = open,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
}
