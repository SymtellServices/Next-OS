package com.symtell.nex

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Ink = Color(0xFF030812)
internal val Ice = Color(0xFFEAF6FF)
internal val Mist = Color(0xFFB1C9DB)
internal val Cyan = Color(0xFF75E7FF)
internal val Violet = Color(0xFFC0ADFF)
internal val Amber = Color(0xFFFFC67A)
internal val Mint = Color(0xFF77EDC5)
internal val Line = Color(0xFF294660)
internal val Frame =
    CutCornerShape(topStart = 2.dp, topEnd = 14.dp, bottomEnd = 2.dp, bottomStart = 6.dp)
internal val Display =
    FontFamily(
        Font(R.font.spacegrotesk_500, FontWeight.Medium),
        Font(R.font.spacegrotesk_700, FontWeight.Bold),
    )
internal val Mono = FontFamily(Font(R.font.ibmplexmono))
private val Body =
    FontFamily(Font(R.font.manrope_400), Font(R.font.manrope_600, FontWeight.SemiBold))

@Composable
internal fun NexTheme(content: @Composable () -> Unit) {
    fun type(size: Int, family: FontFamily = Body, weight: FontWeight = FontWeight.Normal) =
        TextStyle(
            fontFamily = family,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = (size * 1.4f).sp,
        )
    val title = type(22, Display, FontWeight.Medium)
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                primary = Cyan,
                onPrimary = Ink,
                primaryContainer = Line,
                onPrimaryContainer = Ice,
                background = Ink,
                surface = Color(0xFF0B1628),
                surfaceVariant = Color(0xFF15293F),
                onSurface = Ice,
                onBackground = Ice,
                onSurfaceVariant = Mist,
                outline = Color(0xFF7697B0),
                outlineVariant = Line,
                secondary = Violet,
                tertiary = Mint,
                error = Amber,
            ),
        shapes =
            Shapes(
                extraSmall = CutCornerShape(4.dp),
                small = Frame,
                medium = Frame,
                large = Frame,
                extraLarge = Frame,
            ),
        typography =
            Typography(
                bodyLarge = type(16),
                bodyMedium = type(14),
                bodySmall = type(12),
                labelLarge = type(14, Body, FontWeight.SemiBold),
                labelMedium = type(13),
                labelSmall = type(12),
                titleLarge = title,
                titleMedium = type(18, Display, FontWeight.Medium),
                titleSmall = type(15, Display, FontWeight.Medium),
                headlineSmall = title,
                headlineMedium = type(28, Display, FontWeight.Bold),
                headlineLarge = type(32, Display, FontWeight.Bold),
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Ice, content = content)
    }
}

internal fun Modifier.nexFrame(tint: Color = Cyan) =
    clip(Frame).drawWithCache {
        val glass =
            Brush.linearGradient(listOf(Color(0xF013263D), Color(0xF00A1528), Color(0xF0101930)))
        val rim = Brush.horizontalGradient(listOf(tint, tint.copy(.22f), Color.Transparent))
        onDrawBehind {
            drawRect(glass)
            drawLine(rim, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx())
        }
    }

@Composable
internal fun NexCard(
    modifier: Modifier = Modifier,
    tint: Color = Cyan,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().nexFrame(tint).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
internal fun Caption(label: String, color: Color = Mist, modifier: Modifier = Modifier) {
    Text(label, modifier, color, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun Section(label: String, tint: Color = Cyan) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(3.dp, 14.dp).background(tint))
        Text(
            label,
            Modifier.padding(horizontal = 10.dp),
            color = tint,
            style = MaterialTheme.typography.titleMedium,
        )
        HorizontalDivider(Modifier.weight(1f), color = Line)
    }
}

@Composable
internal fun LinkRow(label: String, detail: String = "", tint: Color = Cyan, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = action)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotBlank()) Caption(detail)
        }
        Text("›", color = tint, fontSize = 24.sp)
    }
}

@Composable
internal fun NexSwitch(label: String, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(enabled, role = Role.Switch, onValueChange = change)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Canvas(Modifier.size(46.dp, 24.dp)) {
            val color = if (enabled) Cyan else Mist
            drawRect(color.copy(.16f))
            drawLine(color, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            drawRect(
                color,
                Offset(if (enabled) size.width - 21.dp.toPx() else 3.dp.toPx(), 3.dp.toPx()),
                androidx.compose.ui.geometry.Size(18.dp.toPx(), 18.dp.toPx()),
            )
        }
    }
}

@Composable
internal fun Choice(
    label: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    detail: String = "",
    tint: Color = Cyan,
    select: () -> Unit,
) {
    Row(
        modifier
            .clip(Frame)
            .background(if (chosen) tint.copy(.14f) else Ink.copy(.48f))
            .selectable(chosen, role = Role.RadioButton, onClick = select)
            .heightIn(min = 52.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(20.dp).background(if (chosen) tint else Line))
        Column(Modifier.padding(start = 10.dp)) {
            Text(
                label,
                color = if (chosen) tint else Ice,
                style = MaterialTheme.typography.titleSmall,
            )
            if (detail.isNotBlank()) Caption(detail)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NexTabs(
    labels: List<String>,
    selected: Int,
    singleRow: Boolean = false,
    select: (Int) -> Unit,
) {
    @Composable
    fun Tab(i: Int) {
        val label = labels[i]
        val active = i == selected
        Box(
            Modifier.widthIn(min = 48.dp)
                .selectable(active, role = Role.Tab) { select(i) }
                .heightIn(min = 50.dp)
                .background(if (active) Cyan.copy(.08f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                color = if (active) Cyan else Mist,
                style = MaterialTheme.typography.labelLarge,
            )
            HorizontalDivider(
                Modifier.align(Alignment.BottomCenter).width(if (active) 36.dp else 0.dp),
                2.dp,
                Cyan,
            )
        }
    }
    // Short tab groups can wrap at large text sizes. Pagers use a constant height to keep their
    // content stable.
    if (!singleRow && labels.size <= 3) {
        FlowRow(Modifier.fillMaxWidth()) { labels.indices.forEach { Tab(it) } }
        return
    }
    val scroll =
        rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(labels.indices))
    LaunchedEffect(selected, labels) {
        if (selected in labels.indices) {
            val info = scroll.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == selected }
            if (item == null || item.offset < 0 || item.offset + item.size > info.viewportEndOffset)
                scroll.scrollToItem(selected)
        }
    }
    LazyRow(Modifier.fillMaxWidth(), state = scroll) { items(labels.size) { i -> Tab(i) } }
}

@Composable
internal fun Confirm(
    title: String,
    detail: String,
    accept: String,
    cancel: () -> Unit,
    action: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { TextButton(onClick = action) { Text(accept, color = Amber) } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}

internal object LibraryStyle {
    val iconSize = 46.dp
    val compactIcon = 36.dp
    val gap = 8.dp
    val heading = Cyan
    val suggestion = Violet
    val field = Color(0xFF102339)
}
