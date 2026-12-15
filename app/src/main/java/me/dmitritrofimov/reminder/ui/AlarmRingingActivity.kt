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
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
private const val CRITICAL_HOLD_DURATION_MS = 1_200L

private data class RingingPalette(
    val surface: Color,
    val glow: Color,
    val glowAlpha: Float,
    val primary: Color,
    val primaryBright: Color,
    val tertiary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val dockBg: Color,
    val railBg: Color,
    val railBorder: Color,
    val noteBar: Color,
    val snoozeChipBg: Color,
    val snoozeChipFg: Color,
    val puckDoneBg: Color,
    val puckDoneFg: Color,
    val puckSnoozeBg: Color,
    val puckSnoozeFg: Color,
    val countdownRailBg: Color,
    val readyBg: Color,
    val readyFg: Color,
    val readyRailBg: Color,
)

private enum class SliderDirection {
    IDLE,
    LEFT,
    RIGHT,
}

private data class SliderFeedbackState(
    val direction: SliderDirection = SliderDirection.IDLE,
    val crossedSnooze: Boolean = false,
    val crossedDone: Boolean = false,
    val isCountingDown: Boolean = false,
    val remainingFraction: Float = 1f,
    val isReadyToRelease: Boolean = false,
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
                alert.snoozedFromEpochMillis?.let {
                    putExtra(AlarmRingingService.EXTRA_SNOOZED_FROM, it)
                }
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
                surface = Color(0xFF16080A),
                glow = Color(0xFFB91822),
                glowAlpha = 0.66f,
                primary = Color(0xFFFF6E63),
                primaryBright = Color(0xFFFF897D),
                tertiary = Color(0xFFFFB77C),
                onSurface = Color(0xFFFFF2F0),
                onSurfaceVariant = Color(0xFFDEC2BF),
                dockBg = Color.White.copy(alpha = 0.035f),
                railBg = Color(0xFFFF6E63).copy(alpha = 0.13f),
                railBorder = Color(0xFFFF6E63).copy(alpha = 0.32f),
                noteBar = Color(0xFFFF6E63).copy(alpha = 0.42f),
                snoozeChipBg = Color(0xFF522A16),
                snoozeChipFg = Color(0xFFFFDCC2),
                puckDoneBg = Color(0xFFD93B36),
                puckDoneFg = Color(0xFFFFF5F4),
                puckSnoozeBg = Color(0xFFFFB77C),
                puckSnoozeFg = Color(0xFF4A2200),
                countdownRailBg = Color(0xFFFF6E63).copy(alpha = 0.44f),
                readyBg = Color(0xFF7CE8A5),
                readyFg = Color(0xFF06361A),
                readyRailBg = Color(0xFF7CE8A5).copy(alpha = 0.30f),
            )
        } else {
            RingingPalette(
                surface = colorScheme.surface,
                glow = colorScheme.primaryContainer,
                glowAlpha = 0.56f,
                primary = colorScheme.primary,
                primaryBright = colorScheme.primary,
                tertiary = colorScheme.tertiary,
                onSurface = colorScheme.onSurface,
                onSurfaceVariant = colorScheme.onSurfaceVariant,
                dockBg = Color.White.copy(alpha = 0.035f),
                railBg = colorScheme.primary.copy(alpha = 0.10f),
                railBorder = colorScheme.primary.copy(alpha = 0.25f),
                noteBar = colorScheme.primary.copy(alpha = 0.35f),
                snoozeChipBg = colorScheme.tertiaryContainer,
                snoozeChipFg = colorScheme.onTertiaryContainer,
                puckDoneBg = colorScheme.primary,
                puckDoneFg = colorScheme.onPrimary,
                puckSnoozeBg = colorScheme.tertiary,
                puckSnoozeFg = colorScheme.onTertiary,
                countdownRailBg = colorScheme.primary.copy(alpha = 0.34f),
                readyBg = Color(0xFF7CE8A5),
                readyFg = Color(0xFF06361A),
                readyRailBg = Color(0xFF7CE8A5).copy(alpha = 0.30f),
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
    val snoozeMinutes = alert.snoozeDurationMinutes.coerceIn(1, 120)

    var nowMillis by remember(alert.instanceId) { mutableLongStateOf(System.currentTimeMillis()) }
    var actionSettled by remember(alert.instanceId) { mutableStateOf(false) }
    var sliderFeedback by remember(alert.instanceId) { mutableStateOf(SliderFeedbackState()) }

    LaunchedEffect(alert.instanceId) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val dueTimeFormatted = remember(context, alert.triggerAtEpochMillis) {
        ReminderFormatters.formatTime(context, alert.triggerAtEpochMillis)
    }
    val snoozedFromFormatted = remember(context, alert.snoozedFromEpochMillis) {
        alert.snoozedFromEpochMillis?.let { ReminderFormatters.formatTime(context, it) }
    }
    val snoozeUntilMillis = nowMillis + snoozeMinutes * 60_000L
    val snoozeUntilFormatted = remember(context, snoozeUntilMillis / 30_000L, snoozeMinutes) {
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
            onSnooze(snoozeMinutes)
        }
    }

    // Breathing perimeter pulse for Level 3 Critical
    val perimeterTransition = rememberInfiniteTransition(label = "criticalPerimeter")
    val criticalPulse by perimeterTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "criticalPulse",
    )

    val titleStyle = if (alert.title.length > 26) {
        MaterialTheme.typography.headlineMedium.copy(
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        )
    } else {
        MaterialTheme.typography.displaySmall.copy(
            fontSize = 34.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
        )
    }

    Box(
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
                        center = Offset(size.width * 0.5f, size.height * 0.28f),
                        radius = size.maxDimension * 0.62f,
                    ),
                )
            }
            .drawWithContent {
                drawContent()
                if (isCritical) {
                    val edgeGlowAlpha = 0.22f + 0.26f * criticalPulse
                    val strokeAlpha = 0.34f + 0.50f * criticalPulse
                    val edgeThickness = 36.dp.toPx()

                    // Soft crimson inset vignette on all 4 edges
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFD93B36).copy(alpha = edgeGlowAlpha),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = edgeThickness,
                        ),
                        size = Size(size.width, edgeThickness),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFD93B36).copy(alpha = edgeGlowAlpha),
                            ),
                            startY = size.height - edgeThickness,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, size.height - edgeThickness),
                        size = Size(size.width, edgeThickness),
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFD93B36).copy(alpha = edgeGlowAlpha),
                                Color.Transparent,
                            ),
                            startX = 0f,
                            endX = edgeThickness,
                        ),
                        size = Size(edgeThickness, size.height),
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFD93B36).copy(alpha = edgeGlowAlpha),
                            ),
                            startX = size.width - edgeThickness,
                            endX = size.width,
                        ),
                        topLeft = Offset(size.width - edgeThickness, 0f),
                        size = Size(edgeThickness, size.height),
                    )
                    drawRect(
                        color = palette.primary.copy(alpha = strokeAlpha),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Ultra-clean Center Hero: quiet due time (or Snoozed from), oversized left-aligned title, notes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                if (snoozedFromFormatted != null) {
                    Surface(
                        shape = CircleShape,
                        color = palette.snoozeChipBg,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Snooze,
                                contentDescription = null,
                                tint = palette.snoozeChipFg,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.ringing_snoozed_from, snoozedFromFormatted),
                                style = ExpressiveTypography.labelMediumEmphasized(MaterialTheme.typography)
                                    .copy(fontFeatureSettings = "tnum"),
                                color = palette.snoozeChipFg,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = dueTimeFormatted,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = palette.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Text(
                    text = alert.title,
                    style = titleStyle,
                    color = palette.onSurface,
                    textAlign = TextAlign.Start,
                )

                if (alert.notes.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .height(IntrinsicSize.Min),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(palette.noteBar),
                        )
                        Spacer(Modifier.width(14.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = alert.notes,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                color = palette.onSurfaceVariant,
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                }
            }

            // Bottom Elevated Action Dock (no quick-snooze duration chips)
            val dockShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(dockShape)
                    .background(palette.dockBg)
                    .drawBehind {
                        drawLine(
                            color = palette.railBorder,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val hintText = when {
                    sliderFeedback.isReadyToRelease -> stringResource(R.string.ringing_ready_release_done)
                    sliderFeedback.isCountingDown -> {
                        val remSec = (sliderFeedback.remainingFraction * CRITICAL_HOLD_DURATION_MS / 1000f)
                            .coerceAtLeast(0f)
                        stringResource(
                            R.string.ringing_keep_holding_countdown,
                            String.format(Locale.US, "%.1fs", remSec),
                        )
                    }
                    sliderFeedback.direction == SliderDirection.LEFT && sliderFeedback.crossedSnooze ->
                        stringResource(R.string.ringing_release_snooze, snoozeMinutes, snoozeUntilFormatted)
                    sliderFeedback.direction == SliderDirection.LEFT ->
                        stringResource(R.string.ringing_snooze_until_short, snoozeUntilFormatted)
                    sliderFeedback.direction == SliderDirection.RIGHT && !isCritical && sliderFeedback.crossedDone ->
                        stringResource(R.string.ringing_release_done)
                    sliderFeedback.direction == SliderDirection.RIGHT && !isCritical ->
                        stringResource(R.string.ringing_slide_right_done_hint)
                    sliderFeedback.direction == SliderDirection.RIGHT && isCritical ->
                        stringResource(R.string.ringing_slide_right_hold_hint)
                    isCritical ->
                        stringResource(R.string.ringing_critical_slide_hint, snoozeUntilFormatted)
                    else ->
                        stringResource(R.string.ringing_slide_or_tap_snooze_until, snoozeUntilFormatted)
                }

                val hintColor by animateColorAsState(
                    targetValue = when {
                        sliderFeedback.isReadyToRelease -> palette.readyBg
                        sliderFeedback.isCountingDown -> palette.onSurface
                        sliderFeedback.direction == SliderDirection.LEFT -> palette.tertiary
                        sliderFeedback.direction == SliderDirection.RIGHT -> palette.primaryBright
                        else -> palette.onSurfaceVariant
                    },
                    animationSpec = ExpressiveMotion.fastEffects(),
                    label = "ringingHintColor",
                )

                Text(
                    text = hintText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = hintColor,
                    textAlign = TextAlign.Center,
                )

                DualDragAlarmSlider(
                    instanceKey = alert.instanceId,
                    snoozeMinutes = snoozeMinutes,
                    palette = palette,
                    isCritical = isCritical,
                    onFeedbackChanged = { sliderFeedback = it },
                    onSnooze = safeSnooze,
                    onDismiss = safeDismiss,
                )
            }
        }
    }
}

