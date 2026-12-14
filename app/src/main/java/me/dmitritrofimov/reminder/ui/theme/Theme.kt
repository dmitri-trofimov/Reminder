package me.dmitritrofimov.reminder.ui.theme

import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val FallbackLightColors = lightColorScheme(
    primary = Color(0xFF2850C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE2FF),
    onPrimaryContainer = Color(0xFF00164F),
    secondary = Color(0xFF565E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131C2B),
    tertiary = Color(0xFF705575),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBD7FD),
    onTertiaryContainer = Color(0xFF29132E),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1A1B21),
    surfaceVariant = Color(0xFFE2E1EC),
    onSurfaceVariant = Color(0xFF45464F),
    outline = Color(0xFF767680),
    outlineVariant = Color(0xFFC6C6D0),
    inverseSurface = Color(0xFF2F3036),
    inverseOnSurface = Color(0xFFF1F0F7),
    inversePrimary = Color(0xFFB6C4FF),
)

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFFB6C4FF),
    onPrimary = Color(0xFF00277F),
    primaryContainer = Color(0xFF0837A8),
    onPrimaryContainer = Color(0xFFDCE2FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283141),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFDEBCDF),
    onTertiary = Color(0xFF402845),
    tertiaryContainer = Color(0xFF583E5C),
    onTertiaryContainer = Color(0xFFFBD7FD),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE3E1E9),
    surfaceVariant = Color(0xFF45464F),
    onSurfaceVariant = Color(0xFFC6C6D0),
    outline = Color(0xFF90909A),
    outlineVariant = Color(0xFF45464F),
    inverseSurface = Color(0xFFE3E1E9),
    inverseOnSurface = Color(0xFF2F3036),
    inversePrimary = Color(0xFF2850C8),
)

/**
 * Exact M3 Expressive motion physics spring tokens (`ExpressiveMotionTokens` v0_14_0).
 * Spatial springs bounce for layout/movement; effects springs use damping 1.0 (no overshoot) for color/opacity.
 */
object ExpressiveMotion {
    fun <T> defaultSpatial(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = visibilityThreshold)

    fun <T> fastSpatial(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.6f, stiffness = 800f, visibilityThreshold = visibilityThreshold)

    fun <T> slowSpatial(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 200f, visibilityThreshold = visibilityThreshold)

    fun <T> defaultEffects(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 1600f, visibilityThreshold = visibilityThreshold)

    fun <T> fastEffects(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 3800f, visibilityThreshold = visibilityThreshold)

    fun <T> slowEffects(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 800f, visibilityThreshold = visibilityThreshold)
}

/**
 * Official M3 Expressive emphasized type styles paired with the unmodified M3 baseline scale.
 * Display/Headline/TitleLarge step Regular -> Medium (0sp tracking);
 * TitleMedium/TitleSmall/Labels step Medium -> Bold.
 */
object ExpressiveTypography {
    fun displaySmallClockEmphasized(typography: Typography): TextStyle =
        typography.displaySmall.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            fontFeatureSettings = "tnum",
        )

    fun headlineMediumClockEmphasized(typography: Typography): TextStyle =
        typography.headlineMedium.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            fontFeatureSettings = "tnum",
        )

    fun titleLargeEmphasized(typography: Typography): TextStyle =
        typography.titleLarge.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
        )

    fun titleMediumEmphasized(typography: Typography): TextStyle =
        typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.15.sp,
        )

    fun labelLargeEmphasized(typography: Typography): TextStyle =
        typography.labelLarge.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.1.sp,
        )

    fun labelMediumEmphasized(typography: Typography): TextStyle =
        typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        )
}

@Composable
fun ReminderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColors
        else -> FallbackLightColors
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
