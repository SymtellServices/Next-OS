package com.symtell.nex

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private fun stamp(time: Long) =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun WeatherDashboard(state: PulseState, now: Long, eco: String, settings: () -> Unit) {
    val data = state.forecast
    val age = now - state.lastSuccess
    val stale = age > (refreshMinutes(eco, state.intervalMinutes) ?: 60) * 60000L
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        item {
            Column(
                Modifier.fillMaxWidth()
                    .nexFrame()
                    .drawWithCache {
                        val sun = Offset(size.width * .86f, size.height * .26f)
                        val hue =
                            if (data?.daylight == false) Violet
                            else
                                when (data?.condition) {
                                    0,
                                    1 -> Amber
                                    in 51..99 -> Violet
                                    else -> Cyan
                                }
                        val sky =
                            Brush.radialGradient(
                                listOf(hue.copy(.22f), Color.Transparent),
                                sun,
                                size.width * .6f,
                            )
                        val paths =
                            List(7) { i ->
                                Path().apply {
                                    moveTo(0f, size.height * (.55f + i * .05f))
                                    cubicTo(
                                        size.width * .3f,
                                        size.height * .9f,
                                        size.width * .65f,
                                        size.height * (.24f + i * .05f),
                                        size.width,
                                        size.height * (.28f + i * .065f),
                                    )
                                }
                            }
                        onDrawBehind {
                            drawRect(sky)
                            if (data?.daylight == false) {
                                for (i in 0..32) {
                                    val p =
                                        Offset(
                                            size.width * ((17 * i) % 41) / 41f,
                                            size.height * ((31 * i) % 37) / 96f,
                                        )
                                    drawCircle(Ice.copy(.2f + (i % 3) * .1f), .9.dp.toPx(), p)
                                }
                            }
                            if (data?.condition in 51..99) {
                                for (i in 0..30) {
                                    val p =
                                        Offset(
                                            size.width * (.48f + ((17 * i) % 41) / 82f),
                                            size.height * ((31 * i) % 37) / 100f,
                                        )
                                    if (data?.condition in 71..77 || data?.condition in 85..86)
                                        drawCircle(Ice.copy(.32f), 1.5.dp.toPx(), p)
                                    else
                                        drawLine(
                                            Cyan.copy(.2f),
                                            p,
                                            p + Offset(-4.dp.toPx(), 11.dp.toPx()),
                                            1.dp.toPx(),
                                        )
                                }
                            }

                            paths.forEach {
                                drawPath(
                                    it,
                                    hue.copy(.10f),
                                    style =
                                        androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                                )
                            }
                        }
                    }
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    state.placeName.ifBlank { "Weather" },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (data != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${data.degrees.roundToInt()}${data.unit}",
                            Modifier.weight(1f),
                            fontFamily = Display,
                            fontSize = 48.sp,
                            lineHeight = 54.sp,
                        )
                        data.condition?.let { WeatherMark(it, data.daylight) }
                    }
                    Text(condition(data.condition), style = MaterialTheme.typography.titleLarge)
                    data.observed?.let {
                        val local = java.time.Instant.ofEpochMilli(it).atZone(data.zone)
                        Caption(
                            "Conditions · " +
                                local.format(
                                    java.time.format.DateTimeFormatter.ofPattern("MMM d · HH:mm z")
                                )
                        )
                    }
                    Caption(state.weather.substringAfter(" / ", "Daily range unavailable"), Cyan)
                    HorizontalDivider()
                    listOf(
                            "Feels like" to data.feels?.let { "${number(it)}${data.unit}" },
                            "Humidity" to data.humidity?.let { "${number(it)}%" },
                            "Wind" to data.wind?.let { "${number(it)} km/h" },
                            "Precipitation" to data.precipitation?.let { "${number(it)} mm" },
                        )
                        .chunked(2)
                        .forEach { pair ->
                            Row {
                                pair.forEach { (name, value) ->
                                    Column(Modifier.weight(1f)) {
                                        Caption(name)
                                        Text(
                                            value ?: "Unavailable",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                    }
                                }
                            }
                        }
                } else Text(state.weather, style = MaterialTheme.typography.titleLarge)
                if (state.lastSuccess > 0)
                    Caption(
                        (if (stale) "Stale · " else "") + "Updated " + stamp(state.lastSuccess),
                        if (stale) Amber else Mist,
                    )
                Caption(state.status)
                state.errors.forEach { Caption(it, Amber) }
                FlowRow(Modifier.fillMaxWidth()) {
                    if (state.latitude.isNotBlank())
                        NexMenuAction(
                            "Refresh",
                            Glyph.Refresh,
                            enabled = !state.busy,
                            compact = true,
                        ) {
                            state.request()
                        }
                    NexMenuAction(
                        if (state.latitude.isBlank()) "Set location" else "Weather settings",
                        Glyph.Settings,
                        compact = true,
                        action = settings,
                    )
                }
            }
        }
        if (data != null) {
            item {
                NexCard {
                    var rain by remember { mutableStateOf(false) }
                    val hours = data.hours.filter { it.time + 3600000L > now }.take(24)
                    Caption("Hourly outlook · ${data.zone.id}")
                    NexTabs(listOf("Temperature", "Precipitation"), if (rain) 1 else 0) {
                        rain = it == 1
                    }
                    Trace(
                        if (rain) "Precipitation chance" else "Temperature",
                        if (rain) "%" else data.unit,
                        hours.mapNotNull { h ->
                            (if (rain) h.rain else h.degrees)?.let { Reading(h.time, it) }
                        },
                        3600000L,
                        if (rain) Violet else Cyan,
                        data.zone,
                        rain,
                    )
                }
            }
            item {
                NexCard(tint = Violet) {
                    Section("Daily outlook · ${data.unit}", Violet)
                    val min = data.days.mapNotNull { it.low }.minOrNull()
                    val max = data.days.mapNotNull { it.high }.maxOrNull()
                    if (data.days.isEmpty()) Caption("Daily forecast unavailable")
                    data.days.forEach { day ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(day.date, Modifier.weight(1f), fontFamily = Display)
                            Caption(condition(day.code), modifier = Modifier.weight(1.5f))
                            day.rain?.let {
                                Caption("${number(it)}% precip.", Cyan, Modifier.weight(1f))
                            }
                        }
                        val l = day.low
                        val h = day.high
                        if (l != null && h != null && min != null && max != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${l.roundToInt()}${data.unit}", color = Cyan)
                                Canvas(
                                    Modifier.weight(1f).padding(horizontal = 16.dp).height(22.dp)
                                ) {
                                    fun x(v: Float) =
                                        if (max == min) center.x
                                        else size.width * (v - min) / (max - min)
                                    drawLine(
                                        Line,
                                        Offset(0f, center.y),
                                        Offset(size.width, center.y),
                                        2.dp.toPx(),
                                    )
                                    drawLine(
                                        Brush.horizontalGradient(
                                            listOf(Cyan, Violet),
                                            x(l),
                                            x(h) + 1f,
                                        ),
                                        Offset(x(l), center.y),
                                        Offset(x(h), center.y),
                                        6.dp.toPx(),
                                        StrokeCap.Round,
                                    )
                                }
                                Text("${h.roundToInt()}${data.unit}", color = Violet)
                            }
                        } else Caption("Range unavailable")
                    }
                }
            }
        }
        item {
            Section("Weather alerts", Amber)
            Caption(state.alertStatus)
            if (state.alertTime > 0) Caption("Checked " + stamp(state.alertTime))
        }
        items(state.entries.filter { it.category == "Weather alert" }) { item ->
            var expanded by remember(item) { mutableStateOf(false) }
            NexCard(Modifier.clickable { expanded = !expanded }, Amber) {
                Text(item.title, color = Amber)
                if (expanded) Text(item.detail.ifBlank { "No details provided" })
                Caption(if (expanded) "Collapse" else "Read advisory")
            }
        }
        item { Caption("Weather data by Open-Meteo · US alerts by NWS") }
    }
}

