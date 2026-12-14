package me.dmitritrofimov.reminder.wear.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.ViewConfigurationCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.runtime.Composable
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
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlertHolder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.wear.R
import me.dmitritrofimov.reminder.wear.WearAppGraph
import me.dmitritrofimov.reminder.wear.alarm.WearAlarmRingingService
import me.dmitritrofimov.reminder.wear.ui.theme.ReminderWearTheme

private val WEAR_SNOOZE_PRESET_MINUTES = listOf(5, 10, 15, 30)
private const val ROTARY_DETENT_PIXELS = 28f

class WearRingingActivity : ComponentActivity() {

    private val _rotaryScrollPixels = MutableSharedFlow<Float>(extraBufferCapacity = 64)
    private val rotaryScrollPixels: SharedFlow<Float> = _rotaryScrollPixels.asSharedFlow()

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        val currentAlert = ActiveAlertHolder.activeAlert.value
        if (currentAlert?.level == ReminderLevel.ALARM &&
            ev.action == MotionEvent.ACTION_SCROLL &&
            ev.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)
        ) {
            val axis = ev.getAxisValue(MotionEvent.AXIS_SCROLL)
            if (axis != 0f) {
                val factor = ViewConfigurationCompat.getScaledVerticalScrollFactor(
                    ViewConfiguration.get(this),
                    this,
                )
                // Negative AXIS_SCROLL = clockwise bezel turn (increase snooze); positive = counter-clockwise
                _rotaryScrollPixels.tryEmit(-axis * factor)
                return true
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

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
                        rotaryScrollPixels = rotaryScrollPixels,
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
                putExtra(WearAlarmRingingService.EXTRA_IS_TEST, alert.isTest)
            }
        }
    }
}

@Composable
private fun WearRingingScreen(
    alert: ActiveAlert,
    rotaryScrollPixels: SharedFlow<Float>,
    onDismiss: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    if (alert.level == ReminderLevel.CRITICAL) {
        WearCriticalRingingScreen(
            alert = alert,
            onDismiss = onDismiss,
            onSnooze = { onSnooze(alert.snoozeDurationMinutes) },
        )
    } else {
        WearAlarmLevelRingingScreen(
            alert = alert,
            rotaryScrollPixels = rotaryScrollPixels,
            onDismiss = onDismiss,
            onSnooze = onSnooze,
        )
    }
}

