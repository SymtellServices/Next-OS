package com.symtell.nex

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

private val Cyan = Color(0xFF78DCE8)
private val Coral = Color(0xFFAD91DA)
private val Dark = Color(0xFF03070C)

class MainActivity : ComponentActivity() {
    private var launcherVisible by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        launcherVisible = true
    }

    override fun onStop() {
        launcherVisible = false
        super.onStop()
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

@OptIn(ExperimentalFoundationApi::class)
@Suppress("DEPRECATION")
@Composable
private fun NexHome(homeRequest: Int, launcherVisible: Boolean) {
    val ctx = LocalContext.current
    val pulse = remember { PulseState(ctx.applicationContext) }

    var page by remember { mutableStateOf("home") }
    var query by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var autoFocus by remember { mutableStateOf(false) }
    fun goHome() {
        keyboard?.hide()
        focusManager.clearFocus()
        autoFocus = false
        query = ""
        page = "home"
    }
    LaunchedEffect(homeRequest) { goHome() }
    var clock by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    var memory by remember { mutableIntStateOf(0) }
    var storage by remember { mutableIntStateOf(0) }
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    val prefs = remember { ctx.getSharedPreferences("nex", 0) }
    LaunchedEffect(Unit) {
        ctx.getSharedPreferences("synapse", 0).edit().remove("assistant").apply()
    }
    var motion by remember { mutableStateOf(prefs.getBoolean("motion", true)) }
    var eco by remember { mutableStateOf(prefs.getString("eco", "Adaptive") ?: "Adaptive") }
    LaunchedEffect(pulse.refresh, launcherVisible, eco, pulse.intervalMinutes) {
        if (launcherVisible) {
            val interval =
                if (pulse.intervalMinutes > 0) pulse.intervalMinutes * 60000L
                else
                    when (eco) {
                        "Performance" -> 300000L
                        "Efficiency" -> 1800000L
                        else -> 900000L
                    }
            if (eco == "Ultra Saver" || pulse.intervalMinutes == -1)
                pulse.updateIfStale(interval, true)
            else
                while (true) {
                    pulse.updateIfStale(interval)
                    delay(30000L)
                }
        }
    }
    var temp by remember { mutableStateOf("N/A") }
    var charging by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf(0f) }
    var uptime by remember { mutableStateOf(0L) }
    var saver by remember { mutableStateOf(false) }
    val syn = remember { SynapseState(ctx.applicationContext) }
    val accent = profileColor(syn.profile)
    val privateMode = syn.profile == "Privacy"
    val activeMotion =
        launcherVisible &&
            page == "home" &&
            motion &&
            eco != "Ultra Saver" &&
            !saver &&
            battery > 20 &&
            syn.profile !in listOf("Night", "Privacy", "Low power")
    var tx by remember { mutableStateOf(0f) }
    var lastTx by remember { mutableLongStateOf(-1L) }
    var coreRadius by remember { mutableFloatStateOf(0f) }
    var coreCenter by remember { mutableStateOf<Offset?>(null) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var touch by remember { mutableStateOf<Offset?>(null) }
    var touchStarted by remember { mutableLongStateOf(0L) }
    var touchFrame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(touchStarted, activeMotion) {
        if (activeMotion && touchStarted > 0) {
            while (SystemClock.elapsedRealtime() - touchStarted < 850) {
                withFrameNanos {}
                touchFrame = SystemClock.elapsedRealtime()
            }
            touch = null
        }
    }
    val pulseProgress = remember { mutableFloatStateOf(1f) }
    var pulseRunning by remember { mutableStateOf(false) }
    var pulseDiagnostic by remember { mutableStateOf("Awaiting event") }
    var handledPulse by remember { mutableLongStateOf(NoticeStream.pulseEvent) }
    var preview by remember { mutableIntStateOf(0) }
    var handledPreview by remember { mutableIntStateOf(0) }
    val yellow = Color(0xFFE3C18B)
    var lastBytes by remember { mutableLongStateOf(-1L) }
    var lastTime by remember { mutableLongStateOf(0L) }
    LaunchedEffect(NoticeStream.pulseEvent, preview, page, launcherVisible, motion, saver, eco) {
        val requested = NoticeStream.pulseEvent != handledPulse || preview != handledPreview
        if (!requested || page != "home" || !launcherVisible) {
            pulseRunning = false
            pulseProgress.floatValue = 1f
            return@LaunchedEffect
        }
        handledPulse = NoticeStream.pulseEvent
        handledPreview = preview
        pulseDiagnostic = "Started"
        pulseRunning = true
        pulseProgress.floatValue = 0f
        try {
            if (motion && !saver && eco != "Ultra Saver") {
                val start = withFrameNanos { it }
                var elapsed = 0L
                while (elapsed < 3500000000L) {
                    elapsed = withFrameNanos { it - start }
                    pulseProgress.floatValue = (elapsed / 3500000000f).coerceIn(0f, 1f)
                }
            } else {
                pulseDiagnostic = "Static signal / power policy"
                delay(3500)
            }
            pulseDiagnostic = "Completed"
        } catch (e: kotlinx.coroutines.CancellationException) {
            pulseDiagnostic = "Cancelled / navigation or policy"
            throw e
        } finally {
            pulseRunning = false
            pulseProgress.floatValue = 1f
        }
    }
    val angleState =
        if (activeMotion && (charging || rate > .1f || tx > .1f)) {
            val transition = rememberInfiniteTransition(label = "environment")
            val animated =
                transition.animateFloat(
                    0f,
                    360f,
                    infiniteRepeatable(tween(12000, easing = LinearEasing)),
                    label = "orbit",
                )
            animated
        } else remember { mutableStateOf(0f) }
    LaunchedEffect(page, launcherVisible) {
        if (apps.isEmpty() || page == "apps") {
            val pm = ctx.packageManager
            apps =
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
    LaunchedEffect(launcherVisible, page, eco) {
        if (!launcherVisible) return@LaunchedEffect
        while (true) {
            clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            battery =
                ctx.getSystemService(BatteryManager::class.java)
                    .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val info = ActivityManager.MemoryInfo()
            ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            memory =
                if (info.totalMem > 0)
                    ((1 - info.availMem.toDouble() / info.totalMem) * 100).toInt()
                else 0
            val fs = StatFs(Environment.getDataDirectory().path)
            storage = ((1 - fs.availableBytes.toDouble() / fs.totalBytes) * 100).toInt()
            val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            temp =
                b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                    ?.takeIf { it != Int.MIN_VALUE }
                    ?.let { "${it/10f}°C" } ?: "N/A"
            charging = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) > 0
            uptime = SystemClock.elapsedRealtime() / 60000
            saver = ctx.getSystemService(PowerManager::class.java).isPowerSaveMode
            val now = SystemClock.elapsedRealtime()
            val bytes = TrafficStats.getTotalRxBytes()
            rate =
                if (bytes >= 0 && lastBytes >= 0 && now > lastTime)
                    ((bytes - lastBytes).coerceAtLeast(0) * 1000f / (now - lastTime) / 1024)
                else 0f
            val sent = TrafficStats.getTotalTxBytes()
            tx =
                if (sent >= 0 && lastTx >= 0 && now > lastTime)
                    ((sent - lastTx).coerceAtLeast(0) * 1000f / (now - lastTime) / 1024)
                else 0f
            lastTx = sent
            lastBytes = bytes
            lastTime = now
            val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
            val network =
                runCatching {
                        val cap = cm.getNetworkCapabilities(cm.activeNetwork)
                        when {
                            cap == null -> "Offline"
                            cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ->
                                "Wi-Fi"
                            cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ->
                                "Cellular"
                            else -> "Connected"
                        }
                    }
                    .getOrDefault("Unknown")
            syn.tick(
                battery,
                memory,
                rate,
                tx,
                temp.substringBefore("°").toFloatOrNull() ?: 0f,
                charging,
                network,
            )
            delay(
                if (eco == "Ultra Saver") 60000
                else if (eco == "Efficiency") 10000
                else if (page == "home" || page == "system" || page == "telemetry") 2000 else 10000
            )
        }
    }
    BackHandler {
        if (page in listOf("settings", "diagnostics", "eco", "nexus", "telemetry", "synapse"))
            page = "system"
        else if (page == "terminal") page = "nexus" else goHome()
    }
    Surface(color = Dark, contentColor = Color(0xFFE0EDF2), modifier = Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .safeDrawingPadding()
                .onGloballyPositioned { rootOrigin = it.positionInRoot() }
                .pointerInput(activeMotion) {
                    if (activeMotion)
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                e.changes
                                    .firstOrNull { it.pressed }
                                    ?.position
                                    ?.let {
                                        touch = it
                                        touchStarted = SystemClock.elapsedRealtime()
                                        touchFrame = touchStarted
                                    }
                            }
                        }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val angle = angleState.value
                val touchAge = (touchFrame - touchStarted).coerceAtLeast(0L) / 850f
                val glow = 0f
                val centerPoint =
                    if (page == "home") coreCenter ?: Offset(size.width * .5f, size.height * .35f)
                    else Offset(size.width * .5f, size.height * .35f)
                drawRect(Brush.verticalGradient(listOf(Color(0xFF09141E), Dark, Color(0xFF08121B))))
                drawRect(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = .09f), Color.Transparent),
                        center = centerPoint,
                        radius = size.width * .85f,
                    )
                )
                if (page == "home") {
                    for (i in 1..8) {
                        val y = size.height * (.48f + i * .065f)
                        drawLine(
                            accent.copy(alpha = .035f),
                            Offset(0f, y),
                            Offset(size.width, y),
                            1f,
                        )
                    }
                    for (i in -4..4) {
                        drawLine(
                            accent.copy(alpha = .045f),
                            Offset(centerPoint.x + i * 12.dp.toPx(), centerPoint.y),
                            Offset(centerPoint.x + i * size.width * .24f, size.height),
                            1f,
                        )
                    }
                }
                for (i in 0..11) {
                    val side = if (i % 2 == 0) -1 else 1
                    val y = size.height * (.05f + (i / 2) * .17f)
                    val pts =
                        listOf(
                            Offset(centerPoint.x + side * size.width * .5f, y),
                            Offset(centerPoint.x + side * size.width * .34f, y),
                            Offset(
                                centerPoint.x + side * size.width * .22f,
                                centerPoint.y + (y - centerPoint.y) * .45f,
                            ),
                            Offset(
                                centerPoint.x + side * size.width * .12f,
                                centerPoint.y + (y - centerPoint.y) * .45f,
                            ),
                        )
                    val hit =
                        touch?.let { t ->
                            (0..2).minOf { j ->
                                val a = pts[j]
                                val d = pts[j + 1] - a
                                val v = t - a
                                val f =
                                    ((v.x * d.x + v.y * d.y) /
                                            (d.x * d.x + d.y * d.y).coerceAtLeast(1f))
                                        .coerceIn(0f, 1f)
                                (t - a - d * f).getDistance()
                            }
                        } ?: Float.MAX_VALUE
                    val energy =
                        if (activeMotion && hit < 100.dp.toPx())
                            (1f - touchAge).coerceIn(0f, 1f) * (1f - hit / 100.dp.toPx())
                        else 0f
                    if (energy > 0f) {
                        for (j in 0..2) {
                            drawLine(
                                accent.copy(alpha = energy * .22f),
                                pts[j],
                                pts[j + 1],
                                7.dp.toPx(),
                            )
                            drawLine(accent.copy(alpha = energy), pts[j], pts[j + 1], 2.dp.toPx())
                        }
                        val q = (touchAge * 3f).coerceIn(0f, 2.999f)
                        val j = q.toInt()
                        drawCircle(
                            accent.copy(alpha = energy),
                            4.dp.toPx(),
                            pts[j] + (pts[j + 1] - pts[j]) * (q - j),
                        )
                    }
                    for (j in 0..2) drawLine(
                        accent.copy(alpha = (if (page == "home") .075f else .012f) + glow * .35f),
                        pts[j],
                        pts[j + 1],
                        1.dp.toPx(),
                    )
                    drawCircle(
                        accent.copy(alpha = if (page == "home") .20f else .03f),
                        2.dp.toPx(),
                        pts[1],
                    )
                    if (activeMotion) {
                        for (direction in 0..1) {
                            val traffic = if (direction == 0) rate else tx
                            if (traffic > .1f || glow > 0f) {
                                val f = (angle / 360f * 3 + i * .17f + direction * .4f) % 1f
                                val q = (if (direction == 0) f else 1f - f) * 2.999f
                                val j = q.toInt()
                                val point = pts[j] + (pts[j + 1] - pts[j]) * (q - j)
                                val col = if (direction == 0) accent else Coral
                                drawCircle(col.copy(alpha = .18f), 6.dp.toPx(), point)
                                drawCircle(col, 2.dp.toPx(), point)
                            }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (page == "home")
                        Column(Modifier.fillMaxSize()) {
                            Column(
                                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            clock,
                                            fontSize = 49.sp,
                                            fontWeight =
                                                androidx.compose.ui.text.font.FontWeight.Light,
                                            fontFamily = FontFamily.SansSerif,
                                        )
                                        Text(
                                            SimpleDateFormat("EEE / MMM dd", Locale.getDefault())
                                                .format(Date())
                                                .uppercase(),
                                            color = Cyan,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            pulse.weather.substringBefore(" /"),
                                            color = Color(0xFFE0EDF2),
                                            fontSize = 22.sp,
                                        )
                                        Text(
                                            pulse.weather.substringAfter(" / ", "LOCAL WEATHER"),
                                            color = Color(0xFF9CB5C0),
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                                ContextStrip(ctx, battery, storage, privateMode, launcherVisible) {
                                    page = it
                                }
                                Box(
                                    Modifier.fillMaxWidth()
                                        .height(280.dp)
                                        .onGloballyPositioned {
                                            coreCenter =
                                                it.positionInRoot() - rootOrigin +
                                                    Offset(it.size.width / 2f, it.size.height / 2f)
                                            coreRadius = minOf(it.size.width, it.size.height) * .45f
                                        }
                                        .clickable {
                                            page = if (pulseRunning) "comms" else "system"
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val angle = angleState.value
                                        val r = size.minDimension * .45f
                                        fun ring(
                                            rad: Float,
                                            col: Color,
                                            sweep: Float,
                                            width: Float,
                                            start: Float = -90f,
                                        ) {
                                            drawArc(
                                                col,
                                                start,
                                                sweep,
                                                false,
                                                topLeft = center - Offset(rad, rad),
                                                size =
                                                    androidx.compose.ui.geometry.Size(
                                                        rad * 2,
                                                        rad * 2,
                                                    ),
                                                style = Stroke(width.dp.toPx()),
                                            )
                                        }
                                        drawCircle(
                                            Brush.radialGradient(
                                                listOf(Cyan.copy(alpha = .14f), Color.Transparent),
                                                center,
                                                r,
                                            ),
                                            r,
                                        )
                                        for (i in 1..5) {
                                            val rr = r * (.35f + i * .12f)
                                            ring(rr, Cyan.copy(alpha = .08f), 360f, 1f)
                                        }
                                        for (i in 0..2) {
                                            val rr = r * (.82f + i * .065f)
                                            ring(
                                                rr,
                                                Cyan.copy(alpha = .07f),
                                                battery.coerceIn(0, 100) * 3.6f,
                                                8f + i * 3f,
                                            )
                                        }
                                        ring(r, Cyan.copy(alpha = .18f), 360f, 1f)
                                        ring(r * .91f, Cyan, battery.coerceIn(0, 100) * 3.6f, 5f)
                                        ring(r * .78f, Cyan.copy(alpha = .22f), 360f, 1f)
                                        ring(r * .68f, Cyan.copy(alpha = .12f), 360f, 1f)
                                        rotate(if (activeMotion && charging) angle else 0f) {
                                            for (i in 0..59) rotate(i * 6f) {
                                                drawLine(
                                                    Cyan.copy(
                                                        alpha = if (i % 5 == 0) .8f else .25f
                                                    ),
                                                    center + Offset(0f, -r * .96f),
                                                    center + Offset(0f, -r),
                                                    1.dp.toPx(),
                                                )
                                            }
                                        }
                                        if (activeMotion && charging)
                                            ring(r * .58f, Cyan, 70f, 2f, angle)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            if (pulseRunning) "NOTIFICATION RECEIVED"
                                            else "DEVICE CORE",
                                            color = accent,
                                            fontSize = 10.sp,
                                        )
                                        Text(
                                            if (pulseRunning) "INCOMING"
                                            else if (battery in 0..100) "$battery%" else "N/A",
                                            fontSize = if (pulseRunning) 17.sp else 40.sp,
                                        )
                                        Text(
                                            if (pulseRunning) "OPEN PULSE"
                                            else if (charging) "CHARGING" else "POWER",
                                            color = yellow,
                                            fontSize = 10.sp,
                                        )
                                    }
                                }
                            }
                            QuickLink(ctx, apps)
                            Text(
                                "›_  Search applications",
                                color = Cyan,
                                fontSize = 12.sp,
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            query = ""
                                            autoFocus = true
                                            page = "apps"
                                        }
                                        .padding(12.dp),
                            )
                        }
                    else
                        Column(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(
                                when (page) {
                                    "apps" -> "INDEX"
                                    "system" -> "DEVICE CORE"
                                    "comms" -> "PULSE"
                                    "settings" -> "LAUNCHER SETTINGS"
                                    "agenda" -> "PULSE"
                                    "feeds" -> "PULSE"
                                    "sources" -> "WEATHER SETTINGS"
                                    else -> page.uppercase()
                                },
                                color = Color(0xFFE0EDF2),
                                fontSize = 24.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            )
                            if (page == "diagnostics") {
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                    Text(pulse.status)
                                    pulse.errors.forEach {
                                        Text(
                                            it,
                                            modifier = Modifier.padding(8.dp),
                                            fontSize = 12.sp,
                                        )
                                    }
                                    TextButton(onClick = { pulse.request() }) {
                                        Text("Retry sources")
                                    }
                                    TextButton(
                                        onClick = {
                                            shareIndexAudit(
                                                ctx,
                                                apps.map {
                                                    IndexedApp(it.label, it.intent, it.icon)
                                                },
                                            )
                                        }
                                    ) {
                                        Text("Share INDEX audit")
                                    }
                                    TextButton(onClick = { page = "sources" }) {
                                        Text("Manage sources")
                                    }
                                }
                            } else if (page == "settings") {
                                LauncherSettings(
                                    ctx,
                                    motion,
                                    {
                                        motion = it
                                        prefs.edit().putBoolean("motion", it).apply()
                                    },
                                    { page = it },
                                )
                            } else if (page == "terminal") {
                                TerminalPanel(
                                    syn,
                                    { page = it },
                                    {
                                        query = it
                                        autoFocus = true
                                        page = "apps"
                                    },
                                    "Battery $battery% / RAM $memory%",
                                )
                            } else if (page == "telemetry") {
                                HistoryPanel(syn)
                            } else if (page == "synapse") {
                                SynapsePanel(
                                    syn,
                                    ctx,
                                    { page = it },
                                    {
                                        query = it
                                        autoFocus = true
                                        page = "apps"
                                    },
                                    "Battery $battery% / RAM $memory% / RX $rate / TX $tx KB/s",
                                )
                            } else if (page == "nexus") {
                                Column {
                                    TextButton(onClick = { page = "terminal" }) {
                                        Text("Local terminal")
                                    }
                                    Box(Modifier.weight(1f)) { NexusPanel(ctx) }
                                }
                            } else if (page == "sources") {
                                PulsePanel(pulse, page, ctx, privateMode)
                            } else if (page in listOf("feeds", "comms", "agenda")) {
                                val destinations = listOf("comms", "agenda", "feeds")
                                val pager =
                                    rememberPagerState(initialPage = destinations.indexOf(page)) {
                                        3
                                    }
                                val scope = rememberCoroutineScope()
                                LaunchedEffect(page) {
                                    val target = destinations.indexOf(page)
                                    if (pager.currentPage != target) pager.scrollToPage(target)
                                }
                                LaunchedEffect(pager) {
                                    snapshotFlow { pager.settledPage }
                                        .collect { page = destinations[it] }
                                }
                                Column(Modifier.weight(1f)) {
                                    Row(Modifier.fillMaxWidth()) {
                                        listOf("Notifications", "Agenda", "Weather")
                                            .forEachIndexed { i, label ->
                                                TextButton(
                                                    onClick = {
                                                        scope.launch {
                                                            pager.animateScrollToPage(i)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Text(
                                                        label,
                                                        color =
                                                            if (pager.currentPage == i) Cyan
                                                            else Color.LightGray,
                                                        fontSize = 12.sp,
                                                    )
                                                }
                                            }
                                    }
                                    HorizontalPager(
                                        state = pager,
                                        modifier = Modifier.weight(1f),
                                        userScrollEnabled = true,
                                    ) { i ->
                                        Column(Modifier.fillMaxSize()) {
                                            if (i == 1)
                                                AgendaPanel(
                                                    ctx,
                                                    privateMode,
                                                    launcherVisible && pager.currentPage == i,
                                                )
                                            else
                                                PulsePanel(pulse, destinations[i], ctx, privateMode)
                                        }
                                    }
                                }
                            } else if (page == "apps") {
                                val requester = remember { FocusRequester() }
                                OutlinedTextField(
                                    query,
                                    { query = it },
                                    label = { Text("Search apps and settings") },
                                    modifier = Modifier.fillMaxWidth().focusRequester(requester),
                                    singleLine = true,
                                )
                                LaunchedEffect(Unit) {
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
                                            )
                                            .filter { it.first.contains(query, true) }
                                    if (matches.isNotEmpty())
                                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                                            matches.forEach { (label, dest) ->
                                                TextButton(
                                                    onClick = {
                                                        keyboard?.hide()
                                                        focusManager.clearFocus()
                                                        query = ""
                                                        page = dest
                                                    }
                                                ) {
                                                    Text(label)
                                                }
                                            }
                                        }
                                }
                                IndexPanel(
                                    ctx,
                                    apps.map { IndexedApp(it.label, it.intent, it.icon) },
                                    query,
                                ) { app ->
                                    runCatching {
                                            ctx.startActivity(app.intent)
                                            goHome()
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
                            } else if (page == "eco") {
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                    listOf("Performance", "Adaptive", "Efficiency", "Ultra Saver")
                                        .forEach { mode ->
                                            NexCard(
                                                Modifier.fillMaxWidth()
                                                    .padding(vertical = 5.dp)
                                                    .clickable {
                                                        eco = mode
                                                        prefs.edit().putString("eco", mode).apply()
                                                    }
                                            ) {
                                                Row(
                                                    Modifier.padding(16.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    RadioButton(
                                                        eco == mode,
                                                        onClick = {
                                                            eco = mode
                                                            prefs
                                                                .edit()
                                                                .putString("eco", mode)
                                                                .apply()
                                                        },
                                                    )
                                                    Text(mode)
                                                }
                                            }
                                        }
                                }
                            } else {
                                Box(Modifier.weight(1f)) {
                                    CoreDashboard(
                                        battery,
                                        memory,
                                        storage,
                                        temp,
                                        charging,
                                        rate,
                                        uptime,
                                        eco,
                                        { page = it },
                                        {
                                            goHome()
                                            preview++
                                        },
                                    )
                                }
                            }
                        }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("INDEX" to "apps", "PULSE" to "comms").forEach { (label, dest) ->
                        Module(label, Modifier.weight(1f)) {
                            if (dest == "home") goHome()
                            else {
                                keyboard?.hide()
                                focusManager.clearFocus()
                                query = ""
                                page = dest
                            }
                        }
                    }
                }
            }
            if (page == "home" && pulseRunning && motion && !saver && eco != "Ultra Saver")
                Canvas(Modifier.matchParentSize()) {
                    val origin = coreCenter ?: return@Canvas
                    val p = pulseProgress.floatValue
                    val reach =
                        kotlin.math.hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
                    for (i in 0..2) {
                        val phase = p * 1.65f - i * .20f
                        if (phase in 0f..1f) {
                            val radius = coreRadius + phase * reach
                            drawCircle(
                                accent.copy(alpha = (1f - phase) * .65f),
                                radius,
                                origin,
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                }
        }
    }
}

