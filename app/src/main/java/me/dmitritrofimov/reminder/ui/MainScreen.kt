package me.dmitritrofimov.reminder.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.permissions.PermissionChecklistState
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.ui.theme.ExpressiveMotion
import me.dmitritrofimov.reminder.ui.theme.ExpressiveTypography

enum class ReminderFilter {
    ALL,
    ACTIVE,
    STANDARD,
    URGENT,
    CRITICAL,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    reminders: List<Reminder>,
    permissions: PermissionChecklistState,
    snackbarHostState: SnackbarHostState,
    onCreateClick: () -> Unit,
    onEditReminder: (Reminder) -> Unit,
    onToggleReminder: (Reminder, Boolean) -> Unit,
    onDeleteReminder: (Reminder) -> Unit,
    onOpenSilentPreviewSheet: () -> Unit,
    onOpenTestSheet: () -> Unit,
    onOpenPermissionsSheet: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenDnd: () -> Unit,
    onOpenBattery: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val fabExpanded by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 96
        }
    }
    var filter by remember { mutableStateOf(ReminderFilter.ALL) }

    val filtered = remember(reminders, filter) {
        when (filter) {
            ReminderFilter.ALL -> reminders
            ReminderFilter.ACTIVE -> reminders.filter { it.enabled }
            ReminderFilter.STANDARD -> reminders.filter { it.level == ReminderLevel.STANDARD }
            ReminderFilter.URGENT -> reminders.filter { it.level == ReminderLevel.URGENT }
            ReminderFilter.CRITICAL -> reminders.filter { it.level == ReminderLevel.CRITICAL }
        }
    }

    val upcoming = remember(filtered) { filtered.filter { it.enabled } }
    val inactive = remember(filtered) { filtered.filter { !it.enabled } }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                ExpressiveSnackbar(
                    data = data,
                    isVisible = snackbarHostState.currentSnackbarData == data,
                )
            }
        },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.title_reminders),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onOpenSilentPreviewSheet) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.action_silent_preview_alerts),
                        )
                    }
                    IconButton(onClick = onOpenTestSheet) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = stringResource(R.string.action_test_alerts),
                        )
                    }
                    if (!permissions.coreReady) {
                        // Single tonal trailing button when setup needs attention (M3 Expressive App Bar rule)
                        FilledTonalIconButton(
                            onClick = onOpenPermissionsSheet,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = stringResource(R.string.action_permissions),
                            )
                        }
                    } else {
                        IconButton(onClick = onOpenPermissionsSheet) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = stringResource(R.string.action_permissions),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateClick,
                expanded = fabExpanded,
                shape = FloatingActionButtonDefaults.extendedFabShape, // CornerLarge (16dp)
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.action_add_reminder),
                        style = ExpressiveTypography.titleMediumEmphasized(MaterialTheme.typography),
                    )
                },
            )
        },
    ) { innerPadding ->
        val spatialSpring = remember { ExpressiveMotion.defaultSpatial<IntOffset>() }
        val fadeSpring = remember { ExpressiveMotion.defaultEffects<Float>() }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Setup checklist card — auto-hides once core permissions are granted
            if (!permissions.coreReady) {
                item(key = "setup_checklist") {
                    SetupChecklistCard(
                        state = permissions,
                        onRequestNotifications = onRequestNotifications,
                        onOpenExactAlarm = onOpenExactAlarm,
                        onOpenFullScreen = onOpenFullScreen,
                        onOpenDnd = onOpenDnd,
                        onOpenBattery = onOpenBattery,
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .animateItem(
                                fadeInSpec = fadeSpring,
                                placementSpec = spatialSpring,
                                fadeOutSpec = fadeSpring,
                            ),
                    )
                }
            }

            if (reminders.isEmpty()) {
                item(key = "empty_state") {
                    EmptyRemindersState(
                        onCreateClick = onCreateClick,
                        modifier = Modifier.animateItem(
                            fadeInSpec = fadeSpring,
                            placementSpec = spatialSpring,
                            fadeOutSpec = fadeSpring,
                        ),
                    )
                }
            } else {
                // Filter chips placed outside the segmented reminder groups
                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val chips = listOf(
                            ReminderFilter.ALL to R.string.filter_all,
                            ReminderFilter.ACTIVE to R.string.filter_active,
                            ReminderFilter.STANDARD to R.string.filter_standard,
                            ReminderFilter.URGENT to R.string.filter_urgent,
                            ReminderFilter.CRITICAL to R.string.filter_critical,
                        )
                        for ((f, labelRes) in chips) {
                            val selected = filter == f
                            FilterChip(
                                selected = selected,
                                onClick = { filter = f },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize), // 18dp
                                        )
                                    }
                                } else {
                                    null
                                },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }

                if (upcoming.isNotEmpty()) {
                    item(key = "header_upcoming") {
                        Text(
                            text = stringResource(R.string.section_upcoming),
                            style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
                        )
                    }
                    itemsIndexed(items = upcoming, key = { _, item -> item.id }) { index, reminder ->
                        SegmentedReminderListItem(
                            reminder = reminder,
                            isFirst = index == 0,
                            isLast = index == upcoming.lastIndex,
                            onClick = { onEditReminder(reminder) },
                            onToggle = { enabled -> onToggleReminder(reminder, enabled) },
                            onDelete = { onDeleteReminder(reminder) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = fadeSpring,
                                placementSpec = spatialSpring,
                                fadeOutSpec = fadeSpring,
                            ),
                        )
                    }
                }

                if (inactive.isNotEmpty()) {
                    item(key = "header_inactive") {
                        Text(
                            text = stringResource(R.string.section_inactive),
                            style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp),
                        )
                    }
                    itemsIndexed(items = inactive, key = { _, item -> item.id }) { index, reminder ->
                        SegmentedReminderListItem(
                            reminder = reminder,
                            isFirst = index == 0,
                            isLast = index == inactive.lastIndex,
                            onClick = { onEditReminder(reminder) },
                            onToggle = { enabled -> onToggleReminder(reminder, enabled) },
                            onDelete = { onDeleteReminder(reminder) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = fadeSpring,
                                placementSpec = spatialSpring,
                                fadeOutSpec = fadeSpring,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * M3 Expressive Segmented List item (`ContainerShape = CornerLarge 16dp` outer corners,
 * `ItemContainerExpressiveShape = CornerExtraSmall 4dp` inner corners, `2dp` item gap).
 * Uses tone-based surface roles and M3 effects springs instead of card opacity dimming.
 */
@Composable
private fun SegmentedReminderListItem(
    reminder: Reminder,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val displayInstant = reminder.snoozedUntilEpochMillis ?: reminder.triggerAtEpochMillis

    val outerRadius = 16.dp // CornerLarge
    val innerRadius = 4.dp // CornerExtraSmall
    val itemShape = RoundedCornerShape(
        topStart = if (isFirst) outerRadius else innerRadius,
        topEnd = if (isFirst) outerRadius else innerRadius,
        bottomStart = if (isLast) outerRadius else innerRadius,
        bottomEnd = if (isLast) outerRadius else innerRadius,
    )

    val effectsSpec = remember { ExpressiveMotion.defaultEffects<Color>() }
    val targetContainerColor = when {
        !reminder.enabled -> MaterialTheme.colorScheme.surfaceContainerLowest
        reminder.level == ReminderLevel.CRITICAL -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = effectsSpec,
        label = "reminderItemContainer",
    )

    val primaryTextColor by animateColorAsState(
        targetValue = if (reminder.enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = effectsSpec,
        label = "reminderItemText",
    )

    Surface(
        onClick = onClick,
        shape = itemShape,
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = ReminderFormatters.formatTime(displayInstant),
                        style = ExpressiveTypography.displaySmallClockEmphasized(MaterialTheme.typography),
                        color = primaryTextColor,
                    )
                    LevelBadge(level = reminder.level, enabled = reminder.enabled)
                }

                Switch(
                    checked = reminder.enabled,
                    onCheckedChange = onToggle,
                    thumbContent = if (reminder.enabled) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize), // 16dp
                            )
                        }
                    } else {
                        null
                    },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = reminder.title,
                    style = ExpressiveTypography.titleLargeEmphasized(MaterialTheme.typography),
                    color = primaryTextColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (reminder.notes.isNotBlank()) {
                    Text(
                        text = reminder.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = ReminderFormatters.formatDate(reminder.triggerAtEpochMillis),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (reminder.recurrence.isRecurring) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = ReminderFormatters.formatRecurrence(context, reminder.recurrence),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val snoozedUntil = reminder.snoozedUntilEpochMillis
                    if (snoozedUntil != null && reminder.enabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Snooze,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = stringResource(
                                    R.string.snoozed_until,
                                    ReminderFormatters.formatTime(snoozedUntil),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }

                // Standard M3 IconButton guarantees 48dp x 48dp minimum touch target
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_reminder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LevelBadge(level: ReminderLevel, enabled: Boolean) {
    val (bg, fg, icon, labelRes) = when {
        !enabled -> Quad(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            when (level) {
                ReminderLevel.STANDARD -> Icons.Rounded.Notifications
                ReminderLevel.URGENT -> Icons.Rounded.Alarm
                ReminderLevel.CRITICAL -> Icons.Rounded.Warning
            },
            when (level) {
                ReminderLevel.STANDARD -> R.string.level_standard_short
                ReminderLevel.URGENT -> R.string.level_urgent_short
                ReminderLevel.CRITICAL -> R.string.level_critical_short
            },
        )
        level == ReminderLevel.STANDARD -> Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.Notifications,
            R.string.level_standard_short,
        )
        level == ReminderLevel.URGENT -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.Alarm,
            R.string.level_urgent_short,
        )
        else -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.Warning,
            R.string.level_critical_short,
        )
    }

    Surface(
        shape = CircleShape, // CornerFull badge pill
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                text = stringResource(labelRes),
                style = ExpressiveTypography.labelMediumEmphasized(MaterialTheme.typography),
                color = fg,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun EmptyRemindersState(
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp), // CornerExtraLarge
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.empty_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            // Standard M3 Button defaults to CornerFull (pill)
            Button(onClick = onCreateClick) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.empty_cta),
                    style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                )
            }
        }
    }
}

@Composable
private fun ExpressiveSnackbar(
    data: SnackbarData,
    isVisible: Boolean,
) {
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { 48.dp.toPx() } }
    val exitOffsetPx = remember(density) { with(density) { 24.dp.toPx() } }
    val offsetY = remember(data) { Animatable(enterOffsetPx) }
    val enterSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val exitSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    LaunchedEffect(data, isVisible) {
        if (isVisible) {
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = enterSpec,
            )
        } else {
            offsetY.animateTo(
                targetValue = exitOffsetPx,
                animationSpec = exitSpec,
            )
        }
    }

    Snackbar(
        snackbarData = data,
        modifier = Modifier.graphicsLayer { translationY = offsetY.value },
    )
}
