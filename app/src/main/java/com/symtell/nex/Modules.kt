package com.symtell.nex

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import org.json.JSONArray

@Composable
internal fun AppIcon(icon: Drawable, modifier: Modifier = Modifier) {
    val image =
        remember(icon) {
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val old = Rect(icon.bounds)
            icon.setBounds(0, 0, 96, 96)
            icon.draw(Canvas(bitmap))
            icon.bounds = old
            bitmap.asImageBitmap()
        }
    Image(bitmap = image, contentDescription = null, modifier = modifier)
}

internal data class IndexedApp(val label: String, val intent: Intent, val icon: Drawable)

private val baseCategories =
    listOf(
        "Communication",
        "Social",
        "Internet",
        "Media",
        "Productivity",
        "Games",
        "Utilities",
        "Finance",
        "Health",
        "Navigation",
        "Shopping",
        "System",
        "Food & Dining",
        "Development",
        "Education",
        "Travel",
        "Lifestyle",
        "Weather",
        "App Stores",
        "Customization",
        "Security",
        "News",
        "Sports & Fitness",
        "Other",
    )

private fun classifyDetail(ctx: Context, a: IndexedApp): IndexResult {
    val pkg = a.intent.component?.packageName.orEmpty()
    val meta =
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0).category }.getOrDefault(-1)
    return IndexRules.classify(pkg, a.label, meta, IndexDatabase.packages(ctx))
}

private fun classify(ctx: Context, a: IndexedApp) = classifyDetail(ctx, a).category

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun IndexPanel(
    ctx: Context,
    apps: List<IndexedApp>,
    query: String,
    launch: (IndexedApp) -> Unit,
) {
    val prefs = remember { ctx.getSharedPreferences("index", 0) }
    var custom by remember {
        mutableStateOf(
            runCatching {
                    val a = JSONArray(prefs.getString("categories", "[]"))
                    (0 until a.length()).map { a.getString(it) }
                }
                .getOrDefault(emptyList())
        )
    }
    var revision by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("All") }
    val layout =
        prefs.getString("layout", if (prefs.getBoolean("grid", true)) "Comfortable" else "List")
    val grid = layout != "List"
    var edit by remember { mutableStateOf<IndexedApp?>(null) }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    val categories = (baseCategories + custom).distinct()
    val classified =
        remember(apps, revision) {
            apps.associateWith {
                prefs.getString("cat:" + it.intent.component?.packageName, null)
                    ?: classify(ctx, it)
            }
        }
    val tabs =
        listOf("All") + categories.filter { c -> classified.values.any { it == c } || c in custom }
    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val visibleApps =
        apps.filter {
            showHidden ||
                !prefs.getBoolean("hidden:" + it.intent.component?.flattenToString(), false)
        }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${visibleApps.size} applications",
                color = Color(0xFFABC0CA),
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { adding = true }) { Text("Add category") }
            TextButton(onClick = { showHidden = !showHidden }) {
                Text(if (showHidden) "Hide hidden" else "Show hidden")
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tabs.size) { i ->
                val selected = pager.currentPage == i
                Column(
                    Modifier.clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        tabs[i],
                        color = if (selected) Color(0xFF8DE3EC) else Color(0xFFCEDDE5),
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.width(32.dp)
                            .height(2.dp)
                            .background(if (selected) Color(0xFF8DE3EC) else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = Color(0xFF284653))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val columns =
                (maxWidth.value / (if (layout == "Compact") 70f else 88f)).toInt().coerceIn(2, 7)
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = query.isBlank(),
            ) { i ->
                val category = tabs.getOrElse(i) { "All" }
                val shown =
                    visibleApps.filter {
                        it.label.contains(query, true) &&
                            (query.isNotBlank() || category == "All" || classified[it] == category)
                    }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item {
                        Text(
                            if (query.isNotBlank()) "Search / ${shown.size}"
                            else "$category / ${shown.size}",
                            color = Color(0xFFABC0CA),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                    items(shown.chunked(if (grid) columns else 1)) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { a ->
                                if (grid) {
                                    Column(
                                        Modifier.weight(1f)
                                            .combinedClickable(
                                                onClick = { launch(a) },
                                                onLongClick = { edit = a },
                                            )
                                            .padding(vertical = 8.dp, horizontal = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        AppIcon(
                                            a.icon,
                                            Modifier.size(if (layout == "Compact") 36.dp else 46.dp),
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            a.label,
                                            color = Color(0xFFE0EDF2),
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow =
                                                androidx.compose.ui.text.style.TextOverflow
                                                    .Ellipsis,
                                            textAlign =
                                                androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.height(36.dp).fillMaxWidth(),
                                        )
                                    }
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .combinedClickable(
                                                onClick = { launch(a) },
                                                onLongClick = { edit = a },
                                            )
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AppIcon(a.icon, Modifier.size(38.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            a.label,
                                            color = Color(0xFFE0EDF2),
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                        )
                                    }
                                }
                            }
                            if (grid) repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (shown.isEmpty())
                        item {
                            Text(
                                "No applications",
                                color = Color(0xFFABC0CA),
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                }
            }
        }
    }
    edit?.let { a ->
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(a.label) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    TextButton(
                        onClick = {
                            val q = ctx.getSharedPreferences("quicklink", 0)
                            val key = a.intent.component?.flattenToString().orEmpty()
                            val pins =
                                q.getString("pins", "").orEmpty().split("|").filter {
                                    it.isNotBlank()
                                }
                            if (key.isNotBlank())
                                q.edit()
                                    .putString("pins", (pins + key).distinct().joinToString("|"))
                                    .apply()
                            edit = null
                        }
                    ) {
                        Text("Pin to QUICKLINK")
                    }
                    TextButton(
                        onClick = {
                            val key = "hidden:" + a.intent.component?.flattenToString()
                            prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply()
                            revision++
                            edit = null
                        }
                    ) {
                        Text(
                            if (
                                prefs.getBoolean(
                                    "hidden:" + a.intent.component?.flattenToString(),
                                    false,
                                )
                            )
                                "Unhide application"
                            else "Hide application"
                        )
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                ctx.startActivity(
                                    Intent(
                                        android.provider.Settings
                                            .ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse(
                                            "package:" + a.intent.component?.packageName
                                        ),
                                    )
                                )
                            }
                            edit = null
                        }
                    ) {
                        Text("App information")
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                ctx.startActivity(
                                    Intent(
                                        Intent.ACTION_DELETE,
                                        android.net.Uri.parse(
                                            "package:" + a.intent.component?.packageName
                                        ),
                                    )
                                )
                            }
                            edit = null
                        }
                    ) {
                        Text("Uninstall (Android confirmation)")
                    }
                    Text("Change category")
                    (listOf("Automatic") + categories).forEach { c ->
                        TextButton(
                            onClick = {
                                val key = "cat:" + a.intent.component?.packageName
                                val e = prefs.edit()
                                if (c == "Automatic") e.remove(key) else e.putString(key, c)
                                e.apply()
                                revision++
                                edit = null
                            }
                        ) {
                            Text(c)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { edit = null }) { Text("Cancel") } },
        )
    }
    if (adding)
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New category") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank() && name.trim() !in categories) {
                            custom = custom + name.trim()
                            prefs
                                .edit()
                                .putString("categories", JSONArray(custom).toString())
                                .apply()
                        }
                        name = ""
                        adding = false
                    }
                ) {
                    Text("Save")
                }
            },
        )
}

