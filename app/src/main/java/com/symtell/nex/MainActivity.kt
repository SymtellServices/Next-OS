package com.symtell.nex

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var launcherVisible by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        launcherVisible = true
    }

    override fun onPause() {
        launcherVisible = false
        super.onPause()
    }

    private var homeRequest by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) homeRequest++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexTheme { NexHome(homeRequest, launcherVisible) } }
    }
}

private data class AppEntry(
    val label: String,
    val intent: Intent,
    val icon: android.graphics.drawable.Drawable,
)

private val pulsePages = listOf("comms", "agenda", "feeds")

@Composable
private fun NexHome(homeRequest: Int, launcherVisible: Boolean) {
    val ctx = LocalContext.current
    val pulse = remember { PulseState(ctx.applicationContext) }
    val syn = remember { SynapseState(ctx.applicationContext) }
    val prefs = remember { ctx.getSharedPreferences("nex", 0) }
    var motion by remember { mutableStateOf(prefs.getBoolean("motion", true)) }
    var eco by remember { mutableStateOf(prefs.getString("eco", "Adaptive") ?: "Adaptive") }
    var page by remember { mutableStateOf("home") }
    var sourceParent by remember { mutableStateOf("settings") }
    var metric by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var autoFocus by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val device = rememberDevice(launcherVisible, page, eco, syn)
    val visible = launcherVisible && device.interactive
    val privacy = syn.profile == "Privacy"
    val accent = profileColor(syn.profile)
    val canMove =
        visible &&
            page == "home" &&
            motion &&
            device.animations &&
            eco != "Ultra Saver" &&
            !device.constrained &&
            device.battery > 20 &&
            syn.profile !in listOf("Night", "Privacy", "Low power")
    fun open(destination: String) {
        keyboard?.hide()
        focusManager.clearFocus()
        if (destination == "sources") sourceParent = page
        query = ""
        autoFocus = false
        page = destination
    }
    fun search(value: String) {
        open("apps")
        query = value
        autoFocus = true
    }
    LaunchedEffect(homeRequest) { open("home") }
    LaunchedEffect(Unit) {
        ctx.getSharedPreferences("synapse", 0).edit().remove("assistant").apply()
    }
    val offline = device.network == "Offline"
    LaunchedEffect(pulse.refresh, visible, eco, pulse.intervalMinutes, offline) {
        if (visible) pulse.refreshVisible(eco, offline)
    }
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    LaunchedEffect(page, visible) {
        if (visible && (apps.isEmpty() || page == "apps"))
            apps =
                withContext(Dispatchers.IO) {
                    val pm = ctx.packageManager
                    pm.queryIntentActivities(
                            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                            0,
                        )
                        .filter { it.activityInfo.packageName != ctx.packageName }
                        .map {
                            AppEntry(
                                it.loadLabel(pm).toString(),
                                Intent(Intent.ACTION_MAIN)
                                    .addCategory(Intent.CATEGORY_LAUNCHER)
                                    .setClassName(it.activityInfo.packageName, it.activityInfo.name)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                it.loadIcon(pm),
                            )
                        }
                        .sortedBy { it.label.lowercase() }
                }
    }
    val indexed = remember(apps) { apps.map { IndexedApp(it.label, it.intent, it.icon) } }
    var handled by remember { mutableLongStateOf(NoticeStream.pulseEvent) }
    var preview by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf(false) }
    LaunchedEffect(NoticeStream.pulseEvent, preview, page, visible, privacy) {
        if (privacy || page == "comms") handled = NoticeStream.pulseEvent
        if (!visible || page != "home" || (handled == NoticeStream.pulseEvent && !preview))
            return@LaunchedEffect
        if (!preview && NoticeStream.entries.isEmpty()) {
            handled = NoticeStream.pulseEvent
            return@LaunchedEffect
        }
        handled = NoticeStream.pulseEvent
        notice = true
        try {
            delay(3500)
        } finally {
            notice = false
            preview = false
        }
    }
    BackHandler {
        open(
            when (page) {
                "settings",
                "diagnostics",
                "eco",
                "nexus",
                "telemetry",
                "synapse" -> "system"
                "terminal" -> "nexus"
                "sources" -> sourceParent
                else -> "home"
            }
        )
    }
    Surface(color = Ink, contentColor = Ice, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .drawWithCache {
                    val sky =
                        Brush.linearGradient(listOf(Color(0xFF091931), Ink, Color(0xFF0A1026)))
                    val wash =
                        Brush.radialGradient(
                            listOf(accent.copy(.09f), Color.Transparent),
                            Offset(size.width * .72f, size.height * .18f),
                            size.width * .9f,
                        )
                    onDrawBehind {
                        drawRect(sky)
                        drawRect(wash)
                    }
                }
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (page == "home") {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        var contextHeight by remember { mutableStateOf(0.dp) }
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val coreHeight = (maxHeight - 264.dp - contextHeight).coerceAtLeast(258.dp)
                        val clockSize =
                            if (maxWidth.value / density.fontScale < 265f) 35.sp else 46.sp
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1.15f)) {
                                    Text(
                                        SimpleDateFormat("HH:mm", Locale.getDefault())
                                            .format(Date(device.now)),
                                        fontFamily = Display,
                                        fontSize = clockSize,
                                        lineHeight = 54.sp,
                                    )
                                    Caption(
                                        SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                                            .format(Date(device.now)),
                                        accent,
                                    )
                                }
                                Column(
                                    Modifier.weight(1f)
                                        .clickable(
                                            role = Role.Button,
                                            onClickLabel = "Open weather",
                                        ) {
                                            open("feeds")
                                        }
                                        .heightIn(min = 48.dp)
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.End,
                                ) {
                                    if (pulse.lastSuccess > 0) {
                                        Text(
                                            pulse.weather.substringBefore(" /"),
                                            fontSize = 24.sp,
                                            fontFamily = Display,
                                        )
                                        Caption(pulse.weather.substringAfter(" / ", "Weather"))
                                        if (
                                            device.now - pulse.lastSuccess >
                                                (refreshMinutes(eco, pulse.intervalMinutes) ?: 60) *
                                                    60000L
                                        )
                                            Caption("Cached", Amber)
                                    } else
                                        Caption(
                                            if (pulse.latitude.isBlank()) "Set weather"
                                            else "Weather unavailable",
                                            Cyan,
                                        )
                                }
                            }
                            Box(
                                Modifier.onGloballyPositioned {
                                    contextHeight = with(density) { it.size.height.toDp() }
                                }
                            ) {
                                ContextStrip(
                                    ctx,
                                    device.battery,
                                    device.storage,
                                    privacy,
                                    visible,
                                    ::open,
                                )
                            }
                            Immersion(
                                device,
                                eco,
                                accent,
                                canMove,
                                notice,
                                preview || NoticeStream.priority,
                                Modifier.fillMaxWidth().height(coreHeight),
                            ) {
                                open(if (notice) "comms" else "system")
                            }
                            QuickLink(ctx, apps)
                            Row(
                                Modifier.fillMaxWidth()
                                    .nexFrame(accent)
                                    .clickable(role = Role.Button) { search("") }
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Canvas(Modifier.size(20.dp)) {
                                    val handle = Offset(size.width * .65f, size.height * .65f)
                                    drawCircle(
                                        accent,
                                        size.width * .32f,
                                        Offset(size.width * .4f, size.height * .4f),
                                        style = Stroke(2.dp.toPx()),
                                    )
                                    drawLine(
                                        accent,
                                        handle,
                                        Offset(size.width, size.height),
                                        2.dp.toPx(),
                                    )
                                }
                                Text(
                                    "Search apps and settings",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                } else
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val title =
                            when (page) {
                                "apps" -> "INDEX"
                                "system" -> "Device Core"
                                "settings" -> "Launcher settings"
                                "sources" -> "Weather settings"
                                in pulsePages -> "PULSE"
                                "telemetry",
                                "terminal",
                                "diagnostics" -> page.replaceFirstChar { it.uppercase() }
                                else -> page.uppercase()
                            }
                        Text(title, color = Ice, style = MaterialTheme.typography.headlineMedium)
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (page) {
                                "diagnostics" ->
                                    Diagnostics(ctx, device, pulse, visible, ::open) {
                                        shareIndexAudit(ctx, indexed)
                                    }
                                "settings" ->
                                    LauncherSettings(
                                        ctx,
                                        motion,
                                        {
                                            motion = it
                                            prefs.edit().putBoolean("motion", it).apply()
                                        },
                                        ::open,
                                    )
                                "terminal" ->
                                    TerminalPanel(
                                        syn,
                                        ::open,
                                        ::search,
                                        "Battery ${percent(device.battery)} / RAM ${percent(device.memory)}",
                                    )
                                "telemetry" -> HistoryPanel(syn, device.now, metric)
                                "synapse" -> SynapsePanel(syn)
                                "nexus" ->
                                    Column {
                                        LinkRow("Local terminal", "Launcher commands") {
                                            open("terminal")
                                        }
                                        Box(Modifier.weight(1f)) { NexusPanel(ctx, visible) }
                                    }
                                "sources" -> WeatherSettings(pulse, ctx)
                                in pulsePages -> {
                                    val pager =
                                        rememberPagerState(initialPage = pulsePages.indexOf(page)) {
                                            3
                                        }
                                    val scope = rememberCoroutineScope()
                                    LaunchedEffect(page) {
                                        val target = pulsePages.indexOf(page)
                                        if (pager.currentPage != target) pager.scrollToPage(target)
                                    }
                                    LaunchedEffect(pager) {
                                        snapshotFlow { pager.settledPage }
                                            .collect { page = pulsePages[it] }
                                    }
                                    Column {
                                        NexTabs(
                                            listOf("Notifications", "Agenda", "Weather"),
                                            pager.currentPage,
                                        ) {
                                            scope.launch { pager.animateScrollToPage(it) }
                                        }
                                        HorizontalPager(
                                            state = pager,
                                            modifier = Modifier.weight(1f),
                                        ) { i ->
                                            Box(Modifier.fillMaxSize()) {
                                                when (i) {
                                                    0 -> SignalPanel(ctx, privacy, visible)
                                                    1 ->
                                                        AgendaPanel(
                                                            ctx,
                                                            privacy,
                                                            visible && pager.currentPage == i,
                                                        )
                                                    else ->
                                                        WeatherDashboard(pulse, device.now, eco) {
                                                            open("sources")
                                                        }
                                                }
                                            }
                                        }
                                    }
                                }
                                "apps" ->
                                    Column {
                                        val requester = remember { FocusRequester() }
                                        OutlinedTextField(
                                            query,
                                            { query = it },
                                            label = { Text("Search apps and settings") },
                                            modifier =
                                                Modifier.fillMaxWidth().focusRequester(requester),
                                            singleLine = true,
                                        )
                                        LaunchedEffect(autoFocus) {
                                            if (autoFocus) {
                                                requester.requestFocus()
                                                keyboard?.show()
                                                autoFocus = false
                                            }
                                        }
                                        if (query.isNotBlank()) {
                                            val matches =
                                                listOf(
                                                        "Launcher Settings" to "settings",
                                                        "Weather location" to "sources",
                                                        "Agenda Calendar" to "agenda",
                                                        "Notifications" to "comms",
                                                        "Battery ECO" to "eco",
                                                        "Telemetry" to "telemetry",
                                                        "Diagnostics" to "diagnostics",
                                                        "Device Core" to "system",
                                                        "NEXUS" to "nexus",
                                                        "SYNAPSE" to "synapse",
                                                    )
                                                    .filter { it.first.contains(query, true) }
                                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                                matches.forEach { (label, dest) ->
                                                    TextButton(onClick = { open(dest) }) {
                                                        Text(label)
                                                    }
                                                }
                                            }
                                        }
                                        IndexPanel(ctx, indexed, query) { app ->
                                            runCatching {
                                                    ctx.startActivity(app.intent)
                                                    open("home")
                                                }
                                                .onFailure {
                                                    Toast.makeText(
                                                            ctx,
                                                            "Unable to launch application",
                                                            Toast.LENGTH_SHORT,
                                                        )
                                                        .show()
                                                }
                                        }
                                    }
                                "eco" ->
                                    EcoPanel(eco, device, pulse, motion) {
                                        eco = it
                                        prefs.edit().putString("eco", it).apply()
                                    }
                                else ->
                                    CoreDashboard(
                                        device,
                                        eco,
                                        ::open,
                                        {
                                            metric = it
                                            open("telemetry")
                                        },
                                        {
                                            open("home")
                                            preview = true
                                        },
                                    )
                            }
                        }
                    }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf("INDEX" to "apps", "PULSE" to "comms").forEach { (label, dest) ->
                    val selected = page == dest || dest == "comms" && page in pulsePages
                    Row(
                        Modifier.weight(1f)
                            .nexFrame(if (selected) accent else Line)
                            .clickable(role = Role.Button) { open(dest) }
                            .heightIn(min = 54.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(Modifier.size(20.dp)) {
                            if (dest == "apps")
                                for (i in 0..2) for (j in 0..2) drawRect(
                                    Cyan,
                                    Offset(i * size.width * .38f, j * size.height * .38f),
                                    androidx.compose.ui.geometry.Size(
                                        size.width * .22f,
                                        size.height * .22f,
                                    ),
                                )
                            else {
                                val wave = Path()
                                wave.moveTo(0f, center.y)
                                wave.cubicTo(
                                    center.x,
                                    center.y,
                                    center.x,
                                    -size.height,
                                    center.x,
                                    center.y,
                                )
                                wave.cubicTo(
                                    center.x,
                                    2 * size.height,
                                    center.x,
                                    center.y,
                                    size.width,
                                    center.y,
                                )
                                drawPath(wave, Violet, style = Stroke(2.dp.toPx()))
                            }
                        }
                        Text(
                            label,
                            Modifier.padding(start = 10.dp),
                            color = if (selected) accent else Ice,
                            fontFamily = Display,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickLink(ctx: Context, apps: List<AppEntry>) {
    val prefs = remember { ctx.getSharedPreferences("quicklink", 0) }
    fun id(a: AppEntry) = a.intent.component?.flattenToString().orEmpty()
    var pins by remember {
        mutableStateOf(prefs.getString("pins", null)?.split("|")?.filter { it.isNotBlank() })
    }
    fun save(next: List<String>) {
        pins = next
        prefs.edit().putString("pins", next.joinToString("|")).apply()
    }
    LaunchedEffect(apps) {
        if (pins == null && apps.isNotEmpty()) {
            val defaults =
                listOf(
                    Intent(Intent.ACTION_DIAL),
                    Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")),
                    Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                )
            save(
                defaults
                    .mapNotNull { intent ->
                        val pkg =
                            ctx.packageManager
                                .resolveActivity(
                                    intent,
                                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
                                )
                                ?.activityInfo
                                ?.packageName
                        apps.firstOrNull { it.intent.component?.packageName == pkg }?.let { id(it) }
                    }
                    .distinct()
            )
        }
    }
    var adding by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<AppEntry?>(null) }
    var search by remember { mutableStateOf("") }
    val current = pins.orEmpty()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("QUICKLINK", color = Cyan, fontSize = 12.sp, lineHeight = 16.sp)
        HorizontalDivider(Modifier.weight(1f))
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        current
            .mapNotNull { key -> apps.firstOrNull { id(it) == key } }
            .forEach { a ->
                Column(
                    Modifier.width(60.dp)
                        .combinedClickable(
                            onClick = {
                                runCatching { ctx.startActivity(a.intent) }
                                    .onFailure {
                                        Toast.makeText(ctx, "Unable to launch", Toast.LENGTH_SHORT)
                                            .show()
                                    }
                            },
                            onLongClick = { edit = a },
                        )
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(a.icon, Modifier.size(36.dp))
                    Text(
                        a.label,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.heightIn(min = 30.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        TextButton(
            onClick = {
                search = ""
                adding = true
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(if (current.isEmpty()) "+ Pin application" else "+ Pin")
        }
    }
    if (adding)
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Pin application") },
            text = {
                Column {
                    OutlinedTextField(
                        search,
                        { search = it },
                        singleLine = true,
                        label = { Text("Search") },
                    )
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(
                            apps.filter { id(it) !in current && it.label.contains(search, true) }
                        ) { a ->
                            Text(
                                a.label,
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            save(current + id(a))
                                            adding = false
                                        }
                                        .padding(12.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    edit?.let { a ->
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(a.label) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            save(current.filter { it != id(a) })
                            edit = null
                        }
                    ) {
                        Text("Remove")
                    }
                    TextButton(
                        onClick = {
                            val next = current.toMutableList()
                            val i = next.indexOf(id(a))
                            if (i > 0) {
                                next.removeAt(i)
                                next.add(i - 1, id(a))
                                save(next)
                            }
                            edit = null
                        }
                    ) {
                        Text("Move left")
                    }
                    TextButton(
                        onClick = {
                            val next = current.toMutableList()
                            val i = next.indexOf(id(a))
                            if (i >= 0 && i < next.lastIndex) {
                                next.removeAt(i)
                                next.add(i + 1, id(a))
                                save(next)
                            }
                            edit = null
                        }
                    ) {
                        Text("Move right")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { edit = null }) { Text("Done") } },
        )
    }
}