@Composable
private fun WearAlarmLevelRingingScreen(
    alert: ActiveAlert,
    rotaryScrollPixels: SharedFlow<Float>,
    onDismiss: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    val snoozeOptions = remember(alert.snoozeDurationMinutes) {
        (WEAR_SNOOZE_PRESET_MINUTES + alert.snoozeDurationMinutes.coerceIn(1, 120))
            .distinct()
            .sorted()
    }
    var selectedSnoozeMinutes by remember(alert.instanceId) {
        mutableIntStateOf(alert.snoozeDurationMinutes.coerceIn(1, 120))
    }
    var nowMillis by remember(alert.instanceId) { mutableLongStateOf(System.currentTimeMillis()) }
    var actionSettled by remember(alert.instanceId) { mutableStateOf(false) }

    LaunchedEffect(alert.instanceId) {
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    // Collect Activity-level rotary bezel events (works reliably over lockscreen without Compose focus issues)
    LaunchedEffect(alert.instanceId, snoozeOptions) {
        var accumulator = 0f
        rotaryScrollPixels.collect { delta ->
            val currentIdx = snoozeOptions.indexOf(selectedSnoozeMinutes).coerceAtLeast(0)
            // Clamp strictly at ends (counter-clockwise on first item stays on first; clockwise on last stays on last)
            if ((currentIdx == 0 && delta < 0f) || (currentIdx == snoozeOptions.lastIndex && delta > 0f)) {
                accumulator = 0f
                return@collect
            }
            // Reset immediately on direction reversal so changing direction feels instant
            if (accumulator * delta < 0f) {
                accumulator = 0f
            }
            accumulator += delta
            if (abs(accumulator) >= ROTARY_DETENT_PIXELS) {
                val step = if (accumulator > 0f) 1 else -1
                accumulator = 0f
                val nextIdx = (currentIdx + step).coerceIn(0, snoozeOptions.lastIndex)
                if (nextIdx != currentIdx) {
                    selectedSnoozeMinutes = snoozeOptions[nextIdx]
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }

    val elapsedSeconds = ((nowMillis - alert.triggerAtEpochMillis) / 1_000L).coerceAtLeast(0L)
    val elapsedFormatted = remember(elapsedSeconds) {
        String.format(Locale.US, "%d:%02d", elapsedSeconds / 60L, elapsedSeconds % 60L)
    }
    val timeText = remember(context, alert.triggerAtEpochMillis) {
        val zdt = Instant.ofEpochMilli(alert.triggerAtEpochMillis).atZone(ZoneId.systemDefault())
        val formatter = if (DateFormat.is24HourFormat(context)) {
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        } else {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        }
        zdt.format(formatter)
    }

    val offsetX = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }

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
    val currentOnDismiss by rememberUpdatedState(safeDismiss)
    val currentOnSnooze by rememberUpdatedState(safeSnooze)

    // 3 calm feathered concentric water ripples expanding to the round bezel edge
    val rippleTransition = rememberInfiniteTransition(label = "wearWaterRipples")
    val ripplePhase by rippleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripplePhase",
    )

    val bellTransition = rememberInfiniteTransition(label = "wearOrbBell")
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

    val snoozeContentDesc = stringResource(R.string.cd_snooze_minutes, selectedSnoozeMinutes)
    val dismissContentDesc = stringResource(R.string.cd_dismiss_alarm)
    val dragContentDesc = stringResource(R.string.cd_drag_alarm_handle)

    val orbSize = 54.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val horizontalPadding = 14.dp
        val dragLaneWidthPx = with(density) { (maxWidth - horizontalPadding * 2).toPx() }
        val orbSizePx = with(density) { orbSize.toPx() }
        val maxOffsetPx = ((dragLaneWidthPx - orbSizePx) / 2f).coerceAtLeast(1f)
        val thresholdPx = maxOffsetPx * 0.64f

        val currentOffset = offsetX.value
        val dragFraction = (abs(currentOffset) / thresholdPx).coerceIn(0f, 1f)
        val leftFraction = (-currentOffset / thresholdPx).coerceIn(0f, 1f)
        val rightFraction = (currentOffset / thresholdPx).coerceIn(0f, 1f)

        // Background ambient radial glow + 3 feathered water ripples + glowing left/right bezel arcs
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val glowCenter = Offset(size.width * 0.5f, size.height * 0.44f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colorScheme.primaryContainer.copy(alpha = 0.58f),
                                Color.Black,
                            ),
                            center = glowCenter,
                            radius = size.minDimension * 0.68f,
                        ),
                    )

                    // 3 smooth feathered concentric water ripples reaching the watch bezel
                    val baseRadius = 26.dp.toPx()
                    val maxRadius = size.minDimension * 0.52f
                    val startHalfWidth = 14.dp.toPx()
                    val endHalfWidth = 1.3.dp.toPx()
                    val waves = listOf(
                        0.00f to colorScheme.primary,
                        (1f / 3f) to lerp(colorScheme.primary, colorScheme.tertiary, 0.35f),
                        (2f / 3f) to colorScheme.primary,
                    )
                    waves.forEach { (offset, baseColor) ->
                        val raw = (ripplePhase + offset) % 1f
                        val oneMinus = 1f - raw
                        val eased = 0.6f * raw + 0.4f * (1f - oneMinus * oneMinus)
                        val ringRadius = baseRadius + (maxRadius - baseRadius) * eased
                        val taper = 1f - oneMinus * oneMinus
                        val halfWidth = startHalfWidth + (endHalfWidth - startHalfWidth) * taper
                        val outerRadius = ringRadius + halfWidth
                        val innerRadius = (ringRadius - halfWidth).coerceAtLeast(0f)

                        val fadeIn = (raw / 0.12f).coerceIn(0f, 1f)
                        val fadeOut = oneMinus.pow(1.7f)
                        val peakAlpha = 0.48f * fadeIn * fadeOut
                        if (peakAlpha <= 0.004f || outerRadius <= 0f) return@forEach

                        val innerStop = (innerRadius / outerRadius).coerceIn(0f, 0.96f)
                        val span = 1f - innerStop
                        val crestColor = lerp(baseColor, colorScheme.onPrimaryContainer, 0.28f)

                        val ringBrush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                innerStop to Color.Transparent,
                                (innerStop + span * 0.28f) to baseColor.copy(alpha = peakAlpha * 0.42f),
                                (innerStop + span * 0.56f) to crestColor.copy(alpha = peakAlpha),
                                (innerStop + span * 0.80f) to baseColor.copy(alpha = peakAlpha * 0.34f),
                                1f to Color.Transparent,
                            ),
                            center = glowCenter,
                            radius = outerRadius,
                        )

                        drawCircle(
                            brush = ringBrush,
                            radius = ringRadius,
                            center = glowCenter,
                            style = Stroke(width = halfWidth * 2f),
                        )
                    }

                    // Glowing left & right bezel rim arcs reacting to drag progress
                    val rimInset = 7.dp.toPx()
                    val arcTopLeft = Offset(rimInset, rimInset)
                    val arcSize = Size(size.width - rimInset * 2f, size.height - rimInset * 2f)

                    // Left rim arc (Snooze)
                    val leftStroke = (6.dp + 4.dp * leftFraction).toPx()
                    val leftAlpha = 0.36f + 0.62f * leftFraction
                    if (leftFraction > 0.05f) {
                        drawArc(
                            color = colorScheme.tertiary.copy(alpha = 0.28f * leftFraction),
                            startAngle = 128f,
                            sweepAngle = 78f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = leftStroke + 8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    drawArc(
                        color = colorScheme.tertiary.copy(alpha = leftAlpha),
                        startAngle = 128f,
                        sweepAngle = 78f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = leftStroke, cap = StrokeCap.Round),
                    )

                    // Right rim arc (Dismiss)
                    val rightStroke = (6.dp + 4.dp * rightFraction).toPx()
                    val rightAlpha = 0.44f + 0.54f * rightFraction
                    if (rightFraction > 0.05f) {
                        drawArc(
                            color = colorScheme.primary.copy(alpha = 0.28f * rightFraction),
                            startAngle = 52f,
                            sweepAngle = -78f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = rightStroke + 8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    drawArc(
                        color = colorScheme.primary.copy(alpha = rightAlpha),
                        startAngle = 52f,
                        sweepAngle = -78f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = rightStroke, cap = StrokeCap.Round),
                    )
                },
        )

        // Foreground layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 15.dp, bottom = 11.dp, start = horizontalPadding, end = horizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top header: ALARM · elapsed, large tabular time, title
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ringing_alarm_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = elapsedFormatted,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = if (timeText.length <= 5) 36.sp else 28.sp,
                        lineHeight = if (timeText.length <= 5) 38.sp else 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                )

                Spacer(Modifier.height(2.dp))

                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            // Middle-lower interactive zone: Left Snooze target | Center Draggable Orb | Right Dismiss target
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left anchor: Snooze (single tap works too)
                    Column(
                        modifier = Modifier
                            .size(width = 52.dp, height = 52.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = snoozeContentDesc,
                                onClick = { currentOnSnooze() },
                            )
                            .semantics { contentDescription = snoozeContentDesc }
                            .scale(1f + leftFraction * 0.16f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Snooze,
                            contentDescription = null,
                            tint = colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.snooze_anchor_minutes, selectedSnoozeMinutes),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.tertiary,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Right anchor: Dismiss (single tap works too)
                    Column(
                        modifier = Modifier
                            .size(width = 52.dp, height = 52.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = dismissContentDesc,
                                onClick = { currentOnDismiss() },
                            )
                            .semantics { contentDescription = dismissContentDesc }
                            .scale(1f + rightFraction * 0.16f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.action_off_short),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                // Center Floating Draggable Orb
                val orbCorner = (27f - dragFraction * 13f).dp
                val orbShape = RoundedCornerShape(orbCorner)
                val orbBg = lerp(colorScheme.primary, colorScheme.tertiary, leftFraction)
                val orbFg = lerp(colorScheme.onPrimary, colorScheme.onTertiary, leftFraction)

                Box(
                    modifier = Modifier
                        .offset { IntOffset(currentOffset.roundToInt(), 0) }
                        .size(orbSize)
                        .shadow(elevation = 8.dp, shape = orbShape, clip = false)
                        .clip(orbShape)
                        .background(orbBg)
                        .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.28f)), orbShape)
                        .semantics {
                            contentDescription = dragContentDesc
                            role = Role.Button
                        }
                        .pointerInput(maxOffsetPx, thresholdPx) {
                            var dragPx = 0f
                            var crossedThreshold = false

                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    dragPx = offsetX.value
                                    crossedThreshold = abs(dragPx) >= thresholdPx
                                    scope.launch { offsetX.stop() }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragPx = (dragPx + dragAmount).coerceIn(-maxOffsetPx, maxOffsetPx)
                                    val nowCrossed = abs(dragPx) >= thresholdPx
                                    if (nowCrossed && !crossedThreshold) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    crossedThreshold = nowCrossed
                                    scope.launch { offsetX.snapTo(dragPx) }
                                },
                                onDragEnd = {
                                    isDragging = false
                                    when {
                                        dragPx >= thresholdPx -> currentOnDismiss()
                                        dragPx <= -thresholdPx -> currentOnSnooze()
                                        else -> {
                                            scope.launch {
                                                offsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
                                                )
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    isDragging = false
                                    scope.launch {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
                                        )
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = orbFg,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                rotationZ = if (isDragging) 0f else bellRotation
                            },
                    )
                }
            }

            // Bottom 6 o'clock quick snooze chips (controlled via tap OR rotary bezel!)
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                snoozeOptions.forEach { minutes ->
                    val selected = minutes == selectedSnoozeMinutes
                    val chipBg by animateColorAsState(
                        targetValue = if (selected) colorScheme.tertiaryContainer else Color.Transparent,
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
                        label = "wearSnoozeBg_$minutes",
                    )
                    val chipFg by animateColorAsState(
                        targetValue = if (selected) colorScheme.onTertiaryContainer else colorScheme.onSurfaceVariant,
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
                        label = "wearSnoozeFg_$minutes",
                    )

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chipBg)
                            .clickable(
                                role = Role.RadioButton,
                                onClick = {
                                    if (selectedSnoozeMinutes != minutes) {
                                        selectedSnoozeMinutes = minutes
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = minutes.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = chipFg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WearCriticalRingingScreen(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "wearCriticalPulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val accent = Color(0xFFFF5449)
    val topBg = accent.copy(alpha = pulseAlpha * 0.6f)
    val timeText = remember(alert.triggerAtEpochMillis) {
        Instant.ofEpochMilli(alert.triggerAtEpochMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topBg, Color.Black)))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.ringing_critical_badge),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFB4AB),
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = timeText,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = alert.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(10.dp))

            WearHoldToDismissButton(
                accent = accent,
                onConfirmed = onDismiss,
            )

            Spacer(Modifier.height(6.dp))

            FilledTonalButton(
                onClick = onSnooze,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Rounded.Snooze, contentDescription = null) },
                label = { Text(stringResource(R.string.action_snooze_short, alert.snoozeDurationMinutes)) },
            )
        }
    }
}

@Composable
private fun WearHoldToDismissButton(
    accent: Color,
    holdDurationMillis: Long = 1_500L,
    onConfirmed: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var progress by remember { mutableFloatStateOf(0f) }
    var holding by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .pointerInput(onConfirmed) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        var job: Job? = null
                        var completed = false
                        job = scope.launch {
                            val start = System.currentTimeMillis()
                            while (true) {
                                val elapsed = System.currentTimeMillis() - start
                                val p = (elapsed.toFloat() / holdDurationMillis.toFloat()).coerceIn(0f, 1f)
                                progress = p
                                if (p >= 1f) {
                                    completed = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onConfirmed()
                                    break
                                }
                                delay(16L)
                            }
                        }
                        tryAwaitRelease()
                        holding = false
                        job.cancel()
                        if (!completed) {
                            progress = 0f
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(fraction = progress.coerceAtLeast(if (holding) 0.06f else 0f))
                .background(accent),
        )
        Text(
            text = stringResource(R.string.action_hold_dismiss),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
    }
}
