package com.symtell.nex

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlin.math.*

internal object MenuStyle {
    val top = Color(0xFF10263F)
    val base = Color(0xFF060F20)
    val scrim = Ink.copy(.65f)
    val accent = Cyan
    val text = Ice
    val secondary = Mist
    val danger = Color(0xFFF19B9E)
    val edge = Brush.linearGradient(listOf(accent.copy(.42f), Line, Violet.copy(.26f)))
    val surface = Brush.verticalGradient(listOf(top, base))
    val shape = RoundedCornerShape(16.dp)
    val control = RoundedCornerShape(9.dp)
    val title = Display
    val label = Body
    val meta = Mono
    val gap = 12.dp
    val target = 48.dp
    val border = 1.dp
    val rule = Line
    val muted = .48f
    val inset = 14.dp
    const val enter = 145
    const val exit = 95
}

internal val LocalMenuMotion = compositionLocalOf { false }

internal fun menuMotion(eligible: Boolean, eco: String) =
    eligible && (eco == "Performance" || eco == "Adaptive")

internal enum class Glyph {
    Launch,
    Pin,
    Unpin,
    Add,
    Remove,
    Hide,
    Show,
    Info,
    Settings,
    Trash,
    Close,
    Left,
    Right,
    Check,
    Stop,
    Reply,
    More,
    Less,
    Location,
    Refresh,
    Save,
    Search,
    Calendar,
    Shield,
    Terminal,
}

// Shared line weight, optical box and rounded joins across launcher-owned actions.
@Composable
private fun Mark(icon: Glyph, tint: Color) {
    Canvas(Modifier.size(21.dp)) {
        val stroke = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            fun line(vararg xy: Int) {
                val path = Path()
                path.moveTo(xy[0].toFloat(), xy[1].toFloat())
                for (i in 2 until xy.size step 2) path.lineTo(xy[i].toFloat(), xy[i + 1].toFloat())
                drawPath(path, tint, style = stroke)
            }
            fun ring(radius: Float, x: Float = 12f, y: Float = 12f) =
                drawCircle(tint, radius, Offset(x, y), style = stroke)
            when (icon) {
                Glyph.Launch -> {
                    line(10, 4, 4, 4, 4, 20, 20, 20, 20, 14)
                    line(10, 14, 20, 4, 13, 4)
                    line(20, 4, 20, 11)
                }
                Glyph.Pin,
                Glyph.Unpin -> {
                    line(8, 4, 16, 4, 15, 10, 19, 14, 5, 14, 9, 10, 8, 4)
                    line(12, 14, 12, 21)
                    if (icon == Glyph.Unpin) line(3, 3, 21, 21)
                }
                Glyph.Add,
                Glyph.Remove -> {
                    ring(9f)
                    line(8, 12, 16, 12)
                    if (icon == Glyph.Add) line(12, 8, 12, 16)
                }
                Glyph.Hide,
                Glyph.Show -> {
                    drawOval(
                        tint,
                        Offset(2f, 6f),
                        androidx.compose.ui.geometry.Size(20f, 12f),
                        style = stroke,
                    )
                    ring(3f)
                    if (icon == Glyph.Hide) line(3, 3, 21, 21)
                }
                Glyph.Info -> {
                    ring(9f)
                    line(12, 11, 12, 16)
                    drawCircle(tint, 1.1f, Offset(12f, 7.7f))
                }
                Glyph.Settings -> {
                    line(3, 7, 7, 7)
                    line(13, 7, 21, 7)
                    ring(2.6f, 10f, 7f)
                    line(3, 17, 12, 17)
                    line(18, 17, 21, 17)
                    ring(2.6f, 15f, 17f)
                }
                Glyph.Trash -> {
                    line(4, 6, 20, 6)
                    line(9, 6, 9, 3, 15, 3, 15, 6)
                    line(6, 6, 7, 21, 17, 21, 18, 6)
                    line(10, 10, 10, 17)
                    line(14, 10, 14, 17)
                }
                Glyph.Close -> {
                    line(6, 6, 18, 18)
                    line(6, 18, 18, 6)
                }
                Glyph.Left -> line(15, 5, 8, 12, 15, 19)
                Glyph.Right -> line(9, 5, 16, 12, 9, 19)
                Glyph.Check,
                Glyph.Save -> line(4, 12, 10, 18, 20, 6)
                Glyph.Stop -> {
                    ring(9f)
                    drawRect(tint, Offset(9f, 9f), androidx.compose.ui.geometry.Size(6f, 6f))
                }
                Glyph.Reply -> {
                    line(10, 5, 3, 12, 10, 19)
                    line(3, 12, 17, 12, 21, 16, 21, 19)
                }
                Glyph.More -> line(5, 9, 12, 16, 19, 9)
                Glyph.Less -> line(5, 15, 12, 8, 19, 15)
                Glyph.Location -> {
                    ring(7f)
                    ring(2f)
                    line(12, 2, 12, 5)
                    line(12, 19, 12, 22)
                    line(2, 12, 5, 12)
                    line(19, 12, 22, 12)
                }
                Glyph.Refresh -> {
                    drawArc(
                        tint,
                        -48f,
                        306f,
                        false,
                        Offset(4f, 4f),
                        androidx.compose.ui.geometry.Size(16f, 16f),
                        style = stroke,
                    )
                    line(13, 7, 18, 7, 18, 2)
                }
                Glyph.Search -> {
                    ring(7f, 10f, 10f)
                    line(15, 15, 21, 21)
                }
                Glyph.Calendar -> {
                    line(4, 5, 20, 5, 20, 20, 4, 20, 4, 5)
                    line(4, 10, 20, 10)
                    line(8, 3, 8, 7)
                    line(16, 3, 16, 7)
                }
                Glyph.Shield -> line(12, 2, 4, 5, 5, 15, 12, 22, 19, 15, 20, 5, 12, 2)
                Glyph.Terminal -> {
                    line(4, 6, 10, 12, 4, 18)
                    line(12, 18, 20, 18)
                }
            }
        }
    }
}

