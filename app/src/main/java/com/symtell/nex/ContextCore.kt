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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val teal = Color(0xFF42F5E6)
private val panel = Color(0xFF10252E)

private data class Event(val title: String, val start: Long, val end: Long, val allDay: Boolean)

private fun hasCalendar(ctx: Context) =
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
                    .query(uri, arrayOf("title", "begin", "end", "allDay"), null, null, "begin ASC")
                    ?.use { c ->
                        buildList {
                            while (c.moveToNext() && size < 100) add(
                                Event(
                                    c.getString(0) ?: "Event",
                                    c.getLong(1),
                                    c.getLong(2),
                                    c.getInt(3) != 0,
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
    var upcoming by remember { mutableStateOf<Event?>(null) }
    var alarm by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(privacy, visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            val today = java.time.LocalDate.now()
            upcoming =
                if (privacy) null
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
        NexCard(
            Modifier.fillMaxWidth().clickable { open(it.third) },
            colors = CardDefaults.cardColors(containerColor = panel),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(it.first, color = teal, fontSize = 11.sp)
                Text(it.second, maxLines = 2)
            }
        }
    }
}

@Composable
internal fun AgendaPanel(ctx: Context, privacy: Boolean, visible: Boolean) {
    var granted by remember { mutableStateOf(hasCalendar(ctx)) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
        }
    var list by remember { mutableStateOf(emptyList<Event>()) }
    LaunchedEffect(granted, privacy, visible) {
        if (granted && !privacy && visible)
            while (true) {
                list =
                    events(ctx).filter { e ->
                        if (e.allDay)
                            java.time.Instant.ofEpochMilli(e.end)
                                .atZone(java.time.ZoneOffset.UTC)
                                .toLocalDate()
                                .isAfter(java.time.LocalDate.now())
                        else e.end > System.currentTimeMillis()
                    }
                delay(60000)
            }
    }
    if (privacy) {
        Text("Agenda hidden in Privacy profile")
        return
    }
    if (!granted) {
        Text("Calendar access is optional. Events stay on your device.")
        Button(onClick = { request.launch(android.Manifest.permission.READ_CALENDAR) }) {
            Text("Enable calendar access")
        }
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
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(onClick = { day = null }) { Text("All") }
        (0L..6L).forEach { offset ->
            val date = today.plusDays(offset)
            TextButton(onClick = { day = date }) {
                Text(
                    date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d")),
                    color = if (day == date) teal else Color.LightGray,
                )
            }
        }
    }
    TextButton(
        onClick = {
            runCatching {
                ctx.startActivity(
                    Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                        .putExtra(
                            CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                            (day ?: today).atStartOfDay(zone).toInstant().toEpochMilli(),
                        )
                )
            }
        }
    ) {
        Text("+ Create event")
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(day?.toString() ?: "Next seven days", color = teal)
            ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.let {
                Text("Next alarm: " + time(it.triggerTime))
            }
        }
        items(shown) { e ->
            NexCard(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = panel),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(eventTime(e), color = teal, fontSize = 12.sp)
                    Text(e.title)
                }
            }
        }
        if (granted && shown.isEmpty()) item { Text("No upcoming events available") }
    }
}

@Composable
internal fun CoreDashboard(
    battery: Int,
    memory: Int,
    storage: Int,
    temp: String,
    charging: Boolean,
    rate: Float,
    uptime: Long,
    eco: String,
    open: (String) -> Unit,
    preview: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = panel)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SYSTEM OVERVIEW", color = teal, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Battery" to battery, "Memory" to memory, "Storage" to storage)
                        .forEach { (label, value) ->
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { value.coerceIn(0, 100) / 100f },
                                        modifier = Modifier.size(64.dp),
                                        color =
                                            when (label) {
                                                "Memory" -> Color(0xFF42F5E6)
                                                "Storage" -> Color(0xFFFF4569)
                                                else -> Color(0xFFE9FF55)
                                            },
                                        trackColor = Color(0xFF29434B),
                                    )
                                    Text(if (value < 0) "N/A" else "$value%", fontSize = 14.sp)
                                }
                                Text(label, fontSize = 12.sp)
                            }
                        }
                }
                HorizontalDivider()
                Text(
                    "Temperature $temp  ·  ${if(charging) "Charging" else "On battery"}",
                    fontSize = 13.sp,
                )
                Text(
                    "RX ${rate.toInt()} KB/s  ·  Uptime ${uptime/60}h ${uptime%60}m",
                    fontSize = 13.sp,
                )
            }
        }
        CoreTile("Launcher Settings", "Appearance, layout and behavior") { open("settings") }
        Text("SYSTEM MODULES", color = teal, fontSize = 11.sp)
        listOf(
                listOf(
                    Triple("ECO", eco, "eco"),
                    Triple("SYNAPSE", "Profiles & automation", "synapse"),
                ),
                listOf(
                    Triple("NEXUS", "Advanced access & terminal", "nexus"),
                    Triple("Telemetry", "Historical data", "telemetry"),
                ),
            )
            .forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (title, detail, dest) ->
                        Box(Modifier.weight(1f)) { CoreTile(title, detail) { open(dest) } }
                    }
                }
            }
        CoreTile("Diagnostics", "Permissions, reports and troubleshooting") { open("diagnostics") }
        TextButton(onClick = preview) { Text("Preview Neural Pulse") }
    }
}

@Composable
private fun CoreTile(title: String, detail: String, action: () -> Unit) {
    NexCard(
        Modifier.fillMaxWidth().heightIn(min = 100.dp).clickable(onClick = action),
        colors = CardDefaults.cardColors(containerColor = panel),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title + "  ›", color = teal, fontSize = 17.sp)
            Text(detail, fontSize = 12.sp)
        }
    }
}
