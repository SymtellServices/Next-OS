package com.symtell.nex

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Event(
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val id: Long,
)

internal fun hasCalendar(ctx: Context) =
    ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

private suspend fun events(ctx: Context): List<Event> =
    withContext(Dispatchers.IO) {
        if (!hasCalendar(ctx)) return@withContext emptyList<Event>()
        val now = System.currentTimeMillis()
        val queryStart = now - 86400000L
        val uri =
            CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(queryStart.toString())
                .appendPath((now + 7 * 86400000L).toString())
                .build()
        runCatching {
                ctx.contentResolver
                    .query(
                        uri,
                        arrayOf("title", "begin", "end", "allDay", "event_id"),
                        null,
                        null,
                        "begin ASC",
                    )
                    ?.use { c ->
                        buildList {
                            while (c.moveToNext() && size < 100) add(
                                Event(
                                    c.getString(0) ?: "Event",
                                    c.getLong(1),
                                    c.getLong(2),
                                    c.getInt(3) != 0,
                                    c.getLong(4),
                                )
                            )
                        }
                    } ?: emptyList()
            }
            .getOrDefault(emptyList())
    }

private fun eventTime(e: Event): String =
    if (e.allDay)
        java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .format(java.util.Date(e.start)) + " · All day"
    else time(e.start)

private fun time(t: Long) =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        .format(java.util.Date(t))

@Composable
internal fun ContextStrip(
    ctx: Context,
    battery: Int,
    storage: Int,
    privacy: Boolean,
    visible: Boolean,
    open: (String) -> Unit,
) {
    if (!ctx.getSharedPreferences("nex", 0).getBoolean("context", true)) return
    val prefs = ctx.getSharedPreferences("nex", 0)
    fun enabled(key: String) = prefs.getBoolean("context_" + key, true)
    var upcoming by remember(privacy, visible) { mutableStateOf<Event?>(null) }
    var alarm by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(privacy, visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            val today = java.time.LocalDate.now()
            upcoming =
                if (privacy || !enabled("calendar")) null
                else
                    events(ctx).firstOrNull { e ->
                        if (e.allDay) {
                            val start =
                                java.time.Instant.ofEpochMilli(e.start)
                                    .atZone(java.time.ZoneOffset.UTC)
                                    .toLocalDate()
                            val end =
                                java.time.Instant.ofEpochMilli(e.end)
                                    .atZone(java.time.ZoneOffset.UTC)
                                    .toLocalDate()
                            !today.isBefore(start) && today.isBefore(end)
                        } else e.end > now && e.start <= now + 7200000L
                    }
            alarm = ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
            delay(60000)
        }
    }
    val item =
        when {
            enabled("battery") && battery in 0..20 ->
                Triple("LOW BATTERY", "$battery% remaining", "eco")
            enabled("storage") && storage >= 95 -> Triple("STORAGE", "$storage% used", "system")
            enabled("calendar") && upcoming != null && !privacy ->
                Triple(
                    if (upcoming!!.allDay) "TODAY" else "UP NEXT",
                    upcoming!!.title + " · " + eventTime(upcoming!!),
                    "agenda",
                )
            enabled("notifications") && !privacy && NoticeStream.entries.isNotEmpty() ->
                Triple(
                    "NOTIFICATIONS",
                    "${NoticeStream.entries.size} active notifications",
                    "comms",
                )
            enabled("alarm") &&
                alarm != null &&
                alarm!! in System.currentTimeMillis()..(System.currentTimeMillis() + 43200000L) ->
                Triple("NEXT ALARM", time(alarm!!), "agenda")
            else -> null
        }
    item?.let {
        NexCard(Modifier.fillMaxWidth().clickable { open(it.third) }) {
            Column {
                Text(it.first, color = Cyan, fontSize = 11.sp)
                Text(it.second, maxLines = 2)
            }
        }
    }
}

