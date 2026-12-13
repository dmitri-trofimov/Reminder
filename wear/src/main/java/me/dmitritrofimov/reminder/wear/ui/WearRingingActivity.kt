package me.dmitritrofimov.reminder.wear.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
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

class WearRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                val scope = rememberCoroutineScope()

                LaunchedEffect(activeAlert) {
                    if (activeAlert == null) {
                        finish()
                    }
                }

                activeAlert?.let { alert ->
                    WearRingingScreen(
                        alert = alert,
                        onDismiss = {
                            scope.launch {
                                graph.coordinator.userDismiss(
                                    reminderId = alert.reminderId,
                                    instanceId = alert.instanceId,
                                    firedAtEpochMillis = alert.triggerAtEpochMillis,
                                    isTest = alert.isTest,
                                )
                                finish()
                            }
                        },
                        onSnooze = {
                            scope.launch {
                                graph.coordinator.userSnooze(
                                    reminderId = alert.reminderId,
                                    instanceId = alert.instanceId,
                                    customMinutes = alert.snoozeDurationMinutes,
                                    isTest = alert.isTest,
                                )
                                finish()
                            }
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
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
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
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val isCritical = alert.level == ReminderLevel.CRITICAL
    val transition = rememberInfiniteTransition(label = "wearPulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isCritical) 550 else 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val accent = if (isCritical) Color(0xFFFF5449) else MaterialTheme.colorScheme.primary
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
                text = stringResource(
                    if (isCritical) R.string.ringing_critical_badge else R.string.ringing_alarm_badge,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (isCritical) Color(0xFFFFB4AB) else MaterialTheme.colorScheme.primary,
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

            if (isCritical) {
                WearHoldToDismissButton(
                    accent = accent,
                    onConfirmed = onDismiss,
                )
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.Black,
                    ),
                    icon = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null) },
                    label = { Text(stringResource(R.string.action_dismiss)) },
                )
            }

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