// Outline pictograms reflect WMO conditions. Unknown codes use the text fallback only.
@Composable
private fun WeatherMark(code: Int, daylight: Boolean?) {
    if (condition(code) == "Conditions unavailable") return
    Spacer(
        Modifier.size(66.dp).drawWithCache {
            val cloud =
                Path().apply {
                    moveTo(13f, 46f)
                    cubicTo(-1f, 44f, 1f, 26f, 14f, 26f)
                    cubicTo(17f, 6f, 46f, 6f, 48f, 26f)
                    cubicTo(65f, 24f, 69f, 45f, 52f, 46f)
                    close()
                }
            val edge = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val sun = if (code == 0) Offset(33f, 33f) else Offset(46f, 21f)
            onDrawBehind {
                withTransform({ scale(size.width / 66f, size.height / 66f, Offset.Zero) }) {
                    if (code <= 2) {
                        if (daylight == false) {
                            drawCircle(Violet, 15f, sun)
                            drawCircle(Color(0xFF162941), 14f, sun + Offset(6f, -5f))
                        } else {
                            drawCircle(Amber, 12f, sun, style = edge)
                            for (i in 0..11) rotate(i * 30f, sun) {
                                drawLine(
                                    Amber,
                                    sun - Offset(0f, 16f),
                                    sun - Offset(0f, 20f),
                                    2f,
                                    StrokeCap.Round,
                                )
                            }
                        }
                    }
                    if (code > 0) {
                        drawPath(cloud, Color(0xFF122741))
                        drawPath(cloud, Cyan, style = edge)
                    }
                    when (code) {
                        45,
                        48 ->
                            for (i in 0..1) drawLine(
                                Mist,
                                Offset(12f, 52f + 6 * i),
                                Offset(54f, 52f + 6 * i),
                                2f,
                            )
                        95,
                        96,
                        99 -> {
                            drawLine(Amber, Offset(36f, 35f), Offset(28f, 51f), 3f)
                            drawLine(Amber, Offset(28f, 51f), Offset(38f, 51f), 3f)
                            drawLine(Amber, Offset(38f, 51f), Offset(31f, 64f), 3f)
                        }
                        71,
                        73,
                        75,
                        77,
                        85,
                        86 -> for (i in 0..2) drawCircle(Ice, 2.5f, Offset(17f + 16 * i, 55f))
                        in 51..67,
                        in 80..82 ->
                            for (i in 0..2) drawLine(
                                Cyan,
                                Offset(22f + 14 * i, 52f),
                                Offset(18f + 14 * i, 60f),
                                2f,
                                StrokeCap.Round,
                            )
                    }
                }
            }
        }
    )
}
