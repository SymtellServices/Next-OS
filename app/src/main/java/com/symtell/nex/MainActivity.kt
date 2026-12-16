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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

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

private val pulsePages = listOf("comms", "agenda", "feeds")

@Composable
private fun NexHome(homeRequest: Int, launcherVisible: Boolean) {
    val ctx = LocalContext.current
    val pulse = remember { PulseState(ctx.applicationContext) }
    val syn = remember { SynapseState(ctx.applicationContext) }
    val prefs = remember { ctx.getSharedPreferences("nex", 0) }
    var motion by remember { mutableStateOf(prefs.getBoolean("motion", true)) }
    var eco by remember { mutableStateOf(prefs.getString("eco", "Adaptive") ?: "Adaptive") }
    var page by rememberSaveable { mutableStateOf("home") }
    var sourceParent by rememberSaveable { mutableStateOf("settings") }
    var metric by rememberSaveable { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var autoFocus by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val device = rememberDevice(launcherVisible, page, eco, syn, motion)
    val visible = launcherVisible && device.interactive
    val privacy = syn.profile == "Privacy"
    val accent = profileColor(syn.profile)
    val canMove =
        motionAllowed(
            visible,
            page == "home",
            motion,
            device.animations,
            device.constrained,
            device.battery,
            syn.profile,
            eco,
        )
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
    LaunchedEffect(homeRequest) { if (homeRequest > 0) open("home") }
    LaunchedEffect(Unit) {
        ctx.getSharedPreferences("synapse", 0).edit().remove("assistant").apply()
    }
    val offline = device.network == "Offline"
    LaunchedEffect(pulse.refresh, visible, eco, pulse.intervalMinutes, offline) {
        if (visible) pulse.refreshVisible(eco, offline)
    }
    val library = remember { LibraryStore(ctx.applicationContext) }
    val apps = rememberLibrary(visible)
    val libraryState = rememberLazyGridState()
    fun launch(app: LibraryApp) {
        runCatching { ctx.startActivity(app.intent) }
            .onSuccess {
                if (!privacy) library.record(app.id)
                keyboard?.hide()
                focusManager.clearFocus()
            }
            .onFailure {
                Toast.makeText(ctx, "Unable to launch application", Toast.LENGTH_SHORT).show()
            }
    }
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
    val field = if (page == "home") rememberHomeField(canMove, eco, device, notice) else null
    val animateMenus =
        menuMotion(
            motionAllowed(
                visible,
                true,
                motion,
                device.animations,
                device.constrained,
                device.battery,
                syn.profile,
                eco,
            ),
            eco,
        )
    NexRootSurface(animateMenus) {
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
                .then(if (field != null) Modifier.homeField(field, canMove, accent) else Modifier)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (field != null) {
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
                                field,
                                accent,
                                canMove,
                                notice,
                                preview || NoticeStream.priority,
                                Modifier.fillMaxWidth().height(coreHeight),
                            ) {
                                open(if (notice) "comms" else "system")
                            }
                            val homeApps =
                                remember(apps) {
                                    val hidden = library.hidden()
                                    apps.orEmpty().filterNot { it.id in hidden }
                                }
                            QuickLink(ctx, homeApps, ::launch)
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
                } else if (page == "apps") {
                    CommandLibrary(
                        library,
                        apps,
                        query,
                        { query = it },
                        autoFocus,
                        { autoFocus = false },
                        ::open,
                        ::launch,
                        privacy,
                        libraryState,
                    )
                } else
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val title =
                            when (page) {
                                "system" -> "Device Core"
                                "settings" -> "Launcher settings"
                                "sources" -> "Weather settings"
                                in pulsePages -> "PULSE"
                                "telemetry",
                                "terminal",
                                "diagnostics" -> page.replaceFirstChar { it.uppercase() }
                                else -> page.uppercase()
                            }
                        if (WindowInsets.ime.getBottom(LocalDensity.current) == 0)
                            Text(
                                title,
                                color = Ice,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (page) {
                                "diagnostics" ->
                                    Diagnostics(ctx, device, pulse, visible, ::open, apps?.size)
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
                                        Box(Modifier.weight(1f)) {
                                            NexusPanel(ctx, visible, apps.orEmpty())
                                        }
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
                                            singleRow = true,
                                        ) {
                                            scope.launch { pager.animateScrollToPage(it) }
                                        }
                                        HorizontalPager(
                                            state = pager,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            pageSpacing = 12.dp,
                                        ) { i ->
                                            Box(Modifier.fillMaxSize().clipToBounds()) {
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
            if (WindowInsets.ime.getBottom(LocalDensity.current) == 0)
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

@Composable
private fun NexRootSurface(animateMenus: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMenuMotion provides animateMenus) {
        Surface(
            color = Ink,
            contentColor = Ice,
            modifier = Modifier.fillMaxSize(),
            content = content,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickLink(ctx: Context, apps: List<LibraryApp>, launch: (LibraryApp) -> Unit) {
    val prefs = remember { ctx.getSharedPreferences("quicklink", 0) }
    fun id(a: LibraryApp) = a.id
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
                        apps.firstOrNull { it.pkg == pkg }?.let { id(it) }
                    }
                    .distinct()
            )
        }
    }
    var adding by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<LibraryApp?>(null) }
    var search by remember { mutableStateOf("") }
    var anchor by remember { mutableStateOf<IntRect?>(null) }
    val current = pins.orEmpty()
    val shortcuts = current.mapNotNull { key -> apps.firstOrNull { it.id == key } }
    LaunchedEffect(shortcuts) { if (shortcuts.none { it.id == edit?.id }) edit = null }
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
        shortcuts.forEach { a ->
            var bounds by remember(a.id) { mutableStateOf<IntRect?>(null) }
            Column(
                Modifier.width(60.dp)
                    .onGloballyPositioned { bounds = it.boundsInWindow().roundToIntRect() }
                    .combinedClickable(
                        onClick = { launch(a) },
                        onLongClickLabel = "Manage shortcut",
                        onLongClick = {
                            anchor = bounds
                            edit = a
                        },
                    )
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LibraryIcon(a, Modifier.size(36.dp))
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
        NexActionSheet("Pin to QUICKLINK", { adding = false }, scroll = false) {
            val matches = apps.filter { it.id !in current && it.label.contains(search, true) }
            OutlinedTextField(
                search,
                { search = it },
                singleLine = true,
                label = { Text("Search applications") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            )
            LazyColumn(Modifier.weight(1f, fill = false)) {
                if (matches.isEmpty())
                    item { Caption("No matching applications", modifier = Modifier.padding(12.dp)) }
                items(matches, key = { it.id }) { app ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "Pin shortcut") {
                                save(current + app.id)
                                adding = false
                            }
                            .heightIn(min = MenuStyle.target)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MenuStyle.gap),
                    ) {
                        LibraryIcon(app, Modifier.size(34.dp))
                        Text(app.label, color = MenuStyle.text, fontFamily = MenuStyle.label)
                    }
                }
            }
        }
    edit?.let { app ->
        NexContextMenu(app, anchor, { edit = null }) {
            NexReorderControl("QUICKLINK", shortcuts, app.id) { delta ->
                save(reorderedPins(current, shortcuts.map { it.id }.toSet(), app.id, delta))
            }
            MenuDivider()
            NexMenuAction(
                "Remove shortcut",
                Glyph.Remove,
                detail = "Keeps the application installed",
            ) {
                save(current - app.id)
                edit = null
            }
        }
    }
}