@Composable
private fun Metric(
    label: String,
    value: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier.border(1.dp, color.copy(alpha = .35f), CutCornerShape(5.dp)).padding(7.dp)) {
        Text(label, color = color, fontSize = 9.sp)
        Text(value, fontSize = 19.sp, fontFamily = FontFamily.SansSerif)
        Box(Modifier.fillMaxWidth().height(4.dp).background(color.copy(alpha = .15f))) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
        }
    }
}

@Composable
private fun Module(label: String, modifier: Modifier = Modifier, action: () -> Unit) {
    Surface(
        onClick = action,
        modifier = modifier.height(48.dp),
        shape = CutCornerShape(4.dp),
        color = Cyan.copy(alpha = .045f),
        border = BorderStroke(1.dp, Cyan.copy(alpha = .25f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (label) {
                        "HOME" -> "⌂"
                        "INDEX" -> "▦"
                        "PULSE" -> "∿"
                        else -> "◇"
                    },
                    color = Cyan,
                    fontSize = 15.sp,
                )
                Text(label, color = Cyan, fontSize = 12.sp)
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
    Text("QUICKLINK", color = Cyan, fontSize = 10.sp)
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
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.height(30.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        Text(
            "+",
            color = Cyan,
            fontSize = 24.sp,
            modifier =
                Modifier.size(48.dp)
                    .clickable {
                        search = ""
                        adding = true
                    }
                    .padding(10.dp),
        )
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