private fun Modifier.weightForIndex() = this.fillMaxHeight()

@Composable
internal fun TerminalPanel(
    s: SynapseState,
    open: (String) -> Unit,
    search: (String) -> Unit,
    summary: String,
) {
    var command by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("LOCAL TERMINAL")
        OutlinedTextField(command, { command = it }, label = { Text("Command") })
        Button(
            onClick = {
                val c = command.trim()
                result =
                    when {
                        c == "status" -> summary
                        c == "help" -> "status | apps <query> | nexus | privacy | profile <name>"
                        c.startsWith("apps ") -> {
                            search(c.substringAfter(' '))
                            ""
                        }
                        c == "nexus" || c == "privacy" -> {
                            open("nexus")
                            ""
                        }
                        c.startsWith("profile ") -> {
                            val p =
                                listOf(
                                        "Auto",
                                        "Standard",
                                        "Work",
                                        "Night",
                                        "Travel",
                                        "Charging",
                                        "Privacy",
                                        "Low power",
                                    )
                                    .firstOrNull { it.equals(c.substringAfter(' '), true) }
                            if (p != null) {
                                s.select(p)
                                "Selected $p"
                            } else "Unknown profile"
                        }
                        else -> "Unknown command"
                    }
            }
        ) {
            Text("Execute")
        }
        Text(result)
    }
}

@Composable
internal fun HistoryPanel(s: SynapseState) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("${s.history.size} samples / collected while visible")
        Graph("Battery %", s.history.map { it.battery.toFloat() }, 100f)
        Graph("Memory %", s.history.map { it.memory.toFloat() }, 100f)
        Graph("RX KB/s", s.history.map { it.rx })
        Graph("TX KB/s", s.history.map { it.tx })
        Graph("Battery °C", s.history.map { it.temp })
        Text("DEVICE EVENTS")
        s.events.forEach { Text(it, fontSize = 11.sp) }
        TextButton(onClick = { confirm = true }) { Text("Clear history") }
    }
    if (confirm)
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Clear local history?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        s.clear()
                        confirm = false
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
}

