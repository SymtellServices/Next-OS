package com.symtell.nex

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.abs

internal data class Reading(val time: Long, val value: Float)

internal fun number(value: Float) =
    if (value == value.toInt().toFloat()) value.toInt().toString() else "%.1f".format(value)

// Both dashboards plot elapsed time, never the index within a sparse series.
@Composable
internal fun Trace(
    title: String,
    unit: String,
    data: List<Reading>,
    maxGap: Long,
    tint: Color = Cyan,
    zone: ZoneId = ZoneId.systemDefault(),
    percent: Boolean = false,
) {
    Section(title, tint)
    if (data.isEmpty()) {
        Caption("No readings in this range")
        return
    }
    val first = data.first().time
    val last = data.last().time
    val span = (last - first).coerceAtLeast(1)
    val low = data.minOf { it.value }
    val high = data.maxOf { it.value }
    val base = if (percent) 0f else if (low == high) low - 1 else low
    val top = if (percent) 100f else if (low == high) high + 1 else high
    val fmt = remember(zone) { DateTimeFormatter.ofPattern("MMM d · HH:mm").withZone(zone) }
    fun stamp(t: Long) = fmt.format(Instant.ofEpochMilli(t))
    var pinned by remember(title, unit) { mutableStateOf<Long?>(null) }
    val index = data.indexOfFirst { it.time == pinned }.takeIf { it >= 0 } ?: data.lastIndex
    val selected = data[index]
    Caption("${data.size} readings  ·  Min ${number(low)}  /  Max ${number(high)} $unit")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.height(148.dp).padding(end = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Caption(number(top))
            Caption(number((base + top) * .5f))
            Caption(number(base))
        }
        Canvas(
            Modifier.weight(1f).height(132.dp).padding(horizontal = 5.dp).pointerInput(data) {
                detectTapGestures { pos ->
                    val time = first + (span.toDouble() * pos.x / size.width).toLong()
                    pinned = data.minBy { abs(it.time - time) }.time
                }
            }
        ) {
            for (i in 0..4) {
                val y = size.height * i / 4
                drawLine(Line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            fun point(r: Reading) =
                Offset(
                    if (data.size == 1) center.x
                    else (r.time - first).toFloat() / span * size.width,
                    (1 - (r.value - base) / (top - base)) * size.height,
                )
            val fill = Brush.verticalGradient(listOf(tint.copy(.2f), Color.Transparent))
            val area = Path()
            data.forEachIndexed { i, r ->
                val b = point(r)
                if (i > 0 && r.time - data[i - 1].time <= maxGap) {
                    val a = point(data[i - 1])
                    area.reset()
                    area.moveTo(a.x, size.height)
                    area.lineTo(a.x, a.y)
                    area.lineTo(b.x, b.y)
                    area.lineTo(b.x, size.height)
                    area.close()
                    drawPath(area, fill)
                    drawLine(tint, a, b, 2.dp.toPx(), StrokeCap.Round)
                }
                drawCircle(tint, 1.7.dp.toPx(), b)
            }
            for (i in 1..3) {
                val x = size.width * i / 4
                drawLine(Line.copy(.6f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            val p = point(selected)
            drawLine(Ice.copy(.7f), Offset(p.x, 0f), Offset(p.x, size.height), 1.dp.toPx())
            drawCircle(tint.copy(.28f), 9.dp.toPx(), p)
            drawCircle(Ice, 4.dp.toPx(), p)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Caption(stamp(first), modifier = Modifier.weight(1f))
        if (last != first) Caption(stamp(last))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = index > 0, onClick = { pinned = data[index - 1].time }) {
            Text("Prev")
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${number(selected.value)} $unit",
                fontFamily = Display,
                fontSize = 20.sp,
                color = tint,
            )
            Caption(stamp(selected.time))
        }
        TextButton(enabled = index < data.lastIndex, onClick = { pinned = data[index + 1].time }) {
            Text("Next")
        }
    }
}
