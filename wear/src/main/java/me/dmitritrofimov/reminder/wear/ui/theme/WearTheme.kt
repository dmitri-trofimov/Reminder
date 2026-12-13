package me.dmitritrofimov.reminder.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

private val ReminderWearColors = ColorScheme(
    primary = Color(0xFFB6C4FF),
    primaryDim = Color(0xFF7B95F5),
    primaryContainer = Color(0xFF1A3588),
    onPrimary = Color(0xFF001C5C),
    onPrimaryContainer = Color(0xFFDCE2FF),
    secondary = Color(0xFFBEC6DC),
    secondaryDim = Color(0xFF9AA3BA),
    secondaryContainer = Color(0xFF364053),
    onSecondary = Color(0xFF222A3A),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFDEBCDF),
    tertiaryDim = Color(0xFFC09AC2),
    tertiaryContainer = Color(0xFF583E5C),
    onTertiary = Color(0xFF402845),
    onTertiaryContainer = Color(0xFFFBD7FD),
    surfaceContainerLow = Color(0xFF14161D),
    surfaceContainer = Color(0xFF1B1E27),
    surfaceContainerHigh = Color(0xFF252936),
    onSurface = Color(0xFFF3F4FA),
    onSurfaceVariant = Color(0xFFB8BCCB),
    outline = Color(0xFF6B7082),
    outlineVariant = Color(0xFF343949),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF3F4FA),
    error = Color(0xFFFF6E63),
    onError = Color(0xFF4F0004),
    errorContainer = Color(0xFF8C1414),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun ReminderWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ReminderWearColors,
        content = content,
    )
}
