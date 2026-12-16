package com.symtell.nex

import android.content.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val accents = Regex("\\p{M}+")

internal fun folded(text: String) =
    Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accents, "")

internal data class LibraryApp(
    val id: String,
    val label: String,
    val installed: Long = 0L,
    val aliases: List<String> = emptyList(),
    val category: Int = -1,
    val updated: Long = 0L,
    val iconResource: Int = 0,
) {
    val pkg = id.substringBefore('/')
    val name = folded(label)
    val terms = aliases.map(::folded)
    val intent
        get() =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(requireNotNull(ComponentName.unflattenFromString(id)))
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
}

internal enum class LibraryOrder(val title: String) {
    Alphabetical("Alphabetical"),
    Frequent("Frequently used"),
    Recent("Recently used"),
    Installed("Recently installed"),
}

internal data class LaunchStats(val count: Int, val last: Long) {
    // Frequency grows logarithmically and fades with a seven-day half-life.
    fun score(now: Long): Double {
        val days = (now - last).coerceAtLeast(0L) / 86400000.0
        return ln(1.0 + count) * 0.5.pow(days / 7.0) + 2.0 * 0.5.pow(days)
    }
}

internal val byName = compareBy<LibraryApp>({ it.name }, { it.label }, { it.id })

internal data class LibraryView(
    val all: List<LibraryApp>,
    val quick: List<LibraryApp>,
    val suggested: List<LibraryApp>,
)

internal fun libraryView(
    inventory: List<LibraryApp>,
    hidden: Set<String>,
    discover: Boolean,
    pins: List<String>,
    usage: Map<String, LaunchStats>,
    order: LibraryOrder,
    now: Long,
): LibraryView {
    val visible = inventory.distinctBy { it.id }.filterNot { it.id in hidden }
    val byId = visible.associateBy { it.id }
    val comparator =
        when (order) {
            LibraryOrder.Alphabetical -> byName
            LibraryOrder.Installed -> compareByDescending<LibraryApp> { it.installed }.then(byName)
            LibraryOrder.Frequent ->
                compareByDescending<LibraryApp> { usage[it.id]?.count ?: 0 }.then(byName)
            LibraryOrder.Recent ->
                compareByDescending<LibraryApp> { usage[it.id]?.last ?: 0L }.then(byName)
        }
    val all = (if (discover) inventory.distinctBy { it.id } else visible).sortedWith(comparator)
    val suggested =
        visible
            .filter { it.id !in pins && it.id in usage }
            .sortedWith(
                compareByDescending<LibraryApp> { usage.getValue(it.id).score(now) }.then(byName)
            )
            .take(4)
    return LibraryView(all, pins.distinct().mapNotNull { byId[it] }, suggested)
}

internal fun searchApps(
    apps: List<LibraryApp>,
    text: String,
    aliases: Map<String, String>,
    semantic: Map<String, String>,
): List<LibraryApp> {
    val q = folded(text)
    if (q.isBlank()) return apps
    return apps
        .mapNotNull { app ->
            val names = app.terms + aliases[app.id].orEmpty()
            val rank =
                when {
                    app.name == q -> 0
                    app.name.startsWith(q) -> 1
                    q in names -> 2
                    names.any { it.startsWith(q) } -> 3
                    q in app.name -> 4
                    names.any { q in it } -> 5
                    app.pkg.contains(q, true) -> 6
                    q.length >= 3 && semantic[app.id]?.contains(q, true) == true -> 7
                    else -> return@mapNotNull null
                }
            rank to app
        }
        .sortedWith(
            compareBy<Pair<Int, LibraryApp>> { it.first }
                .thenComparator { a, b -> byName.compare(a.second, b.second) }
        )
        .map { it.second }
}

internal class LibraryStore(ctx: Context) {
    val index = ctx.getSharedPreferences("index", 0)
    val home = ctx.getSharedPreferences("quicklink", 0)
    private val usage = ctx.getSharedPreferences("library_usage", 0)
    val tracking
        get() = index.getBoolean("adaptive", false)

    var pins: List<String>
        get() =
            index
                .getString("quick_access", "")
                .orEmpty()
                .split('|')
                .filter { it.isNotBlank() }
                .distinct()
        set(value) {
            index.edit().putString("quick_access", value.distinct().joinToString("|")).apply()
        }

    fun move(id: String, delta: Int, available: Set<String>) {
        // Only swap visible slots. An uninstalled component can reclaim its saved slot.
        val list = pins.toMutableList()
        val shown = list.filter { it in available }
        val at = shown.indexOf(id)
        if (at < 0) return
        val other = shown.getOrNull(at + delta) ?: return
        java.util.Collections.swap(list, list.indexOf(id), list.indexOf(other))
        pins = list
    }

    fun hidden() =
        index.all
            .filter { it.key.startsWith("hidden:") && it.value == true }
            .keys
            .map { it.removePrefix("hidden:") }
            .toSet()

