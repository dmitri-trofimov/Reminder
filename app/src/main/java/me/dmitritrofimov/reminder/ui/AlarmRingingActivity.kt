package me.dmitritrofimov.reminder.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.ReminderAppGraph
import me.dmitritrofimov.reminder.alarm.AlarmRingingService
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlertHolder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.ui.theme.ExpressiveMotion
import me.dmitritrofimov.reminder.ui.theme.ExpressiveTypography
import me.dmitritrofimov.reminder.ui.theme.ReminderTheme

internal val SNOOZE_PRESET_MINUTES = listOf(5, 10, 15, 30)
private const val CRITICAL_HOLD_DURATION_MS = 1_500L
private const val CRITICAL_UNLOCK_GRACE_MS = 4_000L
private const val CRITICAL_OPEN_LOCK_ICON_MS = 650L

private data class RingingPalette(
    val surface: Color,
    val glow: Color,
    val glowAlpha: Float,
    val primary: Color,
    val tertiary: Color,
    val crestHighlight: Color,
    val badgeBg: Color,
    val badgeBorder: Color,
    val badgeText: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val railBg: Color,
    val railBorder: Color,
    val anchorRight: Color,
    val puckLockedBg: Color,
    val puckLockedFg: Color,
    val puckUnlockedBg: Color,
    val puckUnlockedFg: Color,
    val puckSnoozeBg: Color,
    val puckSnoozeFg: Color,
    val chipSelectedBg: Color,
    val chipSelectedFg: Color,
    val chipUnselectedBg: Color,
    val chipUnselectedBorder: Color,
)

private data class PuckLockUiState(
    val isLocked: Boolean = false,
    val isHolding: Boolean = false,
    val holdProgress: Float = 0f,
)

