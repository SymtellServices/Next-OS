package com.symtell.nex

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

internal data class Sample(
    val time: Long,
    val battery: Int,
    val memory: Int,
    val rx: Float,
    val tx: Float,
    val temp: Float,
)

internal class SynapseState(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("synapse", 0)
    var manual by mutableStateOf(prefs.getString("profile", "Auto") ?: "Auto")
        private set

    var chargeRule by mutableStateOf(prefs.getBoolean("charge", true))
        private set

    var nightRule by mutableStateOf(prefs.getBoolean("night", true))
        private set

    var lowRule by mutableStateOf(prefs.getBoolean("low", true))
        private set

    var profile by mutableStateOf("Standard")
        private set

    val history = mutableStateListOf<Sample>()
    val events = mutableStateListOf<String>()
    private var previous = ""
    private var lastSample = 0L

    init {
        runCatching {
            val a = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until a.length()) {
                val s = a.getJSONObject(i)
                history.add(
                    Sample(
                        s.getLong("t"),
                        s.getInt("b"),
                        s.getInt("m"),
                        s.getDouble("r").toFloat(),
                        s.getDouble("x").toFloat(),
                        s.getDouble("c").toFloat(),
                    )
                )
            }
            val e = JSONArray(prefs.getString("events", "[]"))
            for (i in 0 until e.length()) events.add(e.getString(i))
        }
    }

    fun select(p: String) {
        manual = p
        prefs.edit().putString("profile", p).apply()
    }

    fun rule(key: String, value: Boolean) {
        when (key) {
            "charge" -> chargeRule = value
            "night" -> nightRule = value
            "low" -> lowRule = value
        }
        prefs.edit().putBoolean(key, value).apply()
    }

    fun log(message: String) {
        events.add(
            0,
            java.text.DateFormat.getDateTimeInstance().format(java.util.Date()) + " / " + message,
        )
        while (events.size > 100) events.removeAt(events.lastIndex)
        prefs.edit().putString("events", JSONArray(events.toList()).toString()).apply()
    }

    fun tick(
        b: Int,
        m: Int,
        rx: Float,
        tx: Float,
        temp: Float,
        charging: Boolean,
        network: String,
    ) {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        profile =
            if (manual != "Auto") manual
            else
                when {
                    lowRule && b in 0..20 -> "Low power"
                    chargeRule && charging -> "Charging"
                    nightRule && (hour >= 22 || hour < 6) -> "Night"
                    else -> "Standard"
                }
        val state = "$profile / ${if(charging) "Charging" else "Battery"} / $network"
        if (state != previous) {
            log(state)
            previous = state
        }
        val now = System.currentTimeMillis()
        if (b in 0..100 && now - lastSample >= 60000) {
            lastSample = now
            history.add(Sample(now, b, m, rx, tx, temp))
            while (history.size > 240) history.removeAt(0)
            val a = JSONArray()
            history.forEach {
                a.put(
                    JSONObject()
                        .put("t", it.time)
                        .put("b", it.battery)
                        .put("m", it.memory)
                        .put("r", it.rx.toDouble())
                        .put("x", it.tx.toDouble())
                        .put("c", it.temp.toDouble())
                )
            }
            prefs.edit().putString("history", a.toString()).apply()
        }
    }

    fun clear() {
        history.clear()
        events.clear()
        prefs.edit().remove("history").remove("events").apply()
    }
}

internal fun profileColor(p: String) =
    when (p) {
        "Work" -> Color(0xFFFFBD52)
        "Night" -> Color(0xFFFF4569)
        "Travel" -> Color(0xFFB48AFF)
        "Charging" -> Color(0xFFA9FF62)
        "Privacy" -> Color(0xFF8FA9B9)
        "Low power" -> Color(0xFFFFBD52)
        else -> Color(0xFF42F5E6)
    }

@Composable
internal fun SynapsePanel(
    s: SynapseState,
    ctx: Context,
    open: (String) -> Unit,
    search: (String) -> Unit,
    summary: String,
) {
    var command by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("CONTEXT / ${s.profile.uppercase()}", color = profileColor(s.profile))
        listOf("Auto", "Standard", "Work", "Night", "Travel", "Charging", "Privacy", "Low power")
            .chunked(3)
            .forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    group.forEach { p ->
                        OutlinedButton(onClick = { s.select(p) }, modifier = Modifier.weight(1f)) {
                            Text(if (s.manual == p) "• $p" else p, fontSize = 10.sp)
                        }
                    }
                }
            }
        Text("AUTOMATION / automatic profile rules")
        listOf(
                Triple("charge", "Charger → Charging", s.chargeRule),
                Triple("night", "22:00–06:00 → Night", s.nightRule),
                Triple("low", "Battery ≤20% → Low power", s.lowRule),
            )
            .forEach { (k, l, v) ->
                Row {
                    Text(l, Modifier.weight(1f))
                    Switch(v, { s.rule(k, it) })
                }
            }
    }
}

@Composable
internal fun Graph(label: String, values: List<Float>, max: Float = 0f) {
    Text(
        "$label / ${values.lastOrNull()?.let{String.format(java.util.Locale.US,"%.1f",it)}?:"—"}",
        fontSize = 11.sp,
    )
    Canvas(Modifier.fillMaxWidth().height(52.dp)) {
        val top = if (max > 0) max else (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        if (values.size == 1)
            drawCircle(
                Color(0xFF42F5E6),
                3.dp.toPx(),
                Offset(size.width / 2, size.height * (1 - values[0].coerceIn(0f, top) / top)),
            )
        for (i in 1 until values.size) {
            fun point(j: Int) =
                Offset(
                    size.width * j / (values.size - 1),
                    size.height * (1 - values[j].coerceIn(0f, top) / top),
                )
            drawLine(Color(0xFF42F5E6), point(i - 1), point(i), 2.dp.toPx())
        }
    }
}
