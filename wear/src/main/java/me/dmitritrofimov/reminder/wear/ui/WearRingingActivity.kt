package me.dmitritrofimov.reminder.wear.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Snooze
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlertHolder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.wear.R
import me.dmitritrofimov.reminder.wear.WearAppGraph
import me.dmitritrofimov.reminder.wear.alarm.WearAlarmRingingService
import me.dmitritrofimov.reminder.wear.ui.theme.ReminderWearTheme

private const val WEAR_CRITICAL_HOLD_DURATION_MS = 1_200L
private const val WEAR_RIM_TICK_COUNT = 60

private data class WearRingingPalette(
    val glow: Color,
    val glowAlpha: Float,
    val primary: Color,
    val primaryBright: Color,
    val tertiary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val doneBg: Color,
    val doneFg: Color,
    val doneHalo: Color,
    val snoozeBg: Color,
    val snoozeFg: Color,
    val snoozeBorder: Color,
    val snoozeHalo: Color,
    val readyBg: Color,
    val readyFg: Color,
)

private enum class ActiveOrb {
    NONE,
    SNOOZE,
    DONE,
}

class WearRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val initialAlert = intent?.let { WearAlarmRingingService.extractAlert(it) }
        if (initialAlert != null) {
            ActiveAlertHolder.setActive(initialAlert)
        }

        val graph = WearAppGraph.get(applicationContext)

        setContent {
            ReminderWearTheme {
                val activeAlert by ActiveAlertHolder.activeAlert.collectAsState()

                LaunchedEffect(activeAlert) {
                    if (activeAlert == null) {
                        finish()
                    }
                }

                activeAlert?.let { alert ->
                    WearRingingScreen(
                        alert = alert,
                        onDismiss = {
                            Log.i("ReminderSync", "Wear UI triggered DISMISS instance=${alert.instanceId}")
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
                            Log.i("ReminderSync", "Wear UI triggered SNOOZE (${minutes}m) instance=${alert.instanceId}")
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
                startService(WearAlarmRingingService.createSilenceHeadsUpIntent(this))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        WearAlarmRingingService.extractAlert(intent)?.let { ActiveAlertHolder.setActive(it) }
    }

    companion object {
        fun createIntent(context: Context, alert: ActiveAlert): Intent {
            return Intent(context, WearRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                putExtra(WearAlarmRingingService.EXTRA_REMINDER_ID, alert.reminderId)
                putExtra(WearAlarmRingingService.EXTRA_INSTANCE_ID, alert.instanceId)
                putExtra(WearAlarmRingingService.EXTRA_TITLE, alert.title)
                putExtra(WearAlarmRingingService.EXTRA_NOTES, alert.notes)
                putExtra(WearAlarmRingingService.EXTRA_LEVEL, alert.level.name)
                putExtra(WearAlarmRingingService.EXTRA_TRIGGER_AT, alert.triggerAtEpochMillis)
                putExtra(WearAlarmRingingService.EXTRA_SNOOZE_MIN, alert.snoozeDurationMinutes)
                alert.snoozedFromEpochMillis?.let {
                    putExtra(WearAlarmRingingService.EXTRA_SNOOZED_FROM, it)
                }
                putExtra(WearAlarmRingingService.EXTRA_IS_TEST, alert.isTest)
            }
        }
    }
}

@Composable
private fun rememberWearRingingPalette(isCritical: Boolean): WearRingingPalette {
    val colorScheme = MaterialTheme.colorScheme
    return remember(isCritical, colorScheme) {
        if (isCritical) {
            WearRingingPalette(
                glow = Color(0xFFBA1620),
                glowAlpha = 0.56f,
                primary = Color(0xFFFF6E63),
                primaryBright = Color(0xFFFF897D),
                tertiary = Color(0xFFFFB77C),
                onSurface = Color(0xFFFFF2F0),
                onSurfaceVariant = Color(0xFFDEC2BF),
                doneBg = Color(0xFFD93B36),
                doneFg = Color(0xFFFFF5F4),
                doneHalo = Color(0xFFFF6E63).copy(alpha = 0.48f),
                snoozeBg = Color(0xFF522A16),
                snoozeFg = Color(0xFFFFDCC2),
                snoozeBorder = Color(0xFFFFB77C).copy(alpha = 0.42f),
                snoozeHalo = Color(0xFFFFB77C).copy(alpha = 0.42f),
                readyBg = Color(0xFF7CE8A5),
                readyFg = Color(0xFF06361A),
            )
        } else {
            WearRingingPalette(
                glow = colorScheme.primaryContainer,
                glowAlpha = 0.52f,
                primary = colorScheme.primary,
                primaryBright = colorScheme.onPrimaryContainer,
                tertiary = colorScheme.tertiary,
                onSurface = colorScheme.onSurface,
                onSurfaceVariant = colorScheme.onSurfaceVariant,
                doneBg = colorScheme.primary,
                doneFg = colorScheme.onPrimary,
                doneHalo = colorScheme.primary.copy(alpha = 0.42f),
                snoozeBg = Color(0xFF31253B),
                snoozeFg = colorScheme.onTertiaryContainer,
                snoozeBorder = colorScheme.tertiary.copy(alpha = 0.38f),
                snoozeHalo = colorScheme.tertiary.copy(alpha = 0.38f),
                readyBg = Color(0xFF7CE8A5),
                readyFg = Color(0xFF06361A),
            )
        }
    }
}

private fun formatWearTime(context: Context, epochMillis: Long): String {
    val zdt = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
    val formatter = if (DateFormat.is24HourFormat(context)) {
        DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    }
    return zdt.format(formatter)
}

@Composable
private fun WearRingingScreen(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isCritical = alert.level == ReminderLevel.CRITICAL
    val palette = rememberWearRingingPalette(isCritical = isCritical)
    val snoozeMinutes = alert.snoozeDurationMinutes.coerceIn(1, 120)

    var nowMillis by remember(alert.instanceId) { mutableLongStateOf(System.currentTimeMillis()) }
    var actionSettled by remember(alert.instanceId) { mutableStateOf(false) }

    LaunchedEffect(alert.instanceId) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val currentTimeText = remember(context, nowMillis / 15_000L) {
        formatWearTime(context, nowMillis)
    }
    val snoozedFromText = remember(context, alert.snoozedFromEpochMillis) {
        alert.snoozedFromEpochMillis?.let { formatWearTime(context, it) }
    }
    val snoozeUntilText = remember(context, (nowMillis + snoozeMinutes * 60_000L) / 30_000L) {
        formatWearTime(context, nowMillis + snoozeMinutes * 60_000L)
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
    val currentOnDismiss by rememberUpdatedState(safeDismiss)
    val currentOnSnooze by rememberUpdatedState(safeSnooze)

    // Orb drag state
    val snoozeOffset = remember(alert.instanceId) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val doneOffset = remember(alert.instanceId) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var activeOrb by remember(alert.instanceId) { mutableStateOf(ActiveOrb.NONE) }
    var isOutsideThreshold by remember(alert.instanceId) { mutableStateOf(false) }

    // Tap-nudge affordance for users who tap instead of dragging
    var nudgedOrb by remember(alert.instanceId) { mutableStateOf(ActiveOrb.NONE) }
    var nudgeJob by remember(alert.instanceId) { mutableStateOf<Job?>(null) }

    // Critical Done outer-edge 60-tick reverse countdown (1.2s)
    var isCountingDown by remember(alert.instanceId) { mutableStateOf(false) }
    var remainingFraction by remember(alert.instanceId) { mutableFloatStateOf(1f) }
    var isReadyToRelease by remember(alert.instanceId) { mutableStateOf(false) }
    var countdownJob by remember(alert.instanceId) { mutableStateOf<Job?>(null) }

    DisposableEffect(alert.instanceId) {
        onDispose {
            countdownJob?.cancel()
            nudgeJob?.cancel()
        }
    }

    fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        isCountingDown = false
        remainingFraction = 1f
        isReadyToRelease = false
    }

    // Idle animations: breathing button halos + Critical pulsing watch perimeter
    val idleTransition = rememberInfiniteTransition(label = "wearIdle")
    val haloPhase by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "haloPhase",
    )
    val criticalPulse by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "criticalPulse",
    )

    val infoAlpha by animateFloatAsState(
        targetValue = if (activeOrb != ActiveOrb.NONE) 0.14f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "wearInfoAlpha",
    )

    val orbSize = 54.dp
    val pullRadius = 46.dp
    val tapSlop = 8.dp

    val snoozeContentDesc = stringResource(R.string.cd_drag_snooze_orb, snoozeMinutes)
    val doneContentDesc = stringResource(
        if (isCritical) R.string.cd_drag_critical_done_orb else R.string.cd_drag_done_orb,
    )

    val cueText = when {
        activeOrb == ActiveOrb.DONE && isCritical && isReadyToRelease ->
            stringResource(R.string.ringing_ready_release)
        activeOrb == ActiveOrb.DONE && isCritical && isCountingDown -> {
            val remSec = (remainingFraction * WEAR_CRITICAL_HOLD_DURATION_MS / 1000f).coerceAtLeast(0f)
            stringResource(R.string.ringing_hold_countdown, String.format(Locale.US, "%.1fs", remSec))
        }
        activeOrb == ActiveOrb.DONE && isCritical ->
            stringResource(R.string.ringing_pull_out_hold)
        activeOrb == ActiveOrb.DONE && isOutsideThreshold ->
            stringResource(R.string.ringing_release_done)
        activeOrb == ActiveOrb.DONE ->
            stringResource(R.string.ringing_pull_out_done)
        activeOrb == ActiveOrb.SNOOZE && isOutsideThreshold ->
            stringResource(R.string.ringing_release_snooze, snoozeMinutes)
        activeOrb == ActiveOrb.SNOOZE ->
            stringResource(R.string.ringing_pull_out_snooze, snoozeUntilText)
        nudgedOrb == ActiveOrb.DONE && isCritical ->
            stringResource(R.string.ringing_drag_out_hold_hint)
        nudgedOrb != ActiveOrb.NONE ->
            stringResource(R.string.ringing_drag_out_hint)
        else -> null
    }

    val cueColor = when {
        isReadyToRelease -> palette.readyBg
        isCountingDown -> palette.onSurface
        activeOrb == ActiveOrb.SNOOZE || nudgedOrb == ActiveOrb.SNOOZE -> palette.tertiary
        else -> palette.primaryBright
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val dialDiameterPx = minOf(widthPx, heightPx)
        val dialRadiusPx = dialDiameterPx / 2f
        val centerPx = Offset(widthPx / 2f, heightPx / 2f)

        val orbSizePx = with(density) { orbSize.toPx() }
        val orbRadiusPx = orbSizePx / 2f
        val pullRadiusPx = with(density) { pullRadius.toPx() }
        val tapSlopPx = with(density) { tapSlop.toPx() }
        val maxDistFromCenterPx = (dialRadiusPx - orbRadiusPx - with(density) { 6.dp.toPx() }).coerceAtLeast(1f)

        val snoozeHome = Offset(
            x = centerPx.x - dialRadiusPx * 0.44f,
            y = centerPx.y + dialRadiusPx * 0.48f,
        )
        val doneHome = Offset(
            x = centerPx.x + dialRadiusPx * 0.44f,
            y = centerPx.y + dialRadiusPx * 0.48f,
        )

        val showThresholdOrb = if (activeOrb != ActiveOrb.NONE) activeOrb else nudgedOrb
        val showRimCountdown = isCritical && activeOrb == ActiveOrb.DONE && (isCountingDown || isReadyToRelease)

        // Background glow + Critical pulsing edge + Samsung Pull-Out threshold circle + 60-tick outer-edge countdown
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    // Ambient radial glow
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.glow.copy(alpha = palette.glowAlpha),
                                Color.Black,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.34f),
                            radius = size.minDimension * 0.72f,
                        ),
                    )

                    // Critical pulsing crimson perimeter (yields while the 60-tick countdown takes over the rim)
                    if (isCritical && !showRimCountdown) {
                        val edgeStroke = (2.5.dp + 1.dp * criticalPulse).toPx()
                        val edgeAlpha = 0.38f + 0.50f * criticalPulse
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.72f to Color.Transparent,
                                    1.0f to Color(0xFFD93B36).copy(alpha = 0.24f + 0.24f * criticalPulse),
                                ),
                                center = centerPx,
                                radius = dialRadiusPx,
                            ),
                            radius = dialRadiusPx,
                            center = centerPx,
                        )
                        drawCircle(
                            color = palette.primary.copy(alpha = edgeAlpha),
                            radius = dialRadiusPx - edgeStroke / 2f,
                            center = centerPx,
                            style = Stroke(width = edgeStroke),
                        )
                    }

                    // Samsung Pull-Out threshold ring around active/nudged orb
                    if (showThresholdOrb != ActiveOrb.NONE) {
                        val ringCenter = if (showThresholdOrb == ActiveOrb.SNOOZE) snoozeHome else doneHome
                        val ringColor = if (showThresholdOrb == ActiveOrb.SNOOZE) palette.tertiary else palette.primaryBright
                        val ringAlpha = when {
                            showRimCountdown -> 0.26f
                            activeOrb != ActiveOrb.NONE -> 0.92f
                            else -> 0.80f
                        }
                        val solidRing = activeOrb != ActiveOrb.NONE && isOutsideThreshold && !(isCritical && activeOrb == ActiveOrb.DONE)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.035f),
                            radius = pullRadiusPx,
                            center = ringCenter,
                        )
                        drawCircle(
                            color = ringColor.copy(alpha = ringAlpha),
                            radius = pullRadiusPx,
                            center = ringCenter,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = if (solidRing) null else PathEffect.dashPathEffect(
                                    floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                                ),
                            ),
                        )
                    }

                    // 60-tick full outer-edge reverse countdown (Critical Done: 1.2s, drains clockwise -> Ready Green!)
                    if (showRimCountdown) {
                        val outerR = dialRadiusPx - 3.dp.toPx()
                        val innerR = outerR - 8.dp.toPx()
                        val remainingTicks = if (isReadyToRelease) {
                            WEAR_RIM_TICK_COUNT
                        } else {
                            ceil(remainingFraction * WEAR_RIM_TICK_COUNT).toInt().coerceIn(0, WEAR_RIM_TICK_COUNT)
                        }
                        val startLitIdx = WEAR_RIM_TICK_COUNT - remainingTicks

                        for (i in 0 until WEAR_RIM_TICK_COUNT) {
                            val angleRad = (-90.0 + (i * 360.0) / WEAR_RIM_TICK_COUNT) * PI / 180.0
                            val cosA = cos(angleRad).toFloat()
                            val sinA = sin(angleRad).toFloat()
                            val start = Offset(centerPx.x + innerR * cosA, centerPx.y + innerR * sinA)
                            val end = Offset(centerPx.x + outerR * cosA, centerPx.y + outerR * sinA)

                            val (tickColor, tickWidth) = when {
                                isReadyToRelease -> palette.readyBg to 2.4.dp.toPx()
                                i >= startLitIdx -> {
                                    val isLead = i == startLitIdx
                                    if (isLead) Color(0xFFFFF2F0) to 2.9.dp.toPx()
                                    else palette.primaryBright to 2.1.dp.toPx()
                                }
                                else -> Color(0xFFFFB4AB).copy(alpha = 0.14f) to 1.5.dp.toPx()
                            }

                            drawLine(
                                color = tickColor,
                                start = start,
                                end = end,
                                strokeWidth = tickWidth,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                },
        )

        // Foreground Info Layer: Plain current time + Hero Title + optional 1-2 line note preview
        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(infoAlpha)
                .padding(top = 12.dp, bottom = 84.dp, start = 18.dp, end = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            Text(
                text = currentTimeText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.onSurfaceVariant,
                maxLines = 1,
            )

            if (snoozedFromText != null) {
                Text(
                    text = stringResource(R.string.ringing_snoozed_from, snoozedFromText),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.tertiary,
                    maxLines = 1,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val titleFontSize = if (alert.title.length > 24) 15.5.sp else 18.sp
                val titleLineHeight = if (alert.title.length > 24) 18.5.sp else 21.sp
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = titleFontSize,
                        lineHeight = titleLineHeight,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )

                if (alert.notes.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = alert.notes.lineSequence().firstOrNull().orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                        ),
                        color = palette.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Top Drag / Hold Cue (visible while dragging or right after a short tap)
        if (cueText != null) {
            Text(
                text = cueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = cueColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp, start = 26.dp, end = 26.dp),
            )
        }

        // Left Orb: Snooze (classic omni-directional Samsung pull-out on both Alarm & Critical)
        WearPullOutOrb(
            homeCenter = snoozeHome,
            orbSize = orbSize,
            offset = snoozeOffset.value,
            bgColor = palette.snoozeBg,
            borderColor = palette.snoozeBorder,
            haloColor = palette.snoozeHalo,
            haloPhase = haloPhase,
            showHalo = activeOrb == ActiveOrb.NONE,
            scale = if (activeOrb == ActiveOrb.SNOOZE && isOutsideThreshold) 1.08f else 1f,
            contentDescriptionText = snoozeContentDesc,
            modifier = Modifier.pointerInput(alert.instanceId, snoozeHome, pullRadiusPx, maxDistFromCenterPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    nudgeJob?.cancel()
                    nudgedOrb = ActiveOrb.NONE
                    scope.launch { snoozeOffset.stop() }
                    activeOrb = ActiveOrb.SNOOZE
                    isOutsideThreshold = false

                    var curOffset = snoozeOffset.value
                    var maxMoved = 0f
                    var crossed = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val finalOutside = hypot(curOffset.x, curOffset.y) >= pullRadiusPx
                            val wasTap = maxMoved < tapSlopPx
                            activeOrb = ActiveOrb.NONE
                            isOutsideThreshold = false
                            if (finalOutside) {
                                currentOnSnooze()
                            } else {
                                scope.launch {
                                    snoozeOffset.animateTo(
                                        targetValue = Offset.Zero,
                                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
                                    )
                                }
                                if (wasTap) {
                                    nudgedOrb = ActiveOrb.SNOOZE
                                    nudgeJob?.cancel()
                                    nudgeJob = scope.launch {
                                        val nudgePx = with(density) { -10.dp.toPx() }
                                        snoozeOffset.animateTo(
                                            targetValue = Offset.Zero,
                                            animationSpec = keyframes {
                                                durationMillis = 360
                                                Offset(0f, nudgePx) at 130
                                                Offset(0f, 2f) at 260
                                                Offset.Zero at 360
                                            },
                                        )
                                        delay(550L)
                                        if (nudgedOrb == ActiveOrb.SNOOZE) nudgedOrb = ActiveOrb.NONE
                                    }
                                }
                            }
                            break
                        }

                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            change.consume()
                            val candidate = curOffset + delta
                            val worldPos = snoozeHome + candidate
                            val fromCenter = worldPos - centerPx
                            val distFromCenter = hypot(fromCenter.x, fromCenter.y)
                            curOffset = if (distFromCenter > maxDistFromCenterPx) {
                                val factor = maxDistFromCenterPx / distFromCenter
                                Offset(
                                    x = centerPx.x + fromCenter.x * factor - snoozeHome.x,
                                    y = centerPx.y + fromCenter.y * factor - snoozeHome.y,
                                )
                            } else {
                                candidate
                            }
                            val moved = hypot(curOffset.x, curOffset.y)
                            if (moved > maxMoved) maxMoved = moved
                            val nowOutside = moved >= pullRadiusPx
                            if (nowOutside && !crossed) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            crossed = nowOutside
                            isOutsideThreshold = nowOutside
                            scope.launch { snoozeOffset.snapTo(curOffset) }
                        }
                    }
                }
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Snooze,
                contentDescription = null,
                tint = palette.snoozeFg,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.snooze_anchor_minutes, snoozeMinutes),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.snoozeFg,
                maxLines = 1,
            )
        }

        // Right Orb: Done (Alarm = instant pull-out; Critical = pull-out + 1.2s 60-tick outer-edge countdown -> release)
        val doneOrbBg = if (isReadyToRelease) palette.readyBg else palette.doneBg
        val doneOrbFg = if (isReadyToRelease) palette.readyFg else palette.doneFg

        WearPullOutOrb(
            homeCenter = doneHome,
            orbSize = orbSize,
            offset = doneOffset.value,
            bgColor = doneOrbBg,
            borderColor = null,
            haloColor = palette.doneHalo,
            haloPhase = 1f - haloPhase,
            showHalo = activeOrb == ActiveOrb.NONE,
            scale = when {
                isReadyToRelease -> 1.12f
                activeOrb == ActiveOrb.DONE && isOutsideThreshold -> 1.06f
                else -> 1f
            },
            contentDescriptionText = doneContentDesc,
            modifier = Modifier.pointerInput(alert.instanceId, isCritical, doneHome, pullRadiusPx, maxDistFromCenterPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    nudgeJob?.cancel()
                    nudgedOrb = ActiveOrb.NONE
                    scope.launch { doneOffset.stop() }
                    activeOrb = ActiveOrb.DONE
                    isOutsideThreshold = false

                    var curOffset = doneOffset.value
                    var maxMoved = 0f
                    var crossed = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val finalOutside = hypot(curOffset.x, curOffset.y) >= pullRadiusPx
                            val confirmCritical = isCritical && isReadyToRelease
                            val wasTap = maxMoved < tapSlopPx
                            activeOrb = ActiveOrb.NONE
                            isOutsideThreshold = false
                            stopCountdown()

                            if (confirmCritical || (!isCritical && finalOutside)) {
                                currentOnDismiss()
                            } else {
                                scope.launch {
                                    doneOffset.animateTo(
                                        targetValue = Offset.Zero,
                                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
                                    )
                                }
                                if (wasTap) {
                                    nudgedOrb = ActiveOrb.DONE
                                    nudgeJob?.cancel()
                                    nudgeJob = scope.launch {
                                        val nudgePx = with(density) { -10.dp.toPx() }
                                        doneOffset.animateTo(
                                            targetValue = Offset.Zero,
                                            animationSpec = keyframes {
                                                durationMillis = 360
                                                Offset(0f, nudgePx) at 130
                                                Offset(0f, 2f) at 260
                                                Offset.Zero at 360
                                            },
                                        )
                                        delay(550L)
                                        if (nudgedOrb == ActiveOrb.DONE) nudgedOrb = ActiveOrb.NONE
                                    }
                                }
                            }
                            break
                        }

                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            change.consume()
                            val candidate = curOffset + delta
                            val worldPos = doneHome + candidate
                            val fromCenter = worldPos - centerPx
                            val distFromCenter = hypot(fromCenter.x, fromCenter.y)
                            curOffset = if (distFromCenter > maxDistFromCenterPx) {
                                val factor = maxDistFromCenterPx / distFromCenter
                                Offset(
                                    x = centerPx.x + fromCenter.x * factor - doneHome.x,
                                    y = centerPx.y + fromCenter.y * factor - doneHome.y,
                                )
                            } else {
                                candidate
                            }
                            val moved = hypot(curOffset.x, curOffset.y)
                            if (moved > maxMoved) maxMoved = moved
                            val nowOutside = moved >= pullRadiusPx

                            if (!isCritical) {
                                if (nowOutside && !crossed) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            } else {
                                if (nowOutside && !isCountingDown && !isReadyToRelease) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isCountingDown = true
                                    remainingFraction = 1f
                                    countdownJob?.cancel()
                                    countdownJob = scope.launch {
                                        val startMs = System.currentTimeMillis()
                                        while (true) {
                                            val elapsed = System.currentTimeMillis() - startMs
                                            val rem = (1f - elapsed.toFloat() / WEAR_CRITICAL_HOLD_DURATION_MS.toFloat())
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
                                } else if (!nowOutside && (isCountingDown || isReadyToRelease)) {
                                    stopCountdown()
                                }
                            }

                            crossed = nowOutside
                            isOutsideThreshold = nowOutside
                            scope.launch { doneOffset.snapTo(curOffset) }
                        }
                    }
                }
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = doneOrbFg,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = stringResource(
                    if (isReadyToRelease) R.string.ringing_release_short else R.string.action_done,
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = doneOrbFg,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WearPullOutOrb(
    homeCenter: Offset,
    orbSize: androidx.compose.ui.unit.Dp,
    offset: Offset,
    bgColor: Color,
    borderColor: Color?,
    haloColor: Color,
    haloPhase: Float,
    showHalo: Boolean,
    scale: Float,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val orbSizePx = with(density) { orbSize.toPx() }
    val halfPx = orbSizePx / 2f

    // Non-translating touch container anchored at homeCenter prevents coordinate feedback jitter while dragging
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (homeCenter.x - halfPx).roundToInt(),
                    y = (homeCenter.y - halfPx).roundToInt(),
                )
            }
            .size(orbSize)
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            }
            .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (showHalo) {
            val haloScale = 1.0f + haloPhase * 0.16f
            val haloAlpha = 0.28f + haloPhase * 0.40f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = haloScale
                        scaleY = haloScale
                    }
                    .border(BorderStroke(1.5.dp, haloColor.copy(alpha = haloAlpha)), CircleShape),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = offset.x
                    translationY = offset.y
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = bgColor,
                    spotColor = bgColor,
                )
                .clip(CircleShape)
                .background(bgColor)
                .then(
                    if (borderColor != null) {
                        Modifier.border(BorderStroke(1.5.dp, borderColor), CircleShape)
                    } else {
                        Modifier
                    },
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}
