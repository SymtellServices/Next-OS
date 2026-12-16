package com.symtell.nex

import android.app.ActivityManager
import android.content.*
import android.net.*
import android.os.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

internal enum class SampleState {
    Loading,
    Unavailable,
    Unsupported,
    Stale,
    Valid,
}

internal fun sampleState(available: Boolean, previous: SampleState, supported: Boolean = true) =
    when {
        !supported -> SampleState.Unsupported
        available -> SampleState.Valid
        previous == SampleState.Valid || previous == SampleState.Stale -> SampleState.Stale
        else -> SampleState.Unavailable
    }

internal fun trafficRate(first: Long, last: Long, elapsed: Long): Float? =
    if (first >= 0 && last >= first && elapsed > 0) (last - first) * 1000f / elapsed / 1024
    else null

internal class Device {
    var powerState by mutableStateOf(SampleState.Loading)
    var thermalState by mutableStateOf(SampleState.Loading)
    var memoryState by mutableStateOf(SampleState.Loading)
    var storageState by mutableStateOf(SampleState.Loading)
    var downloadState by mutableStateOf(SampleState.Loading)
    var uploadState by mutableStateOf(SampleState.Loading)

    var now by mutableLongStateOf(System.currentTimeMillis())
    var battery by mutableIntStateOf(-1)
    var memory by mutableIntStateOf(-1)
    var storage by mutableIntStateOf(-1)
    var temp by mutableStateOf<Float?>(null)
    var charging by mutableStateOf(false)
    var rx by mutableStateOf<Float?>(null)
    var tx by mutableStateOf<Float?>(null)
    var network by mutableStateOf("Unknown")
    var saver by mutableStateOf(false)
    var hot by mutableStateOf(false)
    var interactive by mutableStateOf(false)
    var animations by mutableStateOf(false)
    val constrained
        get() = hot || saver || battery in 0..20

    val uptime
        get() = SystemClock.elapsedRealtime() / 60000
}

internal fun percent(value: Int) = if (value in 0..100) "$value%" else "Unavailable"

internal fun speed(value: Float?) = value?.let { "${number(it)} KiB/s" } ?: "Unavailable"

private fun Context.connection(): String {
    val cm = getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Offline"
    return when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        else -> "Connected"
    }
}