class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        configureLockscreenVisibility()

        val initialAlert = intent?.let { AlarmRingingService.extractAlert(it) }
        if (initialAlert != null) {
            ActiveAlertHolder.setActive(initialAlert)
        }

        val graph = ReminderAppGraph.get(applicationContext)

        setContent {
            ReminderTheme(darkTheme = true) {
                val activeAlert by ActiveAlertHolder.activeAlert.collectAsState()

                LaunchedEffect(activeAlert) {
                    if (activeAlert == null) {
                        finish()
                    }
                }

                activeAlert?.let { alert ->
                    AlarmRingingScreen(
                        alert = alert,
                        onDismiss = {
                            graph.appScope.launch {
                                graph.coordinator.userDismiss(
                                    reminderId = alert.reminderId,
                                    instanceId = alert.instanceId,
                                    firedAtEpochMillis = alert.triggerAtEpochMillis,
                                    isTest = alert.isTest,
                                )
                            }
                            finish()
                        },
                        onSnooze = { minutes ->
                            graph.appScope.launch {
                                graph.coordinator.userSnooze(
                                    reminderId = alert.reminderId,
                                    instanceId = alert.instanceId,
                                    customMinutes = minutes,
                                    isTest = alert.isTest,
                                )
                            }
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val level = ActiveAlertHolder.activeAlert.value?.level
        if (level == ReminderLevel.ALARM || level == ReminderLevel.CRITICAL) {
            runCatching {
                startService(AlarmRingingService.createSilenceHeadsUpIntent(this))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AlarmRingingService.extractAlert(intent)?.let { ActiveAlertHolder.setActive(it) }
    }

    private fun configureLockscreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        fun createIntent(context: Context, alert: ActiveAlert): Intent {
            return Intent(context, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AlarmRingingService.EXTRA_REMINDER_ID, alert.reminderId)
                putExtra(AlarmRingingService.EXTRA_INSTANCE_ID, alert.instanceId)
                putExtra(AlarmRingingService.EXTRA_TITLE, alert.title)
                putExtra(AlarmRingingService.EXTRA_NOTES, alert.notes)
                putExtra(AlarmRingingService.EXTRA_LEVEL, alert.level.name)
                putExtra(AlarmRingingService.EXTRA_TRIGGER_AT, alert.triggerAtEpochMillis)
                putExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, alert.snoozeDurationMinutes)
                putExtra(AlarmRingingService.EXTRA_IS_TEST, alert.isTest)
            }
        }
    }
}

@Composable
private fun rememberRingingPalette(isCritical: Boolean): RingingPalette {
    val colorScheme = MaterialTheme.colorScheme
    return remember(isCritical, colorScheme) {
        if (isCritical) {
            RingingPalette(
                surface = Color(0xFF1A0D10),
                glow = Color(0xFF981620),
                glowAlpha = 0.62f,
                primary = Color(0xFFFF6E63),
                tertiary = Color(0xFFFFB77C),
                crestHighlight = Color(0xFFFFDAD6),
                badgeBg = Color(0xFFFF5449).copy(alpha = 0.16f),
                badgeBorder = Color(0xFFFF6E63).copy(alpha = 0.30f),
                badgeText = Color(0xFFFFB4AB),
                onSurface = Color(0xFFFFF2F0),
                onSurfaceVariant = Color(0xFFDEC2BF),
                railBg = Color(0xFFFF6E63).copy(alpha = 0.10f),
                railBorder = Color(0xFFFF6E63).copy(alpha = 0.28f),
                anchorRight = Color(0xFFFF897D),
                puckLockedBg = Color(0xFFD93B36),
                puckLockedFg = Color(0xFFFFF5F4),
                puckUnlockedBg = Color(0xFFFF897D),
                puckUnlockedFg = Color(0xFF4A0005),
                puckSnoozeBg = Color(0xFFFFB77C),
                puckSnoozeFg = Color(0xFF4A2200),
                chipSelectedBg = Color(0xFF5C3418),
                chipSelectedFg = Color(0xFFFFDCC2),
                chipUnselectedBg = Color(0xFFFF6E63).copy(alpha = 0.09f),
                chipUnselectedBorder = Color(0xFFFF6E63).copy(alpha = 0.20f),
            )
        } else {
            RingingPalette(
                surface = colorScheme.surface,
                glow = colorScheme.primaryContainer,
                glowAlpha = 0.56f,
                primary = colorScheme.primary,
                tertiary = colorScheme.tertiary,
                crestHighlight = colorScheme.onPrimaryContainer,
                badgeBg = colorScheme.primary.copy(alpha = 0.12f),
                badgeBorder = colorScheme.primary.copy(alpha = 0.18f),
                badgeText = colorScheme.primary,
                onSurface = colorScheme.onSurface,
                onSurfaceVariant = colorScheme.onSurfaceVariant,
                railBg = colorScheme.primary.copy(alpha = 0.08f),
                railBorder = colorScheme.primary.copy(alpha = 0.22f),
                anchorRight = colorScheme.primary,
                puckLockedBg = colorScheme.primary,
                puckLockedFg = colorScheme.onPrimary,
                puckUnlockedBg = colorScheme.primary,
                puckUnlockedFg = colorScheme.onPrimary,
                puckSnoozeBg = colorScheme.tertiary,
                puckSnoozeFg = colorScheme.onTertiary,
                chipSelectedBg = colorScheme.tertiaryContainer,
                chipSelectedFg = colorScheme.onTertiaryContainer,
                chipUnselectedBg = colorScheme.primary.copy(alpha = 0.08f),
                chipUnselectedBorder = colorScheme.primary.copy(alpha = 0.16f),
            )
        }
    }
}

@Composable
private fun AlarmRingingScreen(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isCritical = alert.level == ReminderLevel.CRITICAL
    val palette = rememberRingingPalette(isCritical = isCritical)

    var selectedSnoozeMinutes by remember(alert.instanceId) {
        mutableIntStateOf(alert.snoozeDurationMinutes.coerceIn(1, 120))
    }
    var nowMillis by remember(alert.instanceId) { mutableLongStateOf(System.currentTimeMillis()) }
    var actionSettled by remember(alert.instanceId) { mutableStateOf(false) }
    var puckLockState by remember(alert.instanceId, isCritical) {
        mutableStateOf(PuckLockUiState(isLocked = isCritical))
    }

    LaunchedEffect(alert.instanceId) {
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val snoozeOptions = remember(alert.snoozeDurationMinutes) {
        (SNOOZE_PRESET_MINUTES + alert.snoozeDurationMinutes.coerceIn(1, 120))
            .distinct()
            .sorted()
    }

    val elapsedSeconds = ((nowMillis - alert.triggerAtEpochMillis) / 1_000L).coerceAtLeast(0L)
    val elapsedFormatted = remember(elapsedSeconds) {
        String.format(Locale.US, "%d:%02d", elapsedSeconds / 60L, elapsedSeconds % 60L)
    }

    val snoozeUntilMillis = nowMillis + selectedSnoozeMinutes * 60_000L
    val snoozeUntilFormatted = remember(context, snoozeUntilMillis / 30_000L, selectedSnoozeMinutes) {
        ReminderFormatters.formatTime(context, snoozeUntilMillis)
    }

    val safeDismiss: () -> Unit = {
        if (!actionSettled) {
            actionSettled = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onDismiss()
        }
    }
    val safeSnooze: () -> Unit = {
        if (!actionSettled) {
            actionSettled = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSnooze(selectedSnoozeMinutes)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surface)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.glow.copy(alpha = palette.glowAlpha),
                            palette.surface,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.34f),
                        radius = size.maxDimension * 0.58f,
                    ),
                )
            }
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 22.dp),
    ) {
        val maxRippleRadius = (maxWidth / 2f + 24.dp).coerceIn(185.dp, 250.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top compact live metadata pill (ALARM / CRITICAL · elapsed time)
            Surface(
                shape = CircleShape,
                color = palette.badgeBg,
                border = BorderStroke(1.dp, palette.badgeBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (isCritical) R.string.ringing_critical_badge else R.string.ringing_alarm_short,
                        ),
                        style = ExpressiveTypography.labelMediumEmphasized(MaterialTheme.typography),
                        color = palette.badgeText,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onSurfaceVariant,
                    )
                    Text(
                        text = elapsedFormatted,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.onSurfaceVariant,
                    )
                }
            }

            // Center hero: organic water ripples + larger tabular time + title & scrollable notes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                WaterRippleTimeHero(
                    timeText = ReminderFormatters.formatTime(context, alert.triggerAtEpochMillis),
                    maxRippleRadius = maxRippleRadius,
                    primaryColor = palette.primary,
                    tertiaryColor = palette.tertiary,
                    crestHighlightColor = palette.crestHighlight,
                    textColor = palette.onSurface,
                )

                Spacer(Modifier.height(14.dp))

                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )

                if (alert.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 104.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Text(
                            text = alert.notes,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Bottom thumb zone: contextual hint + Floating-Puck Dual-Drag slider + inset Quick Snooze chips
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val hintText = when {
                    !isCritical -> stringResource(R.string.ringing_slide_or_tap_snooze_until, snoozeUntilFormatted)
                    puckLockState.isHolding && puckLockState.isLocked -> {
                        val remainingSec = ((1f - puckLockState.holdProgress) * CRITICAL_HOLD_DURATION_MS / 1000f)
                            .coerceAtLeast(0f)
                        val remainingFormatted = String.format(Locale.US, "%.1fs", remainingSec)
                        stringResource(R.string.ringing_holding_to_unlock, remainingFormatted)
                    }
                    !puckLockState.isLocked -> stringResource(R.string.ringing_unlocked_slide_hint)
                    else -> stringResource(R.string.ringing_hold_to_unlock_snooze_until, snoozeUntilFormatted)
                }
                val hintColor by animateColorAsState(
                    targetValue = when {
                        isCritical && puckLockState.isHolding && puckLockState.isLocked -> palette.onSurface
                        isCritical && !puckLockState.isLocked -> palette.badgeText
                        else -> palette.onSurfaceVariant
                    },
                    animationSpec = ExpressiveMotion.fastEffects(),
                    label = "ringingHintColor",
                )

                Text(
                    text = hintText,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = hintColor,
                    textAlign = TextAlign.Center,
                )

                DualDragAlarmSlider(
                    instanceKey = alert.instanceId,
                    snoozeMinutes = selectedSnoozeMinutes,
                    palette = palette,
                    requiresHoldToUnlock = isCritical,
                    onLockStateChanged = { puckLockState = it },
                    onSnooze = safeSnooze,
                    onDismiss = safeDismiss,
                )

                QuickSnoozeChipRow(
                    options = snoozeOptions,
                    selectedMinutes = selectedSnoozeMinutes,
                    palette = palette,
                    onSelect = { minutes ->
                        selectedSnoozeMinutes = minutes
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )
            }
        }
    }
}