    fun aliases() =
        index.all
            .filterKeys { it.startsWith("alias:") }
            .mapKeys { it.key.removePrefix("alias:") }
            .mapValues { folded(it.value.toString()) }

    fun history(): Map<String, LaunchStats> =
        usage.all
            .mapNotNull { (id, raw) ->
                val parts = (raw as? String)?.split('|') ?: return@mapNotNull null
                val count = parts.firstOrNull()?.toIntOrNull() ?: return@mapNotNull null
                val last = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                if (count > 0 && last > 0) id to LaunchStats(count, last) else null
            }
            .toMap()

    fun record(id: String, now: Long = System.currentTimeMillis()) {
        if (!tracking || index.getBoolean("hidden:$id", false)) return
        val count = usage.getString(id, null)?.substringBefore('|')?.toIntOrNull() ?: 0
        usage.edit().putString(id, "${count.coerceIn(0,Int.MAX_VALUE-1)+1}|$now").apply()
    }

    fun clear() {
        usage.edit().clear().apply()
    }

    fun order() =
        LibraryOrder.entries.firstOrNull { it.name == index.getString("sort", null) }
            ?: LibraryOrder.Alphabetical
}

internal suspend fun loadLibrary(ctx: Context) =
    withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val packages = mutableMapOf<String, Pair<Long, Long>>()
        pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                0,
            )
            .mapNotNull { result ->
                val a = result.activityInfo ?: return@mapNotNull null
                if (a.packageName == ctx.packageName || !a.exported) return@mapNotNull null
                val id = ComponentName(a.packageName, a.name).flattenToString()
                val (installed, updated) =
                    packages.getOrPut(a.packageName) {
                        runCatching {
                                pm.getPackageInfo(a.packageName, 0).let {
                                    it.firstInstallTime to it.lastUpdateTime
                                }
                            }
                            .getOrDefault(0L to 0L)
                    }
                val label =
                    runCatching { result.loadLabel(pm).toString() }.getOrDefault(a.packageName)
                val aliases =
                    runCatching {
                            listOf(
                                    a.loadLabel(pm).toString(),
                                    a.applicationInfo.loadLabel(pm).toString(),
                                    a.targetActivity?.substringAfterLast('.').orEmpty(),
                                )
                                .distinct()
                                .filter { it != label && it.isNotBlank() }
                        }
                        .getOrDefault(emptyList())
                LibraryApp(
                    id,
                    label,
                    installed,
                    aliases,
                    a.applicationInfo.category,
                    updated,
                    a.iconResource,
                )
            }
            .distinctBy { it.id }
            .sortedWith(byName)
    }

@Composable
internal fun rememberLibrary(visible: Boolean): List<LibraryApp>? {
    val ctx = LocalContext.current.applicationContext
    var inventory by remember { mutableStateOf<List<LibraryApp>?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    if (visible) {
        DisposableEffect(ctx) {
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) {
                        revision++
                    }
                }
            ctx.registerReceiver(
                receiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_ADDED)
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_CHANGED)
                    addAction(Intent.ACTION_PACKAGE_REPLACED)
                    addDataScheme("package")
                },
            )
            onDispose { ctx.unregisterReceiver(receiver) }
        }
        LaunchedEffect(revision) { inventory = loadLibrary(ctx) }
    }
    return inventory
}

// Preserve adaptive foreground/background composition. Never request the monochrome layer.
internal fun nativeBitmap(icon: Drawable, pixels: Int): Bitmap {
    val copy = icon.constantState?.newDrawable()?.mutate() ?: icon
    val old = copy.copyBounds()
    val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
    try {
        copy.setBounds(0, 0, pixels, pixels)
        copy.draw(Canvas(bitmap))
    } finally {
        copy.bounds = old
    }
    return bitmap
}

private val icons =
    object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

@Composable
internal fun LibraryIcon(app: LibraryApp, modifier: Modifier) {
    val ctx = LocalContext.current
    val px =
        with(LocalDensity.current) {
            (LibraryStyle.iconSize.toPx() * 1.2f).toInt().coerceIn(72, 192)
        }
    val key = "${app.id}:${app.iconResource}:${app.updated}:$px"
    var icon by remember(key) { mutableStateOf(icons.get(key)) }
    LaunchedEffect(key) {
        if (icon == null)
            icon =
                withContext(Dispatchers.IO) {
                    val pm = ctx.packageManager
                    runCatching {
                            val native =
                                runCatching {
                                        pm.getResourcesForApplication(app.pkg)
                                            .getDrawableForDensity(
                                                app.iconResource,
                                                ctx.resources.displayMetrics.densityDpi,
                                                null,
                                            )
                                    }
                                    .getOrNull()
                                    ?: pm.getActivityInfo(app.intent.component!!, 0)
                                        .loadUnbadgedIcon(pm)
                            nativeBitmap(native, px).also { icons.put(key, it) }
                        }
                        .getOrElse { nativeBitmap(pm.defaultActivityIcon, px) }
                }
    }
    Box(modifier) {
        icon?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                colorFilter = null,
            )
        }
    }
}
