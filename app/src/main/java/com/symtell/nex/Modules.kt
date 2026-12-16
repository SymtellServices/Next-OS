package com.symtell.nex

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                color = Mist,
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
                    Modifier.heightIn(min = 48.dp)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        tabs[i],
                        color = if (selected) Cyan else Color(0xFFCEDDE5),
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.width(32.dp)
                            .height(2.dp)
                            .background(if (selected) Cyan else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = Line)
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
                            color = Mist,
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
                                            color = Ice,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow =
                                                androidx.compose.ui.text.style.TextOverflow
                                                    .Ellipsis,
                                            textAlign =
                                                androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.heightIn(min = 36.dp).fillMaxWidth(),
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
                                        Text(a.label, color = Ice, fontSize = 14.sp, maxLines = 2)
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
                                color = Mist,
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
internal fun TerminalPanel(
    s: SynapseState,
    open: (String) -> Unit,
    search: (String) -> Unit,
    summary: String,
) {
    var command by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("Type help to list local commands.") }
    fun execute() {
        val c = command.trim()
        result =
            when {
                c == "status" -> summary
                c == "help" ->
                    "status\napps <query>\nnexus\nprivacy\nprofile <name>\n\n" +
                        profiles.joinToString("  /  ")
                c.startsWith("apps ") -> {
                    search(c.substringAfter(' '))
                    ""
                }
                c == "nexus" || c == "privacy" -> {
                    open("nexus")
                    ""
                }
                c.startsWith("profile ") -> {
                    val p = profiles.firstOrNull { it.equals(c.substringAfter(' '), true) }
                    if (p != null) {
                        s.select(p)
                        "Selected $p"
                    } else "Unknown profile"
                }
                else -> "Unknown command. Type help."
            }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexCard(tint = Mint) {
            Text("LOCAL  /  ${s.profile}", fontFamily = Mono, color = Mint)
            HorizontalDivider()
            Text(result, Modifier.heightIn(min = 90.dp), fontFamily = Mono, fontSize = 14.sp)
            OutlinedTextField(
                command,
                { command = it },
                label = { Text("Command") },
                prefix = { Text("› ", color = Mint) },
                textStyle = TextStyle(fontFamily = Mono, color = Ice, fontSize = 16.sp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { execute() }),
            )
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("help", "status", "apps ", "profile ", "nexus").forEach { cmd ->
                    TextButton(onClick = { command = cmd }) { Text(cmd, fontFamily = Mono) }
                }
            }
            Button(onClick = ::execute) { Text("Execute") }
        }
        Caption("Commands control the launcher locally. Shizuku actions are separate in NEXUS.")
    }
}

internal fun notificationsAllowed(ctx: Context) =
    if (android.os.Build.VERSION.SDK_INT >= 27)
        ctx.getSystemService(android.app.NotificationManager::class.java)
            .isNotificationListenerAccessGranted(
                android.content.ComponentName(ctx, PulseNotifications::class.java)
            )
    else
        android.provider.Settings.Secure.getString(
                ctx.contentResolver,
                "enabled_notification_listeners",
            )
            ?.split(":")
            ?.any {
                android.content.ComponentName.unflattenFromString(it)?.packageName ==
                    ctx.packageName
            } == true