@Composable
private fun WaterRippleTimeHero(
    timeText: String,
    maxRippleRadius: androidx.compose.ui.unit.Dp,
    primaryColor: Color,
    tertiaryColor: Color,
    crestHighlightColor: Color,
    textColor: Color,
) {
    val transition = rememberInfiniteTransition(label = "waterRipples")
    val ripplePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripplePhase",
    )
    val clockFontSize = if (timeText.length <= 5) 68.sp else 56.sp
    val clockLineHeight = if (timeText.length <= 5) 72.sp else 62.sp

    Box(
        modifier = Modifier
            .size(216.dp)
            .drawBehind {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = 46.dp.toPx()
                val maxRadius = maxRippleRadius.toPx()
                val startHalfWidth = 22.dp.toPx()
                val endHalfWidth = 1.6.dp.toPx()

                val waves = listOf(
                    0.00f to primaryColor,
                    (1f / 3f) to lerp(primaryColor, tertiaryColor, 0.35f),
                    (2f / 3f) to primaryColor,
                )

                waves.forEach { (offset, baseColor) ->
                    val raw = (ripplePhase + offset) % 1f
                    val oneMinus = 1f - raw
                    // Smooth outward travel all the way to the screen edge
                    val eased = 0.6f * raw + 0.4f * (1f - oneMinus * oneMinus)
                    val ringRadius = baseRadius + (maxRadius - baseRadius) * eased

                    // Lush and thick near center, thinning out more strongly toward the screen edge
                    val taper = 1f - oneMinus * oneMinus
                    val halfWidth = startHalfWidth + (endHalfWidth - startHalfWidth) * taper
                    val outerRadius = ringRadius + halfWidth
                    val innerRadius = (ringRadius - halfWidth).coerceAtLeast(0f)

                    // Smooth fade-in at origin and complete fade-out at screen edge
                    val fadeIn = (raw / 0.12f).coerceIn(0f, 1f)
                    val fadeOut = oneMinus.pow(1.7f)
                    val peakAlpha = 0.52f * fadeIn * fadeOut
                    if (peakAlpha <= 0.004f || outerRadius <= 0f) return@forEach

                    val innerStop = (innerRadius / outerRadius).coerceIn(0f, 0.96f)
                    val span = 1f - innerStop
                    val crestColor = lerp(baseColor, crestHighlightColor, 0.28f)

                    val ringBrush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            innerStop to Color.Transparent,
                            (innerStop + span * 0.28f) to baseColor.copy(alpha = peakAlpha * 0.42f),
                            (innerStop + span * 0.56f) to crestColor.copy(alpha = peakAlpha),
                            (innerStop + span * 0.80f) to baseColor.copy(alpha = peakAlpha * 0.34f),
                            1f to Color.Transparent,
                        ),
                        center = center,
                        radius = outerRadius,
                    )

                    drawCircle(
                        brush = ringBrush,
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = halfWidth * 2f),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = clockFontSize,
                lineHeight = clockLineHeight,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp,
                fontFeatureSettings = "tnum",
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DualDragAlarmSlider(
    instanceKey: String,
    snoozeMinutes: Int,
    palette: RingingPalette,
    requiresHoldToUnlock: Boolean,
    onLockStateChanged: (PuckLockUiState) -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentOnSnooze by rememberUpdatedState(onSnooze)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnLockStateChanged by rememberUpdatedState(onLockStateChanged)

    val offsetX = remember(instanceKey) { Animatable(0f) }
    val shakeOffsetPx = remember(instanceKey) { Animatable(0f) }
    val unlockPopScale = remember(instanceKey) { Animatable(1f) }
    val burstProgress = remember(instanceKey) { Animatable(1f) }

    var isDragging by remember(instanceKey) { mutableStateOf(false) }
    var isLocked by remember(instanceKey, requiresHoldToUnlock) { mutableStateOf(requiresHoldToUnlock) }
    var isHolding by remember(instanceKey) { mutableStateOf(false) }
    var holdProgress by remember(instanceKey) { mutableFloatStateOf(0f) }
    var graceProgress by remember(instanceKey) { mutableFloatStateOf(0f) }
    var showOpenLockIcon by remember(instanceKey) { mutableStateOf(false) }
    var shakeTrigger by remember(instanceKey) { mutableIntStateOf(0) }
    var unlockTrigger by remember(instanceKey) { mutableIntStateOf(0) }

    var holdJob by remember(instanceKey) { mutableStateOf<Job?>(null) }
    var graceJob by remember(instanceKey) { mutableStateOf<Job?>(null) }

    DisposableEffect(instanceKey) {
        onDispose {
            holdJob?.cancel()
            graceJob?.cancel()
        }
    }

    LaunchedEffect(isLocked, isHolding, holdProgress) {
        currentOnLockStateChanged(
            PuckLockUiState(
                isLocked = isLocked,
                isHolding = isHolding,
                holdProgress = holdProgress,
            ),
        )
    }

    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger == 0) return@LaunchedEffect
        val amp = with(density) { 6.dp.toPx() }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        shakeOffsetPx.snapTo(0f)
        shakeOffsetPx.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = 320
                -amp at 55
                amp at 120
                (-amp * 0.65f) at 185
                (amp * 0.65f) at 245
                0f at 320
            },
        )
    }

    LaunchedEffect(unlockTrigger) {
        if (unlockTrigger == 0) return@LaunchedEffect
        showOpenLockIcon = true
        launch {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
        }
        launch {
            unlockPopScale.snapTo(0.92f)
            unlockPopScale.animateTo(1.13f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
            unlockPopScale.animateTo(1f, ExpressiveMotion.fastSpatial())
        }
        delay(CRITICAL_OPEN_LOCK_ICON_MS)
        showOpenLockIcon = false
    }

    fun startUnlockGraceTimer() {
        if (!requiresHoldToUnlock) return
        graceJob?.cancel()
        graceJob = scope.launch {
            val startMs = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startMs
                val remaining = (1f - elapsed.toFloat() / CRITICAL_UNLOCK_GRACE_MS.toFloat()).coerceIn(0f, 1f)
                graceProgress = remaining
                if (remaining <= 0f) {
                    isLocked = true
                    showOpenLockIcon = false
                    break
                }
                delay(16L)
            }
        }
    }

    val bellTransition = rememberInfiniteTransition(label = "puckBellShake")
    val bellRotation by bellTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 2_200
                0f at 0
                0f at 1_300
                -11f at 1_430
                11f at 1_560
                -8f at 1_690
                8f at 1_820
                -4f at 1_950
                0f at 2_080
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "bellRotation",
    )

    val railHeight = 58.dp
    val puckSize = 70.dp

    val snoozeContentDesc = stringResource(R.string.cd_snooze_minutes, snoozeMinutes)
    val dismissContentDesc = stringResource(R.string.cd_dismiss_alarm)
    val dragContentDesc = stringResource(
        if (requiresHoldToUnlock && isLocked) {
            R.string.cd_hold_to_unlock_alarm_handle
        } else {
            R.string.cd_drag_alarm_handle
        },
    )

    val anchorAlpha by animateFloatAsState(
        targetValue = if (requiresHoldToUnlock && isLocked) 0.36f else 1f,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "anchorAlpha",
    )

    // Outer container sized to puckSize (70dp) with no clipping so the circular puck cleanly overhangs the 58dp rail
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(puckSize),
        contentAlignment = Alignment.Center,
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val puckSizePx = with(density) { puckSize.toPx() }
        val holdSlopPx = with(density) { 26.dp.toPx() }
        val maxOffsetPx = ((maxWidthPx - puckSizePx) / 2f).coerceAtLeast(1f)
        val thresholdPx = maxOffsetPx * 0.72f

        val currentOffset = offsetX.value
        val dragFraction = (abs(currentOffset) / thresholdPx).coerceIn(0f, 1f)
        val leftFraction = (-currentOffset / thresholdPx).coerceIn(0f, 1f)
        val rightFraction = (currentOffset / thresholdPx).coerceIn(0f, 1f)

        // Slim translucent rail centered behind the larger floating puck
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(railHeight)
                .clip(CircleShape)
                .background(palette.railBg)
                .border(BorderStroke(1.dp, palette.railBorder), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Directional glow inside rail while sliding
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (rightFraction > 0.04f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        palette.primary.copy(alpha = 0.34f * rightFraction),
                                    ),
                                    startX = size.width * 0.25f,
                                    endX = size.width,
                                ),
                            )
                        } else if (leftFraction > 0.04f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        palette.tertiary.copy(alpha = 0.34f * leftFraction),
                                        Color.Transparent,
                                    ),
                                    startX = 0f,
                                    endX = size.width * 0.75f,
                                ),
                            )
                        }
                    },
            )

            // Left & Right anchors (single-tap enabled for Level 2; locked/slide-only for Level 3 Critical)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left anchor: Snooze
                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = snoozeContentDesc,
                            onClick = {
                                if (!requiresHoldToUnlock) {
                                    currentOnSnooze()
                                } else if (isLocked) {
                                    shakeTrigger++
                                }
                            },
                        )
                        .semantics { contentDescription = snoozeContentDesc }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .alpha(anchorAlpha)
                        .scale(1f + leftFraction * 0.14f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Snooze,
                        contentDescription = null,
                        tint = palette.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.snooze_anchor_minutes, snoozeMinutes),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                        color = palette.tertiary,
                    )
                }

                // Right anchor: Dismiss
                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = dismissContentDesc,
                            onClick = {
                                if (!requiresHoldToUnlock) {
                                    currentOnDismiss()
                                } else if (isLocked) {
                                    shakeTrigger++
                                }
                            },
                        )
                        .semantics { contentDescription = dismissContentDesc }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .alpha(anchorAlpha)
                        .scale(1f + rightFraction * 0.14f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_off_short),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                        color = palette.anchorRight,
                    )
                    Icon(
                        imageVector = Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = palette.anchorRight,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Subtle flanking chevrons that dim while locked and fade away while dragging
            val baseChevronAlpha = if (requiresHoldToUnlock && isLocked) 0.14f else 0.36f
            val chevronAlpha = (1f - dragFraction * 1.4f).coerceIn(0f, 1f) * baseChevronAlpha
            if (chevronAlpha > 0.01f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(86.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = palette.onSurface.copy(alpha = chevronAlpha),
                        modifier = Modifier.size(18.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = palette.onSurface.copy(alpha = chevronAlpha),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Floating center draggable puck (70dp overhanging the 58dp rail; morphs circle -> rounded square)
        val puckCorner = (35f - dragFraction * 17f).dp
        val puckShape = RoundedCornerShape(puckCorner)
        val basePuckBg by animateColorAsState(
            targetValue = if (requiresHoldToUnlock && isLocked) palette.puckLockedBg else palette.puckUnlockedBg,
            animationSpec = ExpressiveMotion.fastEffects(),
            label = "puckBaseBg",
        )
        val basePuckFg by animateColorAsState(
            targetValue = if (requiresHoldToUnlock && isLocked) palette.puckLockedFg else palette.puckUnlockedFg,
            animationSpec = ExpressiveMotion.fastEffects(),
            label = "puckBaseFg",
        )
        val puckBg = lerp(basePuckBg, palette.puckSnoozeBg, leftFraction)
        val puckFg = lerp(basePuckFg, palette.puckSnoozeFg, leftFraction)
        val holdCompressionScale = if (isHolding && isLocked) 0.94f + holdProgress * 0.05f else 1f
        val effectiveScale = holdCompressionScale * unlockPopScale.value

        // Non-translating pointer target at center prevents coordinate-feedback jitter while sliding
        Box(
            modifier = Modifier
                .size(puckSize)
                .semantics {
                    contentDescription = dragContentDesc
                    role = Role.Button
                }
                .pointerInput(instanceKey, requiresHoldToUnlock, maxOffsetPx, thresholdPx, holdSlopPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        scope.launch { offsetX.stop() }

                        if (!requiresHoldToUnlock || !isLocked) {
                            graceJob?.cancel()
                            graceJob = null
                            graceProgress = 0f
                            isDragging = true
                            var dragPx = offsetX.value
                            var crossedThreshold = abs(dragPx) >= thresholdPx

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    isDragging = false
                                    when {
                                        dragPx >= thresholdPx -> currentOnDismiss()
                                        dragPx <= -thresholdPx -> currentOnSnooze()
                                        else -> {
                                            scope.launch {
                                                offsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = ExpressiveMotion.defaultSpatial(),
                                                )
                                            }
                                            if (requiresHoldToUnlock && !isLocked) {
                                                startUnlockGraceTimer()
                                            }
                                        }
                                    }
                                    break
                                }
                                val dx = change.positionChange().x
                                if (dx != 0f) {
                                    change.consume()
                                    dragPx = (dragPx + dx).coerceIn(-maxOffsetPx, maxOffsetPx)
                                    val nowCrossed = abs(dragPx) >= thresholdPx
                                    if (nowCrossed && !crossedThreshold) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    crossedThreshold = nowCrossed
                                    scope.launch { offsetX.snapTo(dragPx) }
                                }
                            }
                        } else {
                            // Locked Level 3 puck: hold 1.5s to unlock, then slide seamlessly without lifting
                            isHolding = true
                            holdProgress = 0f
                            val downPos = down.position
                            var holdCancelledByMove = false

                            holdJob?.cancel()
                            holdJob = scope.launch {
                                val startMs = System.currentTimeMillis()
                                while (true) {
                                    val elapsed = System.currentTimeMillis() - startMs
                                    val p = (elapsed.toFloat() / CRITICAL_HOLD_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                                    holdProgress = p
                                    if (p >= 1f) {
                                        isHolding = false
                                        isLocked = false
                                        holdProgress = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        unlockTrigger++
                                        break
                                    }
                                    delay(16L)
                                }
                            }

                            var dragStarted = false
                            var dragPx = 0f
                            var crossedThreshold = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!change.pressed) {
                                    holdJob?.cancel()
                                    holdJob = null
                                    isHolding = false
                                    holdProgress = 0f

                                    if (isLocked) {
                                        if (!holdCancelledByMove) {
                                            shakeTrigger++
                                        }
                                    } else {
                                        isDragging = false
                                        when {
                                            dragPx >= thresholdPx -> currentOnDismiss()
                                            dragPx <= -thresholdPx -> currentOnSnooze()
                                            else -> {
                                                scope.launch {
                                                    offsetX.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = ExpressiveMotion.defaultSpatial(),
                                                    )
                                                }
                                                startUnlockGraceTimer()
                                            }
                                        }
                                    }
                                    break
                                }

                                if (isLocked) {
                                    if (!holdCancelledByMove) {
                                        val moved = (change.position - downPos).getDistance()
                                        if (moved > holdSlopPx) {
                                            holdCancelledByMove = true
                                            holdJob?.cancel()
                                            holdJob = null
                                            isHolding = false
                                            holdProgress = 0f
                                            shakeTrigger++
                                        }
                                    }
                                } else {
                                    if (!dragStarted) {
                                        dragStarted = true
                                        isDragging = true
                                        dragPx = offsetX.value
                                        crossedThreshold = abs(dragPx) >= thresholdPx
                                    }
                                    val dx = change.positionChange().x
                                    if (dx != 0f) {
                                        change.consume()
                                        dragPx = (dragPx + dx).coerceIn(-maxOffsetPx, maxOffsetPx)
                                        val nowCrossed = abs(dragPx) >= thresholdPx
                                        if (nowCrossed && !crossedThreshold) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        crossedThreshold = nowCrossed
                                        scope.launch { offsetX.snapTo(dragPx) }
                                    }
                                }
                            }
                        }
                    }
                }
                .graphicsLayer {
                    translationX = currentOffset + shakeOffsetPx.value
                }
                .drawBehind {
                    val ringStrokePx = 3.5.dp.toPx()
                    val ringOutsetPx = 5.5.dp.toPx()
                    val arcSize = Size(size.width + ringOutsetPx * 2f, size.height + ringOutsetPx * 2f)
                    val arcTopLeft = Offset(-ringOutsetPx, -ringOutsetPx)

                    // Circular hold-to-unlock progress ring (1.5s)
                    if (requiresHoldToUnlock && isHolding && isLocked) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.16f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = ringStrokePx, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = palette.onSurface,
                            startAngle = -90f,
                            sweepAngle = 360f * holdProgress,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = ringStrokePx, cap = StrokeCap.Round),
                        )
                    } else if (requiresHoldToUnlock && !isLocked && !isDragging && graceProgress > 0f) {
                        // Subtle draining ring during 4s post-unlock grace window
                        drawArc(
                            color = Color.White.copy(alpha = 0.10f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = palette.badgeText.copy(alpha = 0.72f),
                            startAngle = -90f,
                            sweepAngle = 360f * graceProgress,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Expanding unlock burst ring
                    val bp = burstProgress.value
                    if (bp < 0.99f) {
                        val burstRadius = (size.minDimension / 2f) * (1f + bp * 0.72f)
                        drawCircle(
                            color = palette.crestHighlight.copy(alpha = (1f - bp) * 0.85f),
                            radius = burstRadius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = effectiveScale
                        scaleY = effectiveScale
                    }
                    .shadow(elevation = 8.dp, shape = puckShape, clip = false)
                    .clip(puckShape)
                    .background(puckBg),
                contentAlignment = Alignment.Center,
            ) {
                val puckIcon = when {
                    requiresHoldToUnlock && isLocked -> Icons.Rounded.Lock
                    requiresHoldToUnlock && showOpenLockIcon -> Icons.Rounded.LockOpen
                    else -> Icons.Rounded.Alarm
                }
                val animateBell = puckIcon == Icons.Rounded.Alarm && !isDragging

                Icon(
                    imageVector = puckIcon,
                    contentDescription = null,
                    tint = puckFg,
                    modifier = Modifier
                        .size(30.dp)
                        .graphicsLayer {
                            rotationZ = if (animateBell) bellRotation else 0f
                        },
                )
            }
        }
    }
}