@Composable
internal fun NexMenuAction(
    label: String,
    icon: Glyph,
    enabled: Boolean = true,
    danger: Boolean = false,
    compact: Boolean = false,
    detail: String = "",
    action: () -> Unit,
) {
    val color =
        when {
            !enabled -> MenuStyle.secondary.copy(MenuStyle.muted)
            danger -> MenuStyle.danger
            else -> MenuStyle.accent
        }
    Row(
        (if (compact) Modifier else Modifier.fillMaxWidth())
            .clip(MenuStyle.control)
            .clickable(enabled = enabled, role = Role.Button, onClick = action)
            .heightIn(min = MenuStyle.target)
            .padding(horizontal = if (compact) 8.dp else MenuStyle.gap, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else MenuStyle.gap),
    ) {
        Mark(icon, color)
        Column(if (compact) Modifier else Modifier.weight(1f)) {
            Text(
                label,
                color = if (compact || danger || !enabled) color else MenuStyle.text,
                fontFamily = MenuStyle.label,
                style =
                    if (compact) MaterialTheme.typography.labelLarge
                    else MaterialTheme.typography.bodyLarge,
            )
            if (detail.isNotEmpty()) Caption(detail, MenuStyle.secondary)
        }
    }
}

@Composable
internal fun NexSelectionMenu(
    label: String,
    chosen: Boolean,
    modifier: Modifier,
    detail: String = "",
    tint: Color = MenuStyle.accent,
    select: () -> Unit,
) {
    Row(
        modifier
            .clip(MenuStyle.control)
            .background(if (chosen) tint.copy(.11f) else Color.Transparent)
            .selectable(chosen, role = Role.RadioButton, onClick = select)
            .heightIn(min = MenuStyle.target)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (chosen) Mark(Glyph.Check, tint)
        else
            Canvas(Modifier.size(21.dp)) {
                drawCircle(MenuStyle.secondary.copy(.66f), 7.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = if (chosen) tint else MenuStyle.text,
                fontFamily = MenuStyle.label,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (detail.isNotBlank()) Caption(detail)
        }
    }
}

@Composable
internal fun MenuDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), color = MenuStyle.rule)
}

@Composable
private fun IconControl(label: String, icon: Glyph, enabled: Boolean = true, action: () -> Unit) {
    Box(
        Modifier.size(MenuStyle.target)
            .clip(MenuStyle.control)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = action),
        contentAlignment = Alignment.Center,
    ) {
        Mark(icon, if (enabled) MenuStyle.accent else MenuStyle.secondary.copy(.32f))
    }
}

@Composable
private fun NexAppHeader(title: String, app: LibraryApp?, close: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MenuStyle.gap),
    ) {
        if (app != null) LibraryIcon(app, Modifier.size(40.dp))
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            fontFamily = MenuStyle.title,
            color = MenuStyle.text,
            fontSize = 19.sp,
            lineHeight = 24.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        IconControl("Close menu", Glyph.Close, action = close)
    }
}

