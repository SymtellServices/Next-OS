package com.symtell.nex

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ink = Color(0xFF08131D)
private val edge = Color(0xFF315563)
private val light = Color(0xFFE0EDF2)
private val signal = Color(0xFF78DCE8)
private val frame = CutCornerShape(9.dp)

@Composable
internal fun NexTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                primary = signal,
                onPrimary = ink,
                background = ink,
                surface = ink,
                surfaceVariant = Color(0xFF12232E),
                onSurface = light,
                onBackground = light,
                onSurfaceVariant = Color(0xFFABC0CA),
                outline = edge,
                secondary = Color(0xFFAD91DA),
            ),
        shapes =
            Shapes(
                extraSmall = CutCornerShape(4.dp),
                small = frame,
                medium = frame,
                large = CutCornerShape(12.dp),
                extraLarge = CutCornerShape(16.dp),
            ),
        typography =
            base.copy(
                bodyLarge =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Normal,
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                    ),
                bodyMedium =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                bodySmall =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    ),
                titleLarge =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                    ),
                labelLarge =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    ),
            ),
        content = { CompositionLocalProvider(LocalContentColor provides light) { content() } },
    )
}

internal fun Modifier.nexFrame(): Modifier =
    background(ink.copy(alpha = .82f), frame).border(1.dp, edge, frame)

@Composable
internal fun NexCard(
    modifier: Modifier = Modifier,
    colors: CardColors = CardDefaults.cardColors(containerColor = ink),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = frame,
        colors = colors,
        border = BorderStroke(1.dp, edge),
        content = content,
    )
}