@Composable
internal fun AgendaPanel(ctx: Context, privacy: Boolean, visible: Boolean) {
    var granted by remember(visible) { mutableStateOf(hasCalendar(ctx)) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
        }
    var list by remember(visible, privacy, granted) { mutableStateOf(emptyList<Event>()) }
    var loaded by remember(visible, privacy, granted) { mutableStateOf(false) }
    LaunchedEffect(granted, privacy, visible) {
        if (granted && !privacy && visible)
            while (true) {
                granted = hasCalendar(ctx)
                if (!granted) break
                list =
                    events(ctx).filter { e ->
                        if (e.allDay)
                            java.time.Instant.ofEpochMilli(e.end)
                                .atZone(java.time.ZoneOffset.UTC)
                                .toLocalDate()
                                .isAfter(java.time.LocalDate.now())
                        else e.end > System.currentTimeMillis()
                    }
                loaded = true
                delay(60000)
            }
    }
    if (privacy) {
        NexCard { Text("Agenda hidden in Privacy profile") }
        return
    }
    var day by remember { mutableStateOf<java.time.LocalDate?>(null) }
    val today = java.time.LocalDate.now()
    val zone = java.time.ZoneId.systemDefault()
    val shown =
        list.filter { e ->
            day == null ||
                run {
                    val z = if (e.allDay) java.time.ZoneOffset.UTC else zone
                    val start = day!!.atStartOfDay(z).toInstant().toEpochMilli()
                    val end = day!!.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
                    e.start < end && e.end > start
                }
        }
    var message by remember { mutableStateOf("") }
    fun launchCalendar(intent: Intent) {
        runCatching {
                ctx.startActivity(intent)
                message = ""
            }
            .onFailure { message = "Calendar app unavailable" }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
    ) {
        item {
            if (!granted)
                NexCard {
                    Text("Calendar access is optional. Events stay on your device.")
                    Button(
                        onClick = { request.launch(android.Manifest.permission.READ_CALENDAR) }
                    ) {
                        Text("Enable calendar access")
                    }
                }
            val days = (0L..6L).map { today.plusDays(it) }
            NexTabs(
                listOf("All") +
                    days.map { it.format(java.time.format.DateTimeFormatter.ofPattern("EEE d")) },
                days.indexOf(day) + 1,
            ) {
                day = days.getOrNull(it - 1)
            }
            Section(day?.toString() ?: "Next seven days")
            ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.let {
                Caption("Next alarm · " + time(it.triggerTime))
            }
            TextButton(
                onClick = {
                    launchCalendar(
                        Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                            .putExtra(
                                CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                                (day ?: today).atStartOfDay(zone).toInstant().toEpochMilli(),
                            )
                    )
                }
            ) {
                Text("+ Create event")
            }
            if (message.isNotEmpty()) Caption(message, Amber)
        }
        items(shown) { e ->
            val tint = if (e.allDay) Violet else Cyan
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.width(26.dp).height(88.dp)) {
                    drawLine(Line, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx())
                    drawCircle(tint.copy(.25f), 10.dp.toPx())
                    drawCircle(tint, 4.dp.toPx())
                }
                NexCard(
                    Modifier.clickable(onClickLabel = "Open event") {
                        launchCalendar(
                            Intent(
                                    Intent.ACTION_VIEW,
                                    android.content.ContentUris.withAppendedId(
                                        CalendarContract.Events.CONTENT_URI,
                                        e.id,
                                    ),
                                )
                                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.start)
                                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
                        )
                    },
                    tint,
                ) {
                    Caption(
                        if (e.allDay) eventTime(e) else eventTime(e) + " – " + time(e.end),
                        tint,
                    )
                    Text(e.title, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (granted && shown.isEmpty())
            item { Caption(if (loaded) "No upcoming events available" else "Reading calendar…") }
    }
}

@Composable
private fun Gauge(
    label: String,
    value: Int,
    tint: Color,
    modifier: Modifier,
    state: SampleState,
    inspect: (() -> Unit)?,
) {
    Column(
        modifier
            .then(
                if (inspect != null)
                    Modifier.clickable(onClickLabel = "Inspect $label history", onClick = inspect)
                else Modifier
            )
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
                val diameter = size * .78f
                val start = Offset(size.width * .11f, size.height * .11f)
                val stroke = Stroke(size.width * .052f, cap = StrokeCap.Round)
                drawArc(Line, 135f, 270f, false, start, diameter, style = stroke)
                if (value in 0..100)
                    drawArc(tint, 135f, 2.7f * value, false, start, diameter, style = stroke)
                for (i in 0..30) rotate(-135f + i * 9f) {
                    drawLine(
                        if (i % 5 == 0) tint else Line,
                        Offset(center.x, 0f),
                        Offset(center.x, size.height * .055f),
                        1.dp.toPx(),
                    )
                }
            }
            Text(if (value < 0) "—" else "$value%", fontFamily = Display, fontSize = 18.sp)
        }
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge)
        if (state != SampleState.Valid) Caption(state.name, Amber)
    }
}