internal enum class MenuPlacement {
    Context,
    Sheet,
    Dialog,
}

internal fun menuOffset(
    area: IntSize,
    panel: IntSize,
    anchor: IntRect?,
    gap: Int,
    placement: MenuPlacement,
): IntOffset {
    val bottom = (area.height - panel.height).coerceAtLeast(0)
    val right = (area.width - panel.width).coerceAtLeast(0)
    if (placement == MenuPlacement.Dialog) return IntOffset(right / 2, bottom / 2)
    if (placement == MenuPlacement.Context && anchor != null) {
        val above = anchor.top - panel.height - gap
        val below = anchor.bottom + gap
        val y =
            when {
                above in 0..bottom -> above
                below in 0..bottom -> below
                else -> bottom
            }
        return IntOffset((anchor.center.x - panel.width / 2).coerceIn(0, right), y)
    }
    return IntOffset(right / 2, bottom)
}

@Composable
private fun NexDialog(
    title: String,
    placement: MenuPlacement,
    close: () -> Unit,
    app: LibraryApp? = null,
    anchor: IntRect? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var closing by remember { mutableStateOf(false) }
    val motion = LocalMenuMotion.current
    val alpha = remember { Animatable(if (motion) 0f else 1f) }
    val latest by rememberUpdatedState(close)
    LaunchedEffect(closing, motion) {
        val end = if (closing) 0f else 1f
        if (motion) alpha.animateTo(end, tween(if (closing) MenuStyle.exit else MenuStyle.enter))
        else alpha.snapTo(end)
        if (closing) latest()
    }
    val dismiss = { closing = true }
    Dialog(
        onDismissRequest = dismiss,
        properties =
            DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            onDispose {}
        }
        Box(
            Modifier.fillMaxSize().pointerInput(closing) {
                if (closing)
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                            it.consume()
                        }
                    }
            }
        ) {
            MenuLayer(title, placement, dismiss, app, anchor, scroll, { alpha.value }, content)
        }
    }
}