@Composable
internal fun SignalPanel(ctx: Context, privacy: Boolean, visible: Boolean) {
    if (privacy) {
        NexCard { Text("Notifications hidden in Privacy profile") }
        return
    }
    val allowed = remember(visible) { notificationsAllowed(ctx) }
    if (!allowed) {
        NexCard {
            Text("Notification access is optional.")
            Caption(
                "Android shares active notifications with this launcher. Their contents stay in memory."
            )
            TextButton(
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        )
                    }
                }
            ) {
                Text("Enable notification access")
            }
        }
        return
    }
    val entries = NoticeStream.entries.toList()
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
    ) {
        item {
            Caption(
                if (entries.isEmpty()) "No active notifications"
                else "${entries.size} active notifications"
            )
        }
        items(entries, key = { it.link }) { item ->
            val sbn = NoticeStream.active[item.link]
            var expanded by remember { mutableStateOf(false) }
            val name = item.title.substringBefore(": ")
            val title = item.title.substringAfter(": ", "")
            val icon =
                remember(sbn) {
                    sbn?.let {
                        runCatching { ctx.packageManager.getApplicationIcon(it.packageName) }
                            .getOrNull()
                    }
                }
            var feedback by remember(item) { mutableStateOf("") }
            fun perform(action: () -> Unit) {
                feedback = if (runCatching(action).isFailure) "Action unavailable" else ""
            }
            NexCard(
                Modifier.clickable(onClickLabel = if (expanded) "Collapse" else "Expand") {
                    expanded = !expanded
                },
                if (expanded) Violet else Cyan,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (icon != null) AppIcon(icon, Modifier.size(28.dp))
                    Text(
                        name,
                        Modifier.weight(1f),
                        color = Cyan,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Caption(
                        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                            .format(java.util.Date(item.time))
                    )
                }
                if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    item.detail.ifBlank { "Content unavailable" },
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    color = Mist,
                )
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    sbn?.notification?.contentIntent?.let { intent ->
                        TextButton(onClick = { perform { intent.send() } }) { Text("Open") }
                    }
                    if (sbn?.isClearable == true)
                        TextButton(
                            onClick = {
                                perform { NoticeStream.service?.cancelNotification(item.link) }
                            }
                        ) {
                            Text("Dismiss")
                        }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Less" else "More")
                    }
                }
                if (expanded)
                    sbn?.notification?.actions?.forEach { action ->
                        val inputs = action.remoteInputs
                        var reply by remember(item, action) { mutableStateOf("") }
                        if (!inputs.isNullOrEmpty())
                            OutlinedTextField(reply, { reply = it }, label = { Text("Reply") })
                        TextButton(
                            onClick = {
                                perform {
                                    if (inputs.isNullOrEmpty()) action.actionIntent.send()
                                    else {
                                        val intent = Intent()
                                        val bundle = Bundle()
                                        inputs.forEach {
                                            bundle.putCharSequence(it.resultKey, reply)
                                        }
                                        RemoteInput.addResultsToIntent(inputs, intent, bundle)
                                        action.actionIntent.send(ctx, 0, intent)
                                        reply = ""
                                    }
                                }
                            }
                        ) {
                            Text(action.title.toString())
                        }
                    }
                if (feedback.isNotBlank()) Caption(feedback, Amber)
            }
        }
    }
}

