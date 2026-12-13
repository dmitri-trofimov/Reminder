package me.dmitritrofimov.reminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.permissions.PermissionChecklistState

@Composable
fun SetupChecklistCard(
    state: PermissionChecklistState,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenDnd: () -> Unit,
    onOpenBattery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp), // CornerExtraLarge
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_card_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.setup_card_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))

            PermissionChecklistRows(
                state = state,
                showGrantedRows = false,
                onRequestNotifications = onRequestNotifications,
                onOpenExactAlarm = onOpenExactAlarm,
                onOpenFullScreen = onOpenFullScreen,
                onOpenDnd = onOpenDnd,
                onOpenBattery = onOpenBattery,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsSheet(
    state: PermissionChecklistState,
    onDismiss: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenDnd: () -> Unit,
    onOpenBattery: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.action_permissions),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(
                    if (state.allReady) R.string.setup_all_ready else R.string.setup_card_subtitle,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            PermissionChecklistRows(
                state = state,
                showGrantedRows = true,
                onRequestNotifications = onRequestNotifications,
                onOpenExactAlarm = onOpenExactAlarm,
                onOpenFullScreen = onOpenFullScreen,
                onOpenDnd = onOpenDnd,
                onOpenBattery = onOpenBattery,
            )
        }
    }
}

@Composable
private fun PermissionChecklistRows(
    state: PermissionChecklistState,
    showGrantedRows: Boolean,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenDnd: () -> Unit,
    onOpenBattery: () -> Unit,
) {
    if (showGrantedRows || !state.notificationsGranted) {
        PermissionRow(
            title = stringResource(R.string.perm_notifications_title),
            description = stringResource(R.string.perm_notifications_desc),
            granted = state.notificationsGranted,
            onAction = onRequestNotifications,
        )
    }
    if (showGrantedRows || !state.exactAlarmsGranted) {
        PermissionRow(
            title = stringResource(R.string.perm_exact_alarm_title),
            description = stringResource(R.string.perm_exact_alarm_desc),
            granted = state.exactAlarmsGranted,
            onAction = onOpenExactAlarm,
        )
    }
    if (showGrantedRows || !state.fullScreenIntentGranted) {
        PermissionRow(
            title = stringResource(R.string.perm_fullscreen_title),
            description = stringResource(R.string.perm_fullscreen_desc),
            granted = state.fullScreenIntentGranted,
            onAction = onOpenFullScreen,
        )
    }
    if (showGrantedRows || !state.dndBypassGranted) {
        PermissionRow(
            title = stringResource(R.string.perm_dnd_title),
            description = stringResource(R.string.perm_dnd_desc),
            granted = state.dndBypassGranted,
            onAction = onOpenDnd,
        )
    }
    if (showGrantedRows || !state.batteryUnrestricted) {
        PermissionRow(
            title = stringResource(R.string.perm_battery_title),
            description = stringResource(R.string.perm_battery_desc),
            granted = state.batteryUnrestricted,
            onAction = onOpenBattery,
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit,
) {
    Surface(
        // Optical roundness: outer CornerExtraLarge (28dp) - padding (16dp) = CornerMedium (12dp)
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!granted) {
                FilledTonalButton(onClick = onAction) {
                    Text(stringResource(R.string.action_grant))
                }
            } else {
                Text(
                    text = stringResource(R.string.action_granted),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