@Composable
internal fun rememberDevice(
    visible: Boolean,
    page: String,
    eco: String,
    syn: SynapseState,
    motion: Boolean,
): Device {
    val ctx = LocalContext.current
    val d = remember { Device() }
    if (!visible) return d
    DisposableEffect(ctx) {
        val power = ctx.getSystemService(PowerManager::class.java)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        fun update() {
            d.interactive = power.isInteractive
            d.now = System.currentTimeMillis()
            d.saver = power.isPowerSaveMode
            d.animations = android.animation.ValueAnimator.areAnimatorsEnabled()
        }
        update()
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    update()
                    if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        d.charging =
                            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                (status == BatteryManager.BATTERY_STATUS_FULL &&
                                    intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) > 0)
                        d.temp =
                            intent
                                .getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                                .takeUnless { it == Int.MIN_VALUE }
                                ?.div(10f)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        d.battery = if (scale > 0 && level in 0..scale) level * 100 / scale else -1
                        d.powerState =
                            sampleState(
                                d.battery >= 0,
                                d.powerState,
                                intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true),
                            )
                        if (d.powerState == SampleState.Unsupported) d.battery = -1
                        d.thermalState =
                            sampleState(
                                d.temp != null,
                                d.thermalState,
                                d.powerState != SampleState.Unsupported,
                            )
                        if (d.thermalState == SampleState.Unsupported) d.temp = null
                    }
                }
            }
        val sticky =
            ctx.registerReceiver(
                receiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
                    addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                },
            )
        if (sticky == null) {
            d.powerState = sampleState(false, d.powerState)
            d.thermalState = sampleState(false, d.thermalState)
            d.battery = -1
            d.temp = null
            d.charging = false
        }
        val observer =
            object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    update()
                }
            }
        ctx.contentResolver.registerContentObserver(
            android.provider.Settings.Global.getUriFor(
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE
            ),
            false,
            observer,
        )
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    d.network = ctx.connection()
                }

                override fun onLost(network: Network) {
                    d.network = ctx.connection()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities,
                ) {
                    d.network = ctx.connection()
                }
            }
        d.network = ctx.connection()
        val registered =
            runCatching {
                    cm.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
                }
                .isSuccess
        onDispose {
            d.memoryState = sampleState(false, d.memoryState)
            d.storageState = sampleState(false, d.storageState)
            d.memory = -1
            d.storage = -1
            ctx.unregisterReceiver(receiver)
            ctx.contentResolver.unregisterContentObserver(observer)
            if (registered) cm.unregisterNetworkCallback(callback)
        }
    }
    if (Build.VERSION.SDK_INT >= 29)
        DisposableEffect(ctx) {
            val power = ctx.getSystemService(PowerManager::class.java)
            val monitor =
                PowerManager.OnThermalStatusChangedListener {
                    d.hot = it >= PowerManager.THERMAL_STATUS_MODERATE
                }
            power.addThermalStatusListener(monitor)
            onDispose { power.removeThermalStatusListener(monitor) }
        }
    if (!d.interactive) return d
    LaunchedEffect(Unit) {
        while (true) {
            d.now = System.currentTimeMillis()
            d.storage =
                runCatching {
                        val fs = StatFs(Environment.getDataDirectory().path)
                        require(fs.totalBytes > 0 && fs.availableBytes in 0..fs.totalBytes)
                        ((1 - fs.availableBytes.toDouble() / fs.totalBytes) * 100).toInt()
                    }
                    .getOrDefault(-1)
            d.storageState = sampleState(d.storage >= 0, d.storageState)
            delay(60000L - d.now % 60000L)
        }
    }
    LaunchedEffect(eco) {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        while (true) {
            val read = runCatching { am.getMemoryInfo(info) }.isSuccess
            d.memory =
                if (read && info.totalMem > 0 && info.availMem in 0..info.totalMem)
                    ((1 - info.availMem.toDouble() / info.totalMem) * 100).toInt()
                else -1
            d.memoryState = sampleState(d.memory >= 0, d.memoryState)
            delay(if (eco == "Ultra Saver") 60000L else 10000L)
        }
    }
    LaunchedEffect(
        d.battery,
        d.charging,
        d.network,
        d.now,
        syn.manual,
        syn.lowRule,
        syn.chargeRule,
        syn.nightRule,
    ) {
        syn.resolve(d.battery, d.charging, d.network)
    }
    val fast =
        eco != "Ultra Saver" &&
            !d.constrained &&
            (page == "system" ||
                motionAllowed(
                    visible,
                    page == "home",
                    motion,
                    d.animations,
                    d.constrained,
                    d.battery,
                    syn.profile,
                    eco,
                ))
    LaunchedEffect(fast, eco) {
        var rx = TrafficStats.getTotalRxBytes()
        var tx = TrafficStats.getTotalTxBytes()
        d.downloadState = if (rx < 0) SampleState.Unsupported else SampleState.Loading
        d.uploadState = if (tx < 0) SampleState.Unsupported else SampleState.Loading
        if (rx < 0 && tx < 0) return@LaunchedEffect
        val start = SystemClock.elapsedRealtime()
        var time = start
        try {
            while (true) {
                delay(if (fast || time == start) 2000L else 60000L)
                val now = SystemClock.elapsedRealtime()
                val r = TrafficStats.getTotalRxBytes()
                val t = TrafficStats.getTotalTxBytes()
                d.rx = trafficRate(rx, r, now - time)
                d.tx = trafficRate(tx, t, now - time)
                d.downloadState = sampleState(d.rx != null, d.downloadState, r >= 0)
                d.uploadState = sampleState(d.tx != null, d.uploadState, t >= 0)
                time = now
                rx = r
                tx = t
            }
        } finally {
            d.rx = null
            d.tx = null
        }
    }
    LaunchedEffect(Unit) {
        delay(2200)
        while (true) {
            syn.sample(d)
            delay(60000)
        }
    }
    return d
}