@Composable
private fun MenuLayer(
    title: String,
    placement: MenuPlacement,
    close: () -> Unit,
    app: LibraryApp? = null,
    anchor: IntRect? = null,
    scroll: Boolean = true,
    progress: () -> Float = { 1f },
    content: @Composable ColumnScope.() -> Unit,
) {
    val insets = WindowInsets.safeDrawing
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val margin = with(density) { MenuStyle.inset.roundToPx() }
    val localAnchor =
        anchor?.translate(
            IntOffset(
                -insets.getLeft(density, direction) - margin,
                -insets.getTop(density) - margin,
            )
        )
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { alpha = progress() }
                .background(MenuStyle.scrim)
                .pointerInput(Unit) { detectTapGestures { close() } }
        )
        BoxWithConstraints(
            Modifier.fillMaxSize().windowInsetsPadding(insets).padding(MenuStyle.inset)
        ) {
            val maxPanelWidth =
                when (placement) {
                    MenuPlacement.Context -> 360.dp
                    MenuPlacement.Dialog -> 400.dp
                    MenuPlacement.Sheet -> 520.dp
                }
            val height = if (maxHeight < 440.dp) maxHeight else maxHeight * .91f
            Column(
                Modifier.layout { measurable, constraints ->
                        val child =
                            measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val offset =
                            menuOffset(
                                IntSize(constraints.maxWidth, constraints.maxHeight),
                                IntSize(child.width, child.height),
                                localAnchor,
                                8.dp.roundToPx(),
                                placement,
                            )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            child.place(offset.x, offset.y)
                        }
                    }
                    .widthIn(max = maxPanelWidth)
                    .fillMaxWidth()
                    .heightIn(max = height)
                    .graphicsLayer {
                        alpha = progress()
                        translationY =
                            if (placement == MenuPlacement.Sheet) (1f - alpha) * 12.dp.toPx()
                            else 0f
                    }
                    .clip(MenuStyle.shape)
                    .background(MenuStyle.surface)
                    .border(MenuStyle.border, MenuStyle.edge, MenuStyle.shape)
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    }
                    .semantics { paneTitle = title }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                NexAppHeader(title, app, close)
                MenuDivider()
                val body = Modifier.weight(1f, fill = false).fillMaxWidth()
                Column(
                    if (scroll) body.verticalScroll(rememberScrollState()) else body,
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun NexActionSheet(
    title: String,
    close: () -> Unit,
    app: LibraryApp? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = NexDialog(title, MenuPlacement.Sheet, close, app, scroll = scroll, content = content)

@Composable
internal fun NexContextMenu(
    app: LibraryApp,
    anchor: IntRect?,
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = NexDialog(app.label, MenuPlacement.Context, close, app, anchor, content = content)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NexConfirmationDialog(
    title: String,
    detail: String,
    accept: String,
    cancel: () -> Unit,
    action: () -> Unit,
) {
    NexDialog(title, MenuPlacement.Dialog, cancel) {
        Text(
            detail,
            Modifier.padding(horizontal = MenuStyle.gap, vertical = 6.dp),
            fontFamily = MenuStyle.label,
            color = MenuStyle.secondary,
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            NexMenuAction("Cancel", Glyph.Close, compact = true, action = cancel)
            NexMenuAction(accept, Glyph.Check, danger = true, compact = true, action = action)
        }
    }
}

// Move through visible slots only. Hidden and uninstalled shortcuts retain their saved slots.
internal fun reorderedPins(
    saved: List<String>,
    visible: Set<String>,
    selected: String,
    delta: Int,
): List<String> {
    val shown = saved.filter { it in visible }.toMutableList()
    val from = shown.indexOf(selected)
    if (from < 0 || delta == 0) return saved
    val to = (from + delta).coerceIn(shown.indices)
    shown.removeAt(from)
    shown.add(to, selected)
    val iterator = shown.iterator()
    return saved.map { if (it in visible) iterator.next() else it }
}

@Composable
internal fun NexReorderControl(
    group: String,
    apps: List<LibraryApp>,
    selected: String,
    move: (Int) -> Unit,
) {
    val index = apps.indexOfFirst { it.id == selected }
    if (index < 0) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val direction = if (rtl) -1 else 1
    var drag by remember(selected, apps) { mutableFloatStateOf(0f) }
    val step = with(LocalDensity.current) { MenuStyle.target.toPx() }
    val target = (index + (drag / step).roundToInt()).coerceIn(apps.indices)
    val latestMove by rememberUpdatedState(move)
    Column(
        Modifier.fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(MenuStyle.control)
            .background(MenuStyle.accent.copy(.065f))
            .padding(vertical = 6.dp)
    ) {
        Text(
            "$group  ·  ${target+1} / ${apps.size}",
            Modifier.padding(horizontal = MenuStyle.gap).semantics {
                liveRegion = LiveRegionMode.Polite
            },
            color = MenuStyle.accent,
            fontFamily = MenuStyle.meta,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconControl("Move earlier", if (rtl) Glyph.Right else Glyph.Left, index > 0) {
                move(-1)
            }
            BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val count = minOf(apps.size, (maxWidth / MenuStyle.target).toInt().coerceAtLeast(1))
                val first = (target - count / 2).coerceIn(0, apps.size - count)
                val preview = apps.toMutableList().apply { add(target, removeAt(index)) }
                Row(
                    Modifier.pointerInput(selected, apps, step, direction) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val delta =
                                    (drag / step)
                                        .roundToInt()
                                        .coerceIn(-index, apps.lastIndex - index)
                                drag = 0f
                                if (delta != 0) latestMove(delta)
                            },
                            onDragCancel = { drag = 0f },
                        ) { change, amount ->
                            change.consume()
                            drag =
                                (drag + direction * amount).coerceIn(
                                    -index * step,
                                    (apps.lastIndex - index) * step,
                                )
                        }
                    }
                ) {
                    preview.subList(first, first + count).forEach { app ->
                        key(app.id) {
                            val active = app.id == selected
                            Box(
                                Modifier.size(MenuStyle.target)
                                    .padding(3.dp)
                                    .then(
                                        if (active)
                                            Modifier.border(
                                                    1.dp,
                                                    MenuStyle.accent,
                                                    MenuStyle.control,
                                                )
                                                .background(
                                                    MenuStyle.accent.copy(.14f),
                                                    MenuStyle.control,
                                                )
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                LibraryIcon(
                                    app,
                                    Modifier.size(if (active) 31.dp else 25.dp).graphicsLayer {
                                        alpha = if (active) 1f else .64f
                                    },
                                )
                            }
                        }
                    }
                }
            }
            IconControl(
                "Move later",
                if (rtl) Glyph.Left else Glyph.Right,
                index < apps.lastIndex,
            ) {
                move(1)
            }
        }
    }
}
