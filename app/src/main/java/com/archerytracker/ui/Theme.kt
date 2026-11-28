package com.archerytracker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2E6B3F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB1F1BC),
    onPrimaryContainer = Color(0xFF00210B),
    secondary = Color(0xFFB3261E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD6),
    onSecondaryContainer = Color(0xFF410002),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF96D5A1),
    onPrimary = Color(0xFF003916),
    primaryContainer = Color(0xFF125229),
    onPrimaryContainer = Color(0xFFB1F1BC),
    secondary = Color(0xFFFFB4AB),
    onSecondary = Color(0xFF690005),
    secondaryContainer = Color(0xFF93000A),
    onSecondaryContainer = Color(0xFFFFDAD6),
)

@Composable
fun ArcheryTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Ring colours of a WA face. */
object FaceColors {
    val Gold = Color(0xFFFFE552)
    val Red = Color(0xFFF65058)
    val Blue = Color(0xFF00B4E4)
    val Black = Color(0xFF231F20)
    val White = Color(0xFFFAFAFA)

    fun ring(ring: Int): Color = when (ring) {
        9, 10 -> Gold
        7, 8 -> Red
        5, 6 -> Blue
        3, 4 -> Black
        else -> White
    }

    /** Line colour to draw on top of [ring]. */
    fun line(ring: Int): Color = if (ring == 3 || ring == 4) White.copy(alpha = 0.7f) else Black.copy(alpha = 0.6f)

    /** Background and text colour for a score chip, matching the ring it scored. */
    fun chip(value: com.archerytracker.domain.ArrowValue): Pair<Color, Color> {
        val ring = if (value == com.archerytracker.domain.ArrowValue.X) 10 else value.points
        if (value == com.archerytracker.domain.ArrowValue.M) return Color(0xFF7A7A7A) to Color.White
        val bg = ring(ring)
        val fg = if (ring == 3 || ring == 4 || ring == 5 || ring == 6 || ring == 7 || ring == 8) Color.White else Black
        return bg to fg
    }
}
