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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestAlertsSheet(
    silent: Boolean = false,
    onDismiss: () -> Unit,
    onTriggerTest: (ReminderLevel) -> Unit,
) {
    val trailingIcon = if (silent) Icons.Rounded.Visibility else Icons.Rounded.PlayArrow
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (silent) R.string.test_sheet_silent_title else R.string.test_sheet_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(if (silent) R.string.test_sheet_silent_subtitle else R.string.test_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(4.dp))

            TestLevelRow(
                icon = Icons.Rounded.Notifications,
                trailingIcon = trailingIcon,
                title = stringResource(R.string.level_standard_title),
                subtitle = stringResource(R.string.level_standard_desc),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = { onTriggerTest(ReminderLevel.STANDARD) },
            )
            TestLevelRow(
                icon = Icons.Rounded.Alarm,
                trailingIcon = trailingIcon,
                title = stringResource(R.string.level_urgent_title),
                subtitle = stringResource(R.string.level_urgent_desc),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = { onTriggerTest(ReminderLevel.URGENT) },
            )
            TestLevelRow(
                icon = Icons.Rounded.Warning,
                trailingIcon = trailingIcon,
                title = stringResource(R.string.level_critical_title),
                subtitle = stringResource(R.string.level_critical_desc),
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                onClick = { onTriggerTest(ReminderLevel.CRITICAL) },
            )
        }
    }
}

@Composable
private fun TestLevelRow(
    icon: ImageVector,
    trailingIcon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = contentColor)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = contentColor.copy(alpha = 0.82f))
            }
            Icon(trailingIcon, contentDescription = null, tint = contentColor)
        }
    }
}