@Composable
private fun DualDragAlarmSlider(
    instanceKey: String,
    snoozeMinutes: Int,
    palette: RingingPalette,
    isCritical: Boolean,
    onFeedbackChanged: (SliderFeedbackState) -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentOnSnooze by rememberUpdatedState(onSnooze)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnFeedback by rememberUpdatedState(onFeedbackChanged)

    val offsetX = remember(instanceKey) { Animatable(0f) }
    var isDragging by remember(instanceKey) { mutableStateOf(false) }
    var isCountingDown by remember(instanceKey) { mutableStateOf(false) }
    var remainingFraction by remember(instanceKey) { mutableFloatStateOf(1f) }
    var isReadyToRelease by remember(instanceKey) { mutableStateOf(false) }
    var countdownJob by remember(instanceKey) { mutableStateOf<Job?>(null) }

    DisposableEffect(instanceKey) {
        onDispose {
            countdownJob?.cancel()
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
        if (isCritical) R.string.cd_drag_critical_handle else R.string.cd_drag_alarm_handle,
    )

    val readyScale by animateFloatAsState(
        targetValue = if (isReadyToRelease) 1.08f else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "readyPuckScale",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(puckSize),
        contentAlignment = Alignment.Center,
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val puckSizePx = with(density) { puckSize.toPx() }
        val maxOffsetPx = ((maxWidthPx - puckSizePx) / 2f).coerceAtLeast(1f)
        val snoozeThresholdPx = maxOffsetPx * 0.72f
        val doneThresholdPx = if (isCritical) maxOffsetPx * 0.86f else maxOffsetPx * 0.72f
        val dirDeadzonePx = with(density) { 10.dp.toPx() }

        val currentOffset = offsetX.value
        val dragFraction = (abs(currentOffset) / doneThresholdPx).coerceIn(0f, 1f)
        val leftFraction = (-currentOffset / snoozeThresholdPx).coerceIn(0f, 1f)
        val rightFraction = (currentOffset / doneThresholdPx).coerceIn(0f, 1f)

        fun stopCountdown() {
            countdownJob?.cancel()
            countdownJob = null
            isCountingDown = false
            remainingFraction = 1f
            isReadyToRelease = false
        }

        LaunchedEffect(currentOffset, isDragging, isCountingDown, remainingFraction, isReadyToRelease) {
            val dir = when {
                !isDragging && abs(currentOffset) < dirDeadzonePx -> SliderDirection.IDLE
                currentOffset < -dirDeadzonePx -> SliderDirection.LEFT
                currentOffset > dirDeadzonePx -> SliderDirection.RIGHT
                else -> SliderDirection.IDLE
            }
            currentOnFeedback(
                SliderFeedbackState(
                    direction = dir,
                    crossedSnooze = currentOffset <= -snoozeThresholdPx,
                    crossedDone = currentOffset >= doneThresholdPx,
                    isCountingDown = isCountingDown,
                    remainingFraction = remainingFraction,
                    isReadyToRelease = isReadyToRelease,
                ),
            )
        }

        // Translucent pill rail centered behind the floating puck
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(railHeight)
                .clip(CircleShape)
                .background(palette.railBg)
                .border(BorderStroke(1.dp, palette.railBorder), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Directional glow + Critical Done full-rail reverse countdown bar
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        when {
                            isReadyToRelease -> {
                                drawRect(color = palette.readyRailBg)
                            }
                            isCountingDown -> {
                                val barWidth = size.width * remainingFraction.coerceIn(0f, 1f)
                                drawRect(
                                    color = palette.countdownRailBg,
                                    topLeft = Offset(size.width - barWidth, 0f),
                                    size = Size(barWidth, size.height),
                                )
                            }
                            rightFraction > 0.04f -> {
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
                            }
                            leftFraction > 0.04f -> {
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
                        }
                    },
            )

            // Left & Right Anchors (single-tap enabled on Level 2; slide-only on Level 3 Critical)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .then(
                            if (!isCritical) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = snoozeContentDesc,
                                    onClick = { currentOnSnooze() },
                                )
                            } else {
                                Modifier
                            },
                        )
                        .semantics { contentDescription = snoozeContentDesc }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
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
                        text = stringResource(R.string.snooze_chip_plus_minutes, snoozeMinutes),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography)
                            .copy(fontFeatureSettings = "tnum"),
                        color = palette.tertiary,
                    )
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .then(
                            if (!isCritical) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = dismissContentDesc,
                                    onClick = { currentOnDismiss() },
                                )
                            } else {
                                Modifier
                            },
                        )
                        .semantics { contentDescription = dismissContentDesc }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .scale(1f + rightFraction * 0.14f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                        color = palette.primaryBright,
                    )
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = palette.primaryBright,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Subtle flanking chevrons that fade away while dragging
            val chevronAlpha = (1f - dragFraction * 1.6f).coerceIn(0f, 1f) * 0.34f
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

        // Floating center puck: Rounded Square (20dp) at rest -> Circle (35dp) toward rail edges
        val puckCorner = (20f + dragFraction * 15f).dp
        val puckShape = RoundedCornerShape(puckCorner)
        val puckBg = when {
            isReadyToRelease -> palette.readyBg
            leftFraction > 0.05f -> lerp(palette.puckDoneBg, palette.puckSnoozeBg, (leftFraction * 1.6f).coerceIn(0f, 1f))
            else -> palette.puckDoneBg
        }
        val puckFg = when {
            isReadyToRelease -> palette.readyFg
            leftFraction > 0.05f -> lerp(palette.puckDoneFg, palette.puckSnoozeFg, (leftFraction * 1.6f).coerceIn(0f, 1f))
            else -> palette.puckDoneFg
        }

        Box(
            modifier = Modifier
                .size(puckSize)
                .semantics {
                    contentDescription = dragContentDesc
                    role = Role.Button
                }
                .pointerInput(instanceKey, isCritical, maxOffsetPx, snoozeThresholdPx, doneThresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        scope.launch { offsetX.stop() }
                        isDragging = true
                        var dragPx = offsetX.value
                        var crossedSnooze = dragPx <= -snoozeThresholdPx
                        var crossedDone = dragPx >= doneThresholdPx

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                val confirmCriticalDone = isCritical && isReadyToRelease
                                isDragging = false
                                stopCountdown()
                                when {
                                    dragPx <= -snoozeThresholdPx -> currentOnSnooze()
                                    confirmCriticalDone -> currentOnDismiss()
                                    !isCritical && dragPx >= doneThresholdPx -> currentOnDismiss()
                                    else -> {
                                        scope.launch {
                                            offsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = ExpressiveMotion.defaultSpatial(),
                                            )
                                        }
                                    }
                                }
                                break
                            }

                            val dx = change.positionChange().x
                            if (dx != 0f) {
                                change.consume()
                                dragPx = (dragPx + dx).coerceIn(-maxOffsetPx, maxOffsetPx)
                                scope.launch { offsetX.snapTo(dragPx) }

                                val nowCrossedSnooze = dragPx <= -snoozeThresholdPx
                                val nowCrossedDone = dragPx >= doneThresholdPx

                                if (nowCrossedSnooze && !crossedSnooze) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (!isCritical && nowCrossedDone && !crossedDone) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }

                                if (isCritical) {
                                    if (nowCrossedDone && !isCountingDown && !isReadyToRelease) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isCountingDown = true
                                        remainingFraction = 1f
                                        countdownJob?.cancel()
                                        countdownJob = scope.launch {
                                            val startMs = System.currentTimeMillis()
                                            while (true) {
                                                val elapsed = System.currentTimeMillis() - startMs
                                                val rem = (1f - elapsed.toFloat() / CRITICAL_HOLD_DURATION_MS.toFloat())
                                                    .coerceIn(0f, 1f)
                                                remainingFraction = rem
                                                if (rem <= 0f) {
                                                    isCountingDown = false
                                                    isReadyToRelease = true
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    break
                                                }
                                                delay(16L)
                                            }
                                        }
                                    } else if (!nowCrossedDone && (isCountingDown || isReadyToRelease)) {
                                        stopCountdown()
                                    }
                                }

                                crossedSnooze = nowCrossedSnooze
                                crossedDone = nowCrossedDone
                            }
                        }
                    }
                }
                .graphicsLayer {
                    translationX = currentOffset
                    scaleX = readyScale
                    scaleY = readyScale
                }
                .shadow(
                    elevation = 10.dp,
                    shape = puckShape,
                    ambientColor = puckBg,
                    spotColor = puckBg,
                )
                .clip(puckShape)
                .background(puckBg),
            contentAlignment = Alignment.Center,
        ) {
            val puckIcon = when {
                isReadyToRelease -> Icons.Rounded.Check
                currentOffset < -dirDeadzonePx -> Icons.Rounded.Snooze
                currentOffset > dirDeadzonePx -> Icons.Rounded.Check
                else -> Icons.Rounded.Alarm
            }
            Icon(
                imageVector = puckIcon,
                contentDescription = null,
                tint = puckFg,
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        rotationZ = if (!isDragging && abs(currentOffset) < 2f) bellRotation else 0f
                    },
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun AlarmRingingScreenPreview() {
    ReminderTheme(darkTheme = true, dynamicColor = false) {
        AlarmRingingScreen(
            alert = ActiveAlert(
                reminderId = "preview-alarm",
                instanceId = "preview-alarm:1",
                title = "Pick up parcel from Omniva",
                notes = "Locker at Pirita Selver (left entrance)\nDoor code: 482 910 · Bring ID",
                level = ReminderLevel.ALARM,
                triggerAtEpochMillis = System.currentTimeMillis(),
                snoozeDurationMinutes = 15,
                isTest = true,
            ),
            onDismiss = {},
            onSnooze = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun CriticalRingingScreenPreview() {
    ReminderTheme(darkTheme = true, dynamicColor = false) {
        AlarmRingingScreen(
            alert = ActiveAlert(
                reminderId = "preview-critical",
                instanceId = "preview-critical:1",
                title = "Call Dr. Kask about blood test results",
                notes = "Clinic reception: +372 605 0600\nAsk for morning slot next week.",
                level = ReminderLevel.CRITICAL,
                triggerAtEpochMillis = System.currentTimeMillis(),
                snoozeDurationMinutes = 10,
                snoozedFromEpochMillis = System.currentTimeMillis() - 15 * 60_000L,
                isTest = true,
            ),
            onDismiss = {},
            onSnooze = {},
        )
    }
}