@Composable
internal fun SignalPanel(ctx: Context, privacy: Boolean) {
    val manager = ctx.getSystemService(android.app.NotificationManager::class.java)
    val allowed =
        manager.isNotificationListenerAccessGranted(
            android.content.ComponentName(ctx, PulseNotifications::class.java)
        )
    if (!allowed)
        TextButton(
            onClick = {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                )
            }
        ) {
            Text("Enable notification access")
        }
    if (privacy) {
        Text("Privacy profile: notification content hidden")
        return
    }
    LazyColumn {
        items(NoticeStream.entries.toList(), key = { it.link }) { item ->
            val sbn = NoticeStream.active[item.link]
            var expanded by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(8.dp)) {
                Text(item.title)
                Text(
                    item.detail.ifBlank { "Content unavailable" },
                    maxLines = if (expanded) 20 else 2,
                )
                Text(
                    java.text.DateFormat.getTimeInstance().format(java.util.Date(item.time)),
                    fontSize = 10.sp,
                )
                Row {
                    TextButton(
                        onClick = { runCatching { sbn?.notification?.contentIntent?.send() } }
                    ) {
                        Text("Open")
                    }
                    if (sbn?.isClearable == true)
                        TextButton(
                            onClick = { NoticeStream.service?.cancelNotification(item.link) }
                        ) {
                            Text("Dismiss")
                        }
                }
                if (expanded)
                    sbn?.notification?.actions?.forEach { action ->
                        val inputs = action.remoteInputs
                        var reply by remember { mutableStateOf("") }
                        if (!inputs.isNullOrEmpty())
                            OutlinedTextField(reply, { reply = it }, label = { Text("Reply") })
                        TextButton(
                            onClick = {
                                runCatching {
                                    if (inputs.isNullOrEmpty()) action.actionIntent.send()
                                    else {
                                        val intent = Intent()
                                        val bundle = Bundle()
                                        inputs.forEach {
                                            bundle.putCharSequence(it.resultKey, reply)
                                        }
                                        RemoteInput.addResultsToIntent(inputs, intent, bundle)
                                        action.actionIntent.send(ctx, 0, intent)
                                    }
                                }
                            }
                        ) {
                            Text(action.title.toString())
                        }
                    }
            }
            HorizontalDivider()
        }
    }
}

internal fun shareIndexAudit(ctx: Context, apps: List<IndexedApp>) {
    val prefs = ctx.getSharedPreferences("index", 0)
    val data =
        apps.joinToString("\n") { a ->
            val pkg = a.intent.component?.packageName.orEmpty()
            val d = classifyDetail(ctx, a)
            val meta =
                runCatching { ctx.packageManager.getApplicationInfo(pkg, 0).category }
                    .getOrDefault(-1)
            listOf(
                    a.label,
                    pkg,
                    meta.toString(),
                    d.category,
                    d.rule,
                    d.confidence,
                    prefs.getString("cat:" + pkg, "").orEmpty(),
                )
                .joinToString(" | ")
        }
    ctx.startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, data),
            "Share installed app audit",
        )
    )
}

@Composable
internal fun LauncherSettings(
    ctx: Context,
    motion: Boolean,
    onMotion: (Boolean) -> Unit,
    open: (String) -> Unit,
) {
    val prefs = remember { ctx.getSharedPreferences("index", 0) }
    var layout by remember {
        mutableStateOf(
            prefs.getString("layout", if (prefs.getBoolean("grid", true)) "Comfortable" else "List")
                ?: "Comfortable"
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("App library", fontSize = 20.sp)
                Text("Display layout")
                listOf("Compact", "Comfortable", "List").forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            layout = v
                            prefs.edit().putString("layout", v).apply()
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = layout == v,
                            onClick = {
                                layout = v
                                prefs.edit().putString("layout", v).apply()
                            },
                        )
                        Text(v)
                    }
                }
            }
        }
        var contextEnabled by remember {
            mutableStateOf(ctx.getSharedPreferences("nex", 0).getBoolean("context", true))
        }
        NexCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Context strip", Modifier.weight(1f))
                Switch(
                    contextEnabled,
                    {
                        contextEnabled = it
                        ctx.getSharedPreferences("nex", 0).edit().putBoolean("context", it).apply()
                    },
                )
            }
        }
        NexCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Context sources", fontSize = 20.sp)
                listOf(
                        "battery" to "Battery warnings",
                        "storage" to "Storage warnings",
                        "calendar" to "Calendar events",
                        "notifications" to "Active notifications",
                        "alarm" to "Next alarm",
                    )
                    .forEach { (key, label) ->
                        var enabled by remember {
                            mutableStateOf(
                                ctx.getSharedPreferences("nex", 0)
                                    .getBoolean("context_" + key, true)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f))
                            Switch(
                                enabled,
                                {
                                    enabled = it
                                    ctx.getSharedPreferences("nex", 0)
                                        .edit()
                                        .putBoolean("context_" + key, it)
                                        .apply()
                                },
                            )
                        }
                    }
            }
        }
        NexCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Appearance", fontSize = 20.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Core motion", Modifier.weight(1f))
                    Switch(motion, onMotion)
                }
            }
        }
        NexCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Connected services", fontSize = 20.sp)
                TextButton(onClick = { open("sources") }) { Text("Weather location") }
            }
        }
        NexCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("About NEX//OS", fontSize = 20.sp)
                Text("SYNAPSE / 0.5.6-g · Apache 2.0")
            }
        }
        TextButton(onClick = { open("system") }) { Text("Back to Device Core") }
    }
}