@Composable
internal fun CoreDashboard(
    d: Device,
    eco: String,
    open: (String) -> Unit,
    inspect: (Int) -> Unit,
    preview: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexCard {
            val power =
                when {
                    d.charging -> "Charging"
                    d.battery < 0 -> d.powerState.name
                    else -> "On battery"
                }
            Caption("Uptime ${d.uptime / 60}h ${d.uptime % 60}m  ·  $power")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Gauge(
                    "Battery",
                    d.battery,
                    if (d.battery in 0..20) Amber else Mint,
                    Modifier.weight(1f),
                    d.powerState,
                ) {
                    inspect(0)
                }
                Gauge("Memory", d.memory, Cyan, Modifier.weight(1f), d.memoryState) { inspect(1) }
                Gauge(
                    "Storage",
                    d.storage,
                    if (d.storage >= 95) Amber else Violet,
                    Modifier.weight(1f),
                    d.storageState,
                    null,
                )
            }
            HorizontalDivider()
            LinkRow(
                "Battery temperature",
                d.temp?.let { "${number(it)} °C" } ?: d.thermalState.name,
            ) {
                inspect(4)
            }
            Section("Traffic · " + d.network)
            // A common scale preserves the download/upload ratio even at very low rates.
            if (d.rx != null && d.tx != null)
                Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    val peak = maxOf(1f, d.rx!!, d.tx!!)
                    listOf(d.rx!! to Cyan, d.tx!! to Violet).forEachIndexed { i, (rate, tint) ->
                        val y = size.height * (.25f + i * .5f)
                        drawLine(Line, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                        if (rate > 0f)
                            drawLine(
                                tint,
                                Offset(0f, y),
                                Offset(size.width * rate / peak, y),
                                2.dp.toPx(),
                            )
                    }
                }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (
                    maxWidth.value / androidx.compose.ui.platform.LocalDensity.current.fontScale <
                        300f
                )
                    Column {
                        LinkRow("Download", d.rx?.let { speed(it) } ?: d.downloadState.name) {
                            inspect(2)
                        }
                        LinkRow("Upload", d.tx?.let { speed(it) } ?: d.uploadState.name, Violet) {
                            inspect(3)
                        }
                    }
                else
                    Row {
                        Box(Modifier.weight(1f)) {
                            LinkRow("Download", d.rx?.let { speed(it) } ?: d.downloadState.name) {
                                inspect(2)
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            LinkRow(
                                "Upload",
                                d.tx?.let { speed(it) } ?: d.uploadState.name,
                                Violet,
                            ) {
                                inspect(3)
                            }
                        }
                    }
            }
        }
        LinkRow("Launcher settings", "Home, INDEX and connected services") { open("settings") }
        Section("System modules")
        NexCard(tint = Violet) {
            LinkRow("ECO", eco) { open("eco") }
            LinkRow("SYNAPSE", "Profiles and automation") { open("synapse") }
            LinkRow("NEXUS", "Optional Shizuku access and local terminal") { open("nexus") }
            LinkRow("Telemetry", "Inspect historical readings") { inspect(0) }
            LinkRow("Diagnostics", "Permissions, connectivity and source health") {
                open("diagnostics")
            }
        }
        TextButton(onClick = preview) { Text("Preview Neural Pulse") }
    }
}

@Composable
internal fun EcoPanel(
    eco: String,
    d: Device,
    pulse: PulseState,
    motion: Boolean,
    change: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexCard {
            Caption("Selected power policy")
            Text(eco, fontFamily = Display, fontSize = 28.sp, color = Mint)
            val interval = refreshMinutes(eco, pulse.intervalMinutes)
            Text(
                if (interval == null) "Manual weather refresh"
                else "Weather every $interval minutes while visible"
            )
            if (pulse.intervalMinutes != 0 && eco != "Ultra Saver")
                Caption("Weather interval set in Weather settings")
            if (d.hot) Caption("Thermal protection active", Amber)
            if (d.saver) Caption("Android Battery Saver active", Amber)
            if (d.constrained || !motion || !d.animations) Caption("Home motion paused", Amber)
        }
        Section("Home rendering limits")
        listOf(
                "Performance" to "60 fps peak · 30 idle",
                "Adaptive" to "60 fps peak · 15 idle",
                "Efficiency" to "30 fps peak · static idle",
                "Ultra Saver" to "Static · slower device sampling",
            )
            .forEach { (name, detail) ->
                val interval = refreshMinutes(name, 0)
                Choice(
                    name,
                    eco == name,
                    Modifier.fillMaxWidth(),
                    detail +
                        "\n" +
                        (if (interval == null) "Manual weather"
                        else "Default weather every $interval min"),
                ) {
                    change(name)
                }
            }
        Caption(
            "Limits apply to the Home environment. Battery, thermal and profile overrides can pause it. Other modules use static backgrounds."
        )
    }
}
