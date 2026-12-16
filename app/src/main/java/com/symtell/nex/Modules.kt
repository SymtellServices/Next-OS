package com.symtell.nex

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun AppIcon(icon: Drawable, modifier: Modifier = Modifier) {
    val image = remember(icon) { nativeBitmap(icon, 96).asImageBitmap() }
    Image(bitmap = image, contentDescription = null, modifier = modifier)
}

internal val baseCategories =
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

@Composable
internal fun TerminalPanel(
    s: SynapseState,
    open: (String) -> Unit,
    search: (String) -> Unit,
    summary: String,
) {
    var command by remember { mutableStateOf("") }
    val transcript = remember { mutableStateListOf<Pair<String, String>>() }
    val outputScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    fun execute() {
        val c = command.trim()
        if (c.isBlank()) return
        command = ""
        if (c == "clear") {
            transcript.clear()
            return
        }
        val result =
            when {
                c == "status" -> summary
                c == "help" ->
                    "clear\nstatus\napps <query>\nnexus\nprivacy\nprofile <name>\n\n" +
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
        if (result.isNotEmpty()) {
            if (transcript.size >= 20) transcript.removeAt(0)
            transcript.add(c to result)
            scope.launch {
                withFrameNanos {}
                outputScroll.scrollTo(outputScroll.maxValue)
            }
        }
    }
    Column(
        Modifier.fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xFF02070C))
            .padding(horizontal = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "LOCAL  /  ${s.profile}",
                Modifier.weight(1f),
                fontFamily = Mono,
                color = Mint,
                fontSize = 14.sp,
            )
            TextButton(onClick = { transcript.clear() }) { Text("Clear", fontFamily = Mono) }
        }
        HorizontalDivider(color = Line)
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(outputScroll)
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (transcript.isEmpty())
                Text(
                    "Type help for commands. This session stays in memory.",
                    fontFamily = Mono,
                    color = Mist,
                    fontSize = 14.sp,
                )
            transcript.forEach { (cmd, response) ->
                Text("nex › $cmd", fontFamily = Mono, color = Mint, fontSize = 14.sp)
                Text(response, fontFamily = Mono, color = Ice, fontSize = 14.sp)
            }
        }
        HorizontalDivider(color = Line)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("› ", fontFamily = Mono, color = Mint)
            androidx.compose.foundation.text.BasicTextField(
                command,
                { command = it.take(256) },
                Modifier.weight(1f).padding(vertical = 12.dp),
                textStyle = TextStyle(fontFamily = Mono, color = Ice, fontSize = 16.sp),
                singleLine = true,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Mint),
                keyboardOptions =
                    KeyboardOptions(imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { execute() }),
                decorationBox = { field ->
                    Box {
                        if (command.isEmpty()) Text("Command", fontFamily = Mono, color = Mist)
                        field()
                    }
                },
            )
            TextButton(onClick = ::execute) { Text("Run", fontFamily = Mono) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf("help", "status", "apps ", "profile ", "nexus", "privacy").forEach { cmd ->
                TextButton(onClick = { command = cmd }) { Text(cmd, fontFamily = Mono) }
            }
        }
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
@OptIn(ExperimentalLayoutApi::class)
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
            NexMenuAction("Enable notification access", Glyph.Shield) {
                runCatching {
                    ctx.startActivity(
                        Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    )
                }
            }
        }
        return
    }
    val entries = NoticeStream.entries.sortedByDescending { it.time }
    val groups = entries.groupBy { NoticeStream.active[it.link]?.packageName ?: it.link }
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
        groups.forEach { (pkg, group) ->
            item("app/" + pkg) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val icon =
                        remember(pkg) {
                            runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()
                        }
                    if (icon != null) AppIcon(icon, Modifier.size(30.dp))
                    Text(
                        group.first().source.ifBlank { pkg },
                        Modifier.weight(1f),
                        color = Cyan,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Caption(group.size.toString())
                }
            }
            items(group, key = { it.link }) { item ->
                val sbn = NoticeStream.active[item.link]
                var expanded by remember { mutableStateOf(false) }
                val title = item.title.removePrefix(item.source + ": ")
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
                        Text(
                            title.ifBlank { "Notification" },
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Caption(
                            java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                                .format(java.util.Date(item.time))
                        )
                    }

                    Text(
                        item.detail.ifBlank { "Content unavailable" },
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        color = Mist,
                    )
                    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth()) {
                        sbn?.notification?.contentIntent?.let { intent ->
                            NexMenuAction("Open", Glyph.Launch, compact = true) {
                                perform { intent.send() }
                            }
                        }
                        if (sbn?.isClearable == true)
                            NexMenuAction("Dismiss", Glyph.Close, compact = true) {
                                perform { NoticeStream.service?.cancelNotification(item.link) }
                            }
                        NexMenuAction(
                            if (expanded) "Less" else "More",
                            if (expanded) Glyph.Less else Glyph.More,
                            compact = true,
                        ) {
                            expanded = !expanded
                        }
                    }
                    if (expanded && !sbn?.notification?.actions.isNullOrEmpty())
                        HorizontalDivider(color = Line)
                    if (expanded)
                        sbn?.notification?.actions?.forEach { action ->
                            val inputs = action.remoteInputs
                            var reply by remember(item, action) { mutableStateOf("") }
                            if (!inputs.isNullOrEmpty())
                                OutlinedTextField(reply, { reply = it }, label = { Text("Reply") })
                            NexMenuAction(
                                action.title.toString(),
                                if (inputs.isNullOrEmpty()) Glyph.Launch else Glyph.Reply,
                            ) {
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
                        }
                    if (feedback.isNotBlank()) Caption(feedback, Amber)
                }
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
                    "App library" -> {
                        listOf("Compact", "Comfortable", "List").forEach { v ->
                            NexSelectionMenu(v, layout == v, Modifier.fillMaxWidth()) {
                                layout = v
                                prefs.edit().putString("layout", v).apply()
                            }
                        }
                        LinkRow("Open INDEX", "Options for Quick Access, order and usage history") {
                            open("apps")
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
                                NexMenuAction(
                                    label,
                                    if (show) Glyph.Less else Glyph.More,
                                    detail = "SIL Open Font License 1.1",
                                ) {
                                    show = !show
                                }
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
    componentCount: Int?,
) {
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
            NexMenuAction("Retry sources", Glyph.Refresh, enabled = !pulse.busy) { pulse.request() }
            LinkRow("Manage sources") { open("sources") }
        }
        LinkRow(
            "INDEX",
            componentCount?.let { "$it launchable components · local only" } ?: "Loading",
        ) {
            open("apps")
        }
    }
}