@Composable
private fun QuickSnoozeChipRow(
    options: List<Int>,
    selectedMinutes: Int,
    palette: RingingPalette,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { minutes ->
            val selected = minutes == selectedMinutes
            val cornerRadius by animateDpAsState(
                targetValue = if (selected) 12.dp else 20.dp,
                animationSpec = ExpressiveMotion.fastSpatial(),
                label = "snoozeChipCorner",
            )
            val containerColor by animateColorAsState(
                targetValue = if (selected) palette.chipSelectedBg else palette.chipUnselectedBg,
                animationSpec = ExpressiveMotion.fastEffects(),
                label = "snoozeChipBg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) palette.chipSelectedFg else palette.onSurfaceVariant,
                animationSpec = ExpressiveMotion.fastEffects(),
                label = "snoozeChipFg",
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) Color.Transparent else palette.chipUnselectedBorder,
                animationSpec = ExpressiveMotion.fastEffects(),
                label = "snoozeChipBorder",
            )

            Surface(
                onClick = { onSelect(minutes) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(cornerRadius),
                color = containerColor,
                contentColor = contentColor,
                border = BorderStroke(1.dp, borderColor),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.snooze_chip_plus_minutes, minutes),
                        style = if (selected) {
                            ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography)
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 392, heightDp = 852)
@Composable
private fun AlarmLevelRingingScreenPreview() {
    ReminderTheme(darkTheme = true, dynamicColor = false) {
        AlarmRingingScreen(
            alert = ActiveAlert(
                reminderId = "preview-1",
                instanceId = "preview-1:1",
                title = "Take evening vitamins",
                notes = "With a glass of water after lunch",
                level = ReminderLevel.ALARM,
                triggerAtEpochMillis = 1_765_719_000_000L,
                snoozeDurationMinutes = 10,
            ),
            onDismiss = {},
            onSnooze = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 392, heightDp = 852)
@Composable
private fun CriticalLevelRingingScreenPreview() {
    ReminderTheme(darkTheme = true, dynamicColor = false) {
        AlarmRingingScreen(
            alert = ActiveAlert(
                reminderId = "preview-2",
                instanceId = "preview-2:1",
                title = "Take evening medication",
                notes = "Critical reminder — with a full glass of water before dinner",
                level = ReminderLevel.CRITICAL,
                triggerAtEpochMillis = 1_765_719_000_000L,
                snoozeDurationMinutes = 10,
            ),
            onDismiss = {},
            onSnooze = {},
        )
    }
}
