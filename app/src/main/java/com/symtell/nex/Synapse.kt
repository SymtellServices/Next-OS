package com.symtell.nex

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.reading(key: String) = (opt(key) as? Number)?.toFloat()

internal data class Sample(
    val time: Long,
    val battery: Int,
    val memory: Int,
    val rx: Float?,
    val tx: Float?,
    val temp: Float?,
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

    var profile by mutableStateOf(if (manual == "Auto") "Standard" else manual)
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
                        s.reading("r"),
                        s.reading("x"),
                        s.reading("c"),
                    )
                )
            }
            lastSample = history.lastOrNull()?.time ?: 0L
            val e = JSONArray(prefs.getString("events", "[]"))
            for (i in 0 until e.length()) events.add(e.getString(i))
        }
    }

    fun select(p: String) {
        manual = p
        if (p != "Auto") profile = p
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

    fun resolve(b: Int, charging: Boolean, network: String) {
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
    }

    fun sample(d: Device) {
        val now = System.currentTimeMillis()
        if (d.battery !in 0..100 || d.memory !in 0..100 || now - lastSample in 0L until 60000L)
            return
        lastSample = now
        history.add(Sample(now, d.battery, d.memory, d.rx, d.tx, d.temp))
        while (history.size > 240) history.removeAt(0)
        val a = JSONArray()
        history.forEach {
            a.put(
                JSONObject()
                    .put("t", it.time)
                    .put("b", it.battery)
                    .put("m", it.memory)
                    .put("r", it.rx?.toDouble() ?: JSONObject.NULL)
                    .put("x", it.tx?.toDouble() ?: JSONObject.NULL)
                    .put("c", it.temp?.toDouble() ?: JSONObject.NULL)
            )
        }
        prefs.edit().putString("history", a.toString()).apply()
    }

    fun clear() {
        lastSample = 0L
        history.clear()
        events.clear()
        prefs.edit().remove("history").remove("events").apply()
    }
}

internal fun profileColor(p: String) =
    when (p) {
        "Work" -> Color(0xFFFFBD52)
        "Night" -> Violet
        "Travel" -> Color(0xFFB48AFF)
        "Charging" -> Mint
        "Privacy" -> Mist
        "Low power" -> Color(0xFFFFBD52)
        else -> Cyan
    }

internal val profiles =
    listOf("Auto", "Standard", "Work", "Night", "Travel", "Charging", "Privacy", "Low power")

@Composable
internal fun SynapsePanel(s: SynapseState) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexCard(tint = profileColor(s.profile)) {
            Caption("Active profile")
            Text(
                s.profile,
                color = profileColor(s.profile),
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                when (s.profile) {
                    "Privacy" -> "Agenda and notification content hidden. Motion paused."
                    "Low power",
                    "Night" -> "Home motion paused."
                    else -> "Home illumination follows the active profile."
                }
            )
        }
        Section("Profile")
        profiles.chunked(2).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { p ->
                    NexSelectionMenu(
                        p,
                        s.manual == p,
                        Modifier.weight(1f),
                        tint = profileColor(p),
                    ) {
                        s.select(p)
                    }
                }
            }
        }
        NexCard {
            Section("Automatic rules")
            Caption(
                "When Auto is selected, the first matching rule wins. Otherwise Standard applies."
            )
            NexSwitch("Battery ≤20% → Low power", s.lowRule) { s.rule("low", it) }
            NexSwitch("Charger → Charging", s.chargeRule) { s.rule("charge", it) }
            NexSwitch("22:00–06:00 → Night", s.nightRule) { s.rule("night", it) }
        }
    }
}

private data class Metric(val name: String, val unit: String, val read: (Sample) -> Float?)

private val metrics =
    listOf(
        Metric("Battery", "%") { it.battery.toFloat() },
        Metric("Memory", "%") { it.memory.toFloat() },
        Metric("Download", "KiB/s") { it.rx },
        Metric("Upload", "KiB/s") { it.tx },
        Metric("Temperature", "°C") { it.temp },
    )

@Composable
internal fun HistoryPanel(s: SynapseState, now: Long, initial: Int) {
    var confirm by remember { mutableStateOf(false) }
    var range by remember { mutableIntStateOf(2) }
    val pager =
        androidx.compose.foundation.pager.rememberPagerState(initialPage = initial) { metrics.size }
    val scope = rememberCoroutineScope()
    val history =
        s.history
            .toList()
            .filter { range == 2 || it.time >= now - (if (range == 0) 15 else 60) * 60000L }
            .sortedBy { it.time }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Caption("${s.history.size} stored samples · collected each minute while visible")
        NexTabs(listOf("15 min", "1 hour", "All saved"), range) { range = it }
        NexTabs(metrics.map { it.name }, pager.currentPage) {
            scope.launch { pager.animateScrollToPage(it) }
        }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth(),
        ) { i ->
            val metric = metrics[i]
            NexCard(tint = if (i % 2 == 0) Cyan else Violet) {
                Trace(
                    if (i == 4) "Battery temperature" else metric.name,
                    metric.unit,
                    history.mapNotNull { r -> metric.read(r)?.let { Reading(r.time, it) } },
                    90000L,
                    if (i % 2 == 0) Cyan else Violet,
                    percent = metric.unit == "%",
                )
                Caption("Tap a point to inspect it. Breaks indicate gaps in collection.")
            }
        }
        Section("Device events")
        if (s.events.isEmpty()) Caption("No events recorded")
        s.events.forEach { Caption(it) }
        NexMenuAction("Clear history", Glyph.Trash, danger = true) { confirm = true }
    }
    if (confirm)
        NexConfirmationDialog(
            "Clear local history?",
            "All samples and device events will be removed.",
            "Clear",
            { confirm = false },
        ) {
            s.clear()
            confirm = false
        }
}
