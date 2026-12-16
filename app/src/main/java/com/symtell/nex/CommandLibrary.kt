package com.symtell.nex

import android.content.*
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray

private val routes =
    mapOf(
        "Launcher settings" to "settings",
        "Weather location" to "sources",
        "Weather forecast" to "feeds",
        "Agenda calendar" to "agenda",
        "PULSE notifications" to "comms",
        "Battery ECO" to "eco",
        "Telemetry history" to "telemetry",
        "Diagnostics" to "diagnostics",
        "Device Core" to "system",
        "NEXUS" to "nexus",
        "SYNAPSE profiles" to "synapse",
        "Local terminal" to "terminal",
    )
private val systemRoutes =
    mapOf(
        "WiFi networks" to Settings.ACTION_WIFI_SETTINGS,
        "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
        "Display brightness" to Settings.ACTION_DISPLAY_SETTINGS,
        "Sound volume" to Settings.ACTION_SOUND_SETTINGS,
        "Applications" to Settings.ACTION_APPLICATION_SETTINGS,
        "Default launcher" to Settings.ACTION_HOME_SETTINGS,
        "Battery saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
        "Android settings" to Settings.ACTION_SETTINGS,
    )

private fun Context.tryOpen(intent: Intent) {
    runCatching { startActivity(intent) }
        .onFailure {
            Toast.makeText(this, "Action unavailable on this device", Toast.LENGTH_SHORT).show()
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryTile(
    app: LibraryApp,
    layout: String,
    hidden: Boolean,
    launch: () -> Unit,
    manage: () -> Unit,
) {
    val row = layout == "List"
    val compact = layout == "Compact"
    val label = if (hidden) "Hidden · " + app.label else app.label
    val target =
        Modifier.fillMaxWidth()
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Launch",
                onLongClickLabel = "Manage application",
                onLongClick = manage,
                onClick = launch,
            )
            .padding(vertical = LibraryStyle.gap, horizontal = 2.dp)
    val icon = Modifier.size(if (compact) LibraryStyle.compactIcon else LibraryStyle.iconSize)
    if (row)
        Row(
            target,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryIcon(app, icon)
            Column(Modifier.weight(1f)) {
                Text(label, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(
                    app.pkg,
                    color = Mist,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    else
        Column(
            target,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LibraryIcon(app, icon)
            Text(
                label,
                fontSize = if (compact) 12.sp else 14.sp,
                lineHeight = if (compact) 16.sp else 18.sp,
                color = if (hidden) Amber else Ice,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
}

@Composable
internal fun ManageApp(
    app: LibraryApp,
    store: LibraryStore,
    quick: List<LibraryApp>,
    launch: () -> Unit,
    refresh: () -> Unit,
    close: () -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = store.index
    val id = app.id
    val uri = Uri.fromParts("package", app.pkg, null)
    val hidden = prefs.getBoolean("hidden:" + id, false)
    val home = store.home.getString("pins", "").orEmpty().split('|').filter { it.isNotBlank() }
    val pinned = id in store.pins
    var advanced by remember { mutableStateOf(false) }
    NexActionSheet(app.label, close, app) {
        if (advanced) {
            BackHandler { advanced = false }
            NexMenuAction("Application actions", Glyph.Left, compact = true) { advanced = false }
            Caption(app.pkg, modifier = Modifier.padding(horizontal = MenuStyle.gap))
            var alias by remember { mutableStateOf(prefs.getString("alias:" + id, "").orEmpty()) }
            OutlinedTextField(
                alias,
                { alias = it.take(60) },
                label = { Text("Search alias") },
                singleLine = true,
            )
            NexMenuAction("Save alias", Glyph.Save) {
                prefs.edit().putString("alias:" + id, alias.trim()).apply()
                close()
            }
            Section("Search classification")
            val key = "cat:" + app.pkg
            val custom = remember {
                runCatching {
                        val json = JSONArray(prefs.getString("categories", "[]"))
                        List(json.length()) { json.getString(it) }
                    }
                    .getOrDefault(emptyList())
            }
            val current = prefs.getString(key, null)
            var category by remember { mutableStateOf("") }
            OutlinedTextField(
                category,
                { category = it.take(60) },
                label = { Text("Custom term") },
                singleLine = true,
            )
            NexMenuAction("Add and assign", Glyph.Add, enabled = category.isNotBlank()) {
                val term = category.trim()
                prefs
                    .edit()
                    .putString("categories", JSONArray((custom + term).distinct()).toString())
                    .putString(key, term)
                    .apply()
                close()
            }
            (listOf("Automatic") + custom + baseCategories).distinct().forEach { term ->
                NexSelectionMenu(term, (current ?: "Automatic") == term, Modifier.fillMaxWidth()) {
                    prefs.edit().putString(key, term.takeUnless { it == "Automatic" }).apply()
                    close()
                }
            }
        } else {
            NexMenuAction("Launch", Glyph.Launch) {
                close()
                launch()
            }
            NexMenuAction(
                if (pinned) "Unpin from Quick Access" else "Pin to Quick Access",
                if (pinned) Glyph.Unpin else Glyph.Pin,
            ) {
                store.pins = if (pinned) store.pins - id else store.pins + id
                close()
            }
            if (pinned)
                NexReorderControl("Quick Access", quick, id) { delta ->
                    store.move(id, delta, quick.map { it.id }.toSet())
                    refresh()
                }
            NexMenuAction(
                if (id in home) "Remove from HOME QUICKLINK" else "Add to HOME QUICKLINK",
                if (id in home) Glyph.Remove else Glyph.Add,
            ) {
                store.home
                    .edit()
                    .putString("pins", (if (id in home) home - id else home + id).joinToString("|"))
                    .apply()
                close()
            }
            MenuDivider()
            NexMenuAction(
                if (hidden) "Unhide application" else "Hide application",
                if (hidden) Glyph.Show else Glyph.Hide,
            ) {
                prefs.edit().putBoolean("hidden:" + id, !hidden).apply()
                close()
            }
            NexMenuAction("Application information", Glyph.Info) {
                close()
                ctx.tryOpen(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            }
            NexMenuAction("Advanced", Glyph.Settings) { advanced = true }
            val uninstall = Intent(Intent.ACTION_DELETE, uri)
            val removable =
                remember(app) {
                    runCatching {
                            ctx.packageManager.getApplicationInfo(app.pkg, 0).flags and
                                ApplicationInfo.FLAG_SYSTEM == 0
                        }
                        .getOrDefault(false)
                }
            if (removable) {
                MenuDivider()
                NexMenuAction(
                    "Uninstall",
                    Glyph.Trash,
                    danger = true,
                    detail = "Android confirmation required",
                ) {
                    close()
                    ctx.tryOpen(uninstall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommandLibrary(
    store: LibraryStore,
    inventory: List<LibraryApp>?,
    query: String,
    update: (String) -> Unit,
    autoFocus: Boolean,
    focused: () -> Unit,
    open: (String) -> Unit,
    launch: (LibraryApp) -> Unit,
    privacy: Boolean,
    state: LazyGridState,
) {
    val ctx = LocalContext.current
    val prefs = store.index
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    val searching = editing || query.isNotBlank()
    val results = rememberLazyGridState()
    var options by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(inventory) { if (inventory?.none { it.id == menu } == true) menu = null }
    var revision by remember { mutableIntStateOf(0) }
    var discover by remember(privacy) { mutableStateOf(false) }
    var quickEnabled by remember { mutableStateOf(prefs.getBoolean("quick_enabled", true)) }
    var adaptive by remember { mutableStateOf(store.tracking) }
    var order by remember { mutableStateOf(store.order()) }
    var layout by remember {
        mutableStateOf(
            prefs
                .getString("layout", if (prefs.getBoolean("grid", true)) "Comfortable" else "List")
                .orEmpty()
        )
    }
    // Take a session snapshot. Returning from a launch must not move the user's target.
    var usage by
        remember(privacy, adaptive) {
            mutableStateOf(if (adaptive && !privacy) store.history() else emptyMap())
        }
    val now = remember { System.currentTimeMillis() }
    val hidden = remember(revision) { store.hidden() }
    val aliases = remember(revision) { store.aliases() }
    var pins by remember(revision) { mutableStateOf(store.pins) }
    val view =
        remember(inventory, hidden, discover, pins, usage, order) {
            libraryView(inventory.orEmpty(), hidden, discover, pins, usage, order, now)
        }
    var semantics by remember(inventory, revision) { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(inventory, revision) {
        if (inventory != null)
            semantics =
                withContext(Dispatchers.Default) {
                    val database = IndexDatabase.packages(ctx)
                    inventory.associate {
                        it.id to
                            folded(
                                prefs.getString("cat:" + it.pkg, null)
                                    ?: IndexRules.classify(it.pkg, it.label, it.category, database)
                                        .category
                            )
                    }
                }
    }
    val matches =
        remember(query, view.all, aliases, semantics) {
            searchApps(view.all, query, aliases, semantics)
        }
    // Keep the visible list anchored while package or semantic updates arrive mid-fling.
    val scrolling = if (searching) results else state
    var settled by
        remember(inventory == null, query, hidden, discover, order, pins, adaptive, usage) {
            mutableStateOf(view to matches)
        }
    LaunchedEffect(scrolling, view, matches) {
        snapshotFlow { scrolling.isScrollInProgress }.first { !it }
        settled = view to matches
    }
    val (shown, display) = settled
    val android = remember {
        systemRoutes.filterValues { Intent(it).resolveActivity(ctx.packageManager) != null }
    }
    val targets =
        remember(query) {
            if (query.isBlank()) emptyMap()
            else (routes + android).filterKeys { it.contains(query.trim(), true) }
        }
    fun clear() {
        keyboard?.hide()
        focus.clearFocus()
        update("")
    }
    BackHandler(searching) { clear() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            requester.requestFocus()
            keyboard?.show()
            focused()
        }
    }
    LaunchedEffect(query) { if (searching) results.scrollToItem(0) }
    val density = LocalDensity.current
    val short =
        WindowInsets.ime.getBottom(density) > 0 || LocalConfiguration.current.screenHeightDp < 420
    val showQuick = quickEnabled && !searching
    val showAdaptive = adaptive && !privacy && !searching
    val canJump = order == LibraryOrder.Alphabetical && shown.all.size >= 60 && !searching
    Column(Modifier.fillMaxSize()) {
        if (!short)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "INDEX",
                    Modifier.weight(1f).semantics { heading() },
                    fontFamily = Display,
                    fontSize = 22.sp,
                )
                TextButton(onClick = { options = true }) {
                    Text(if (canJump) "A–Z  /  Options" else "Options")
                }
            }
        Row(
            Modifier.fillMaxWidth()
                .background(LibraryStyle.field)
                .heightIn(min = 48.dp)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                query,
                update,
                Modifier.weight(1f)
                    .focusRequester(requester)
                    .onFocusChanged { editing = it.isFocused }
                    .semantics { contentDescription = "Search apps and settings" }
                    .padding(vertical = 10.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ice),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Cyan),
                keyboardOptions =
                    KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions =
                    KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            focus.clearFocus()
                        }
                    ),
                decorationBox = { input ->
                    Box {
                        if (query.isEmpty())
                            Text(
                                "Search apps and settings",
                                color = Mist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        input()
                    }
                },
            )
            if (searching) TextButton(onClick = ::clear) { Text("Clear") }
            else if (short) TextButton(onClick = { options = true }) { Text("Options") }
        }
        val cell =
            if (layout == "List") GridCells.Fixed(1)
            else
                GridCells.Adaptive(
                    (if (layout == "Compact") 69 else 84).dp * density.fontScale.coerceIn(1f, 1.6f)
                )
        val loadingState = rememberLazyGridState()
        LazyVerticalGrid(
            columns = cell,
            state = if (inventory == null) loadingState else if (searching) results else state,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 18.dp),
        ) {
            fun banner(
                key: String,
                label: String,
                detail: String = "",
                suggestion: Boolean = false,
            ) {
                item(key, span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
                    Column(Modifier.padding(top = 16.dp, bottom = 6.dp).semantics { heading() }) {
                        Section(
                            label,
                            if (suggestion) LibraryStyle.suggestion else LibraryStyle.heading,
                        )
                        if (detail.isNotEmpty()) Caption(detail)
                    }
                }
            }
            fun tiles(group: String, list: List<LibraryApp>) {
                items(list, key = { group + it.id }, contentType = { "app" }) { app ->
                    LibraryTile(app, layout, app.id in hidden, { launch(app) }, { menu = app.id })
                }
            }
            if (inventory == null) banner("loading", "Loading applications")
            else {
                if (showQuick) {
                    banner(
                        "quick",
                        "Quick Access",
                        if (shown.quick.isEmpty()) "Hold an app to pin it here." else "",
                    )
                    tiles("pin/", shown.quick)
                }
                if (showAdaptive) {
                    banner(
                        "suggest",
                        "Suggested",
                        if (shown.suggested.isEmpty()) "Based on apps opened through NEX//OS."
                        else "",
                        true,
                    )
                    tiles("suggested/", shown.suggested)
                }
                if (!short || !searching || display.isEmpty())
                    banner(
                        "title",
                        when {
                            display.isEmpty() && targets.isEmpty() ->
                                if (query.isBlank()) "No visible applications" else "No results"
                            searching -> "Applications · " + display.size
                            else -> "Library · " + display.size
                        },
                        if (discover) "Hidden applications included"
                        else if (searching) "" else order.title,
                    )
                tiles("app/", display)
            }
            if (targets.isNotEmpty()) banner("dest", "Destinations")
            targets.forEach { (label, dest) ->
                item("target/" + dest, span = { GridItemSpan(maxLineSpan) }) {
                    LinkRow(label, if (label in routes) "NEX//OS" else "Android") {
                        if (label in routes) open(dest) else ctx.tryOpen(Intent(dest))
                    }
                }
            }
        }
    }
    inventory
        ?.firstOrNull { it.id == menu }
        ?.let { app ->
            ManageApp(app, store, shown.quick, { launch(app) }, { pins = store.pins }) {
                menu = null
                revision++
            }
        }
    if (options)
        NexActionSheet("INDEX options", { options = false }) {
            if (canJump) {
                Section("Jump to letter")
                FlowRow {
                    val first =
                        libraryStart(
                            showQuick,
                            shown.quick.size,
                            showAdaptive,
                            shown.suggested.size,
                        )
                    val letters = shown.all.map { it.name.take(1).uppercase().ifBlank { "#" } }
                    letters.distinct().forEach { letter ->
                        TextButton(
                            onClick = {
                                options = false
                                scope.launch { state.scrollToItem(first + letters.indexOf(letter)) }
                            },
                            modifier =
                                Modifier.sizeIn(
                                        minWidth = MenuStyle.target,
                                        minHeight = MenuStyle.target,
                                    )
                                    .semantics { contentDescription = "Jump to $letter" },
                            contentPadding = PaddingValues(6.dp),
                        ) {
                            Text(letter, color = MenuStyle.accent, fontFamily = MenuStyle.meta)
                        }
                    }
                }
            }
            Section("Library order")
            LibraryOrder.entries.forEach { sort ->
                NexSelectionMenu(sort.title, sort == order, Modifier.fillMaxWidth()) {
                    order = sort
                    prefs.edit().putString("sort", sort.name).apply()
                    scope.launch { state.requestScrollToItem(0) }
                }
            }
            NexSwitch("Quick Access", quickEnabled) {
                quickEnabled = it
                prefs.edit().putBoolean("quick_enabled", it).apply()
            }
            NexSwitch("Adaptive suggestions", adaptive) {
                adaptive = it
                prefs.edit().putBoolean("adaptive", it).apply()
            }
            Caption(
                if (privacy) "Usage paused in Privacy profile."
                else
                    "Uses only launches from NEX//OS on this device. Frequency and recency sorts need launch history."
            )
            var confirm by remember { mutableStateOf(false) }
            NexMenuAction("Clear launch history", Glyph.Trash, danger = true) { confirm = true }
            if (confirm)
                NexConfirmationDialog(
                    "Clear history?",
                    "Removes all local launch counts and times. Pins are kept.",
                    "Clear",
                    { confirm = false },
                ) {
                    store.clear()
                    usage = emptyMap()
                    confirm = false
                }
            if (!privacy) NexSwitch("Show hidden this visit", discover) { discover = it }
            Section("Layout")
            listOf("Compact", "Comfortable", "List").forEach { item ->
                NexSelectionMenu(item, layout == item, Modifier.fillMaxWidth()) {
                    layout = item
                    prefs.edit().putString("layout", item).apply()
                }
            }
        }
}

internal fun libraryStart(quick: Boolean, pins: Int, adaptive: Boolean, suggestions: Int) =
    1 + (if (quick) 1 + pins else 0) + (if (adaptive) 1 + suggestions else 0)
