package me.dmitritrofimov.reminder.ui

import android.app.KeyguardManager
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
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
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
        if (ActiveAlertHolder.activeAlert.value?.level == ReminderLevel.ALARM) {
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
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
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
private fun AlarmRingingScreen(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    if (alert.level == ReminderLevel.CRITICAL) {
        CriticalLevelRingingScreen(
            alert = alert,
            onDismiss = onDismiss,
            onSnooze = { onSnooze(alert.snoozeDurationMinutes) },
        )
    } else {
        AlarmLevelRingingScreen(
            alert = alert,
            onDismiss = onDismiss,
            onSnooze = onSnooze,
        )
    }
}

@Composable
private fun AlarmLevelRingingScreen(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colorScheme = MaterialTheme.colorScheme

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

    val glowColor = colorScheme.primaryContainer
    val surfaceColor = colorScheme.surface

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.56f),
                            surfaceColor,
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
            // Top compact live metadata pill (ALARM · elapsed time)
            Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.18f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ringing_alarm_short),
                        style = ExpressiveTypography.labelMediumEmphasized(MaterialTheme.typography),
                        color = colorScheme.primary,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = elapsedFormatted,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurfaceVariant,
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
                    primaryColor = colorScheme.primary,
                    tertiaryColor = colorScheme.tertiary,
                    crestHighlightColor = colorScheme.onPrimaryContainer,
                    textColor = colorScheme.onSurface,
                )

                Spacer(Modifier.height(14.dp))

                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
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
                            color = colorScheme.onSurfaceVariant,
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
                Text(
                    text = stringResource(R.string.ringing_slide_or_tap_snooze_until, snoozeUntilFormatted),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                DualDragAlarmSlider(
                    snoozeMinutes = selectedSnoozeMinutes,
                    onSnooze = safeSnooze,
                    onDismiss = safeDismiss,
                )

                QuickSnoozeChipRow(
                    options = snoozeOptions,
                    selectedMinutes = selectedSnoozeMinutes,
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
    snoozeMinutes: Int,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentOnSnooze by rememberUpdatedState(onSnooze)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val offsetX = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }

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
    val dragContentDesc = stringResource(R.string.cd_drag_alarm_handle)

    // Outer container sized to puckSize (70dp) with no clipping so the circular puck cleanly overhangs the 58dp rail
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(puckSize),
        contentAlignment = Alignment.Center,
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val puckSizePx = with(density) { puckSize.toPx() }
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
                .background(colorScheme.primary.copy(alpha = 0.08f))
                .border(BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.22f)), CircleShape),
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
                                        colorScheme.primary.copy(alpha = 0.34f * rightFraction),
                                    ),
                                    startX = size.width * 0.25f,
                                    endX = size.width,
                                ),
                            )
                        } else if (leftFraction > 0.04f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        colorScheme.tertiary.copy(alpha = 0.34f * leftFraction),
                                        Color.Transparent,
                                    ),
                                    startX = 0f,
                                    endX = size.width * 0.75f,
                                ),
                            )
                        }
                    },
            )

            // Left & Right tappable anchors
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left anchor: Snooze (tap works immediately too)
                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = snoozeContentDesc,
                            onClick = { currentOnSnooze() },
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
                        tint = colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.snooze_anchor_minutes, snoozeMinutes),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                        color = colorScheme.tertiary,
                    )
                }

                // Right anchor: Dismiss (tap works immediately too)
                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = dismissContentDesc,
                            onClick = { currentOnDismiss() },
                        )
                        .semantics { contentDescription = dismissContentDesc }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .scale(1f + rightFraction * 0.14f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_off_short),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                        color = colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Subtle flanking chevrons that fade away while dragging
            val chevronAlpha = (1f - dragFraction * 1.4f).coerceIn(0f, 1f) * 0.36f
            if (chevronAlpha > 0.01f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(86.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = colorScheme.onSurface.copy(alpha = chevronAlpha),
                        modifier = Modifier.size(18.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colorScheme.onSurface.copy(alpha = chevronAlpha),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Floating center draggable puck (70dp overhanging the 58dp rail; morphs circle -> rounded square)
        val puckCorner = (35f - dragFraction * 17f).dp
        val puckShape = RoundedCornerShape(puckCorner)
        val puckBg = lerp(colorScheme.primary, colorScheme.tertiary, leftFraction)
        val puckFg = lerp(colorScheme.onPrimary, colorScheme.onTertiary, leftFraction)

        Box(
            modifier = Modifier
                .offset { IntOffset(currentOffset.roundToInt(), 0) }
                .size(puckSize)
                .shadow(elevation = 8.dp, shape = puckShape, clip = false)
                .clip(puckShape)
                .background(puckBg)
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
                                            animationSpec = ExpressiveMotion.defaultSpatial(),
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
                                    animationSpec = ExpressiveMotion.defaultSpatial(),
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
                tint = puckFg,
                modifier = Modifier
                    .size(30.dp)
                    .graphicsLayer {
                        rotationZ = if (isDragging) 0f else bellRotation
                    },
            )
        }
    }
}

@Composable
private fun QuickSnoozeChipRow(
    options: List<Int>,
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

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
                targetValue = if (selected) {
                    colorScheme.tertiaryContainer
                } else {
                    colorScheme.primary.copy(alpha = 0.08f)
                },
                animationSpec = ExpressiveMotion.fastEffects(),
                label = "snoozeChipBg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) colorScheme.onTertiaryContainer else colorScheme.onSurfaceVariant,
                animationSpec = ExpressiveMotion.fastEffects(),
                label = "snoozeChipFg",
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) {
                    Color.Transparent
                } else {
                    colorScheme.primary.copy(alpha = 0.16f)
                },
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

@Composable
private fun CriticalLevelRingingScreen(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val context = LocalContext.current
    val transition = rememberInfiniteTransition(label = "criticalRingPulse")
    val pulseScale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )

    val topColor = Color(0xFF4F090F)
    val bottomColor = Color(0xFF140507)
    val accentColor = Color(0xFFFF5449)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.22f),
            ) {
                Text(
                    text = stringResource(R.string.ringing_critical_badge),
                    color = Color(0xFFFFB4AB),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 12.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(156.dp)) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.18f)),
                    )
                    Surface(
                        modifier = Modifier.size(96.dp),
                        shape = CircleShape,
                        color = accentColor,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(46.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = ReminderFormatters.formatTime(context, alert.triggerAtEpochMillis),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 54.sp,
                        lineHeight = 60.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )

                if (alert.notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = alert.notes,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HoldToDismissButton(
                    accentColor = accentColor,
                    onConfirmed = onDismiss,
                )
                Text(
                    text = stringResource(R.string.hint_hold_to_dismiss),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )

                FilledTonalButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(28.dp),
                ) {
                    Icon(Icons.Rounded.Snooze, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_snooze_minutes, alert.snoozeDurationMinutes),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldToDismissButton(
    accentColor: Color,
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
            .height(68.dp)
            .clip(RoundedCornerShape(34.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .pointerInput(onConfirmed) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        var holdJob: Job? = null
                        var completed = false
                        holdJob = scope.launch {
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
                        holdJob.cancel()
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
                .fillMaxWidth(fraction = progress.coerceAtLeast(if (holding) 0.04f else 0f))
                .background(accentColor),
        )

        Text(
            text = stringResource(R.string.action_hold_to_dismiss),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Preview(showBackground = true, widthDp = 392, heightDp = 852)
@Composable
private fun AlarmLevelRingingScreenPreview() {
    ReminderTheme(darkTheme = true, dynamicColor = false) {
        AlarmLevelRingingScreen(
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