@Composable
internal fun LauncherSettings(
    ctx: Context,
    motion: Boolean,
    onMotion: (Boolean) -> Unit,
    open: (String) -> Unit,
) {
    val prefs = remember { ctx.getSharedPreferences("index", 0) }
    val nex = remember { ctx.getSharedPreferences("nex", 0) }
    var layout by remember {
        mutableStateOf(
            prefs.getString("layout", if (prefs.getBoolean("grid", true)) "Comfortable" else "List")
        )
    }
    var group by remember { mutableStateOf("") }
    BackHandler(group.isNotBlank()) { group = "" }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (group.isEmpty()) {
            NexCard {
                listOf(
                        "Home" to "Context strip and sources",
                        "App library" to "INDEX · $layout",
                        "Appearance" to "Motion and power policy",
                        "Notifications" to "Access and privacy",
                        "Connected services" to "Weather and calendar",
                        "About" to "Version and licenses",
                    )
                    .forEach { (title, desc) -> LinkRow(title, desc) { group = title } }
            }
            TextButton(onClick = { open("system") }) { Text("Back to Device Core") }
        } else {
            TextButton(onClick = { group = "" }) { Text("‹ All settings") }
            NexCard {
                Section(group)
                when (group) {
                    "Home" -> {
                        listOf(
                                "context" to "Context strip",
                                "context_battery" to "Battery warnings",
                                "context_storage" to "Storage warnings",
                                "context_calendar" to "Calendar events",
                                "context_notifications" to "Active notifications",
                                "context_alarm" to "Next alarm",
                            )
                            .forEach { (key, label) ->
                                var enabled by
                                    remember(key) { mutableStateOf(nex.getBoolean(key, true)) }
                                NexSwitch(label, enabled) {
                                    enabled = it
                                    nex.edit().putBoolean(key, it).apply()
                                }
                            }
                    }
                    "App library" ->
                        listOf("Compact", "Comfortable", "List").forEach { v ->
                            Choice(v, layout == v, Modifier.fillMaxWidth()) {
                                layout = v
                                prefs.edit().putString("layout", v).apply()
                            }
                        }
                    "Appearance" -> {
                        NexSwitch("Core motion", motion, onMotion)
                        Caption("Follows Android reduced motion, power saver and thermal limits.")
                        LinkRow("ECO", "Rendering and refresh intervals") { open("eco") }
                    }
                    "Notifications" -> {
                        LinkRow("Android notification access") {
                            runCatching {
                                ctx.startActivity(
                                    Intent(
                                        android.provider.Settings
                                            .ACTION_NOTIFICATION_LISTENER_SETTINGS
                                    )
                                )
                            }
                        }
                        LinkRow("SYNAPSE", "Privacy hides notifications and calendar events") {
                            open("synapse")
                        }
                    }
                    "Connected services" -> {
                        LinkRow("Weather location", "City, coordinates, units and refresh") {
                            open("sources")
                        }
                        LinkRow("Agenda", "Local calendar access") { open("agenda") }
                    }
                    "About" -> {
                        Text("NEX//OS · SYNAPSE")
                        Caption(
                            "Version " +
                                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName +
                                " · Apache 2.0"
                        )
                        listOf(
                                "manrope" to "Manrope",
                                "spacegrotesk" to "Space Grotesk",
                                "ibmplexmono" to "IBM Plex Mono",
                            )
                            .forEach { (font, label) ->
                                var show by remember { mutableStateOf(false) }
                                LinkRow(label, "SIL Open Font License 1.1") { show = !show }
                                if (show)
                                    Text(
                                        remember(font) {
                                            ctx.assets
                                                .open("fonts/$font.txt")
                                                .bufferedReader()
                                                .use { it.readText() }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                            }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Diagnostics(
    ctx: Context,
    d: Device,
    pulse: PulseState,
    visible: Boolean,
    open: (String) -> Unit,
    audit: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val home =
        remember(visible) {
            ctx.packageManager
                .resolveActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
                )
                ?.activityInfo
                ?.packageName == ctx.packageName
        }
    val bridge = bridgeState(visible)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexCard {
            Section("Android integration")
            LinkRow("Default launcher", if (home) "NEX//OS" else "Not selected") {
                runCatching {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
                }
            }
            listOf(
                    "Notifications" to notificationsAllowed(ctx),
                    "Calendar" to hasCalendar(ctx),
                    "Approximate location" to
                        (ctx.checkSelfPermission(
                            android.Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED),
                )
                .forEach { (name, ok) ->
                    Text(
                        name + " · " + if (ok) "Allowed" else "Not granted",
                        color = if (ok) Mint else Mist,
                    )
                }
            LinkRow("Shizuku", bridge) { open("nexus") }
        }
        NexCard(tint = Violet) {
            Section("Weather sources", Violet)
            Text(d.network + " · " + pulse.status)
            Caption(pulse.alertStatus)
            pulse.errors.forEach { Caption(it, Amber) }
            TextButton(enabled = !pulse.busy, onClick = { pulse.request() }) {
                Text("Retry sources")
            }
            LinkRow("Manage sources") { open("sources") }
        }
        LinkRow("Share INDEX audit", "Review privacy details before sharing", Amber) {
            confirm = true
        }
    }
    if (confirm)
        Confirm(
            "Share installed app audit?",
            "This includes application names, package IDs, categories and overrides. Only share with a trusted recipient.",
            "Choose recipient",
            { confirm = false },
        ) {
            confirm = false
            audit()
        }
}
