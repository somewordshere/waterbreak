package com.example.fitbitdrinkingapp

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.isInputValid
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.fitbitdrinkingapp.ui.theme.FitBitDrinkingAppTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private enum class ReminderDialog { GOAL, DRINK, START_TIME, END_TIME }

/** M3 expanded window width, where the hero and settings sit side by side. */
private val EXPANDED_WIDTH = 840.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderScreen(
    today: LocalDate,
    hydration: DailyHydration,
    profile: BodyProfile,
    health: HealthState,
    onConnectHealth: () -> Unit,
    onSetGoal: (goalMl: Int, profile: BodyProfile?) -> Unit,
    onLogDrink: (Int) -> Unit,
    onUndoDrink: () -> Unit,
    schedule: ReminderSchedule,
    nextReminder: Instant?,
    fitbitAvailability: FitbitAvailability,
    onToggle: (Boolean) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onChangeTime: (Boolean, LocalTime) -> Unit,
    onFitbitSetup: () -> Unit,
    onTest: suspend () -> Boolean
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Large text gets a taller app bar, because a small one can't grow or wrap its headline.
    val tallAppBar = LocalDensity.current.fontScale > 1.3f
    val scrollBehavior = if (tallAppBar) {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    } else {
        TopAppBarDefaults.pinnedScrollBehavior()
    }
    val testSent = stringResource(R.string.test_sent)
    val testFailed = stringResource(R.string.test_failed)
    var sendingTest by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<ReminderDialog?>(null) }
    val colors = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.surfaceContainer,
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            val title = @Composable {
                val brand = MaterialTheme.typography.titleLargeEmphasized
                Text(
                    stringResource(R.string.app_name),
                    style = LocalTextStyle.current.copy(
                        fontFamily = brand.fontFamily,
                        fontWeight = brand.fontWeight
                    ),
                    modifier = Modifier.semantics { heading() }
                )
            }
            val subtitle = @Composable { Text(dateFormatter().format(today)) }
            val actions: @Composable RowScope.() -> Unit = {
                GoalButton(hasGoal = hydration.goalMl != null) { dialog = ReminderDialog.GOAL }
            }
            val appBarColors = TopAppBarDefaults.topAppBarColors(
                containerColor = colors.surfaceContainer,
                scrolledContainerColor = colors.surfaceContainerHighest
            )
            if (tallAppBar) {
                MediumFlexibleTopAppBar(
                    title = title,
                    subtitle = subtitle,
                    actions = actions,
                    colors = appBarColors,
                    scrollBehavior = scrollBehavior
                )
            } else {
                TopAppBar(
                    title = title,
                    subtitle = subtitle,
                    actions = actions,
                    colors = appBarColors,
                    scrollBehavior = scrollBehavior
                )
            }
        }
    ) { insets ->
        val hero = @Composable { modifier: Modifier ->
            HydrationHero(
                hydration = hydration,
                onLogDrink = onLogDrink,
                onEnterAmount = { dialog = ReminderDialog.DRINK },
                onUndoDrink = onUndoDrink,
                modifier = modifier
            )
        }
        val settings = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(28.dp)) {
                ReminderSection(
                    schedule = schedule,
                    goalReached = hydration.goalReached,
                    nextReminder = nextReminder,
                    fitbitReady = fitbitAvailability == FitbitAvailability.READY,
                    onToggle = onToggle,
                    onIntervalChange = onIntervalChange,
                    onEditTime = { isStart ->
                        dialog = if (isStart) ReminderDialog.START_TIME else ReminderDialog.END_TIME
                    }
                )
                FitbitSection(
                    availability = fitbitAvailability,
                    sendingTest = sendingTest,
                    onSetup = onFitbitSetup,
                    onTest = {
                        if (!sendingTest) {
                            sendingTest = true
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val delivered = try {
                                    onTest()
                                } finally {
                                    sendingTest = false
                                }
                                snackbar.showSnackbar(if (delivered) testSent else testFailed)
                            }
                        }
                    }
                )
            }
        }

        BoxWithConstraints(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        ) {
            val twoPanes = maxWidth >= EXPANDED_WIDTH
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(insets)
            ) {
                if (twoPanes) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.widthIn(max = 1040.dp)
                            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
                    ) {
                        hero(Modifier.weight(1f))
                        settings(Modifier.weight(1f))
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                        modifier = Modifier.widthIn(max = 600.dp)
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                    ) {
                        hero(Modifier)
                        settings(Modifier)
                    }
                }
            }
        }
    }

    val dismissDialog = { dialog = null }
    when (dialog) {
        ReminderDialog.GOAL -> HydrationGoalSheet(
            goalMl = hydration.goalMl,
            profile = profile,
            health = health,
            currentYear = today.year,
            onConnectHealth = onConnectHealth,
            onSave = onSetGoal,
            onDismiss = dismissDialog
        )
        ReminderDialog.DRINK -> LogAmountSheet(
            onLog = onLogDrink,
            onDismiss = dismissDialog
        )
        ReminderDialog.START_TIME, ReminderDialog.END_TIME -> {
            val isStart = dialog == ReminderDialog.START_TIME
            ScheduleTimeDialog(
                isStart = isStart,
                schedule = schedule,
                onSave = { time ->
                    onChangeTime(isStart, time)
                    dismissDialog()
                },
                onDismiss = dismissDialog
            )
        }
        null -> Unit
    }
}

@Composable
private fun GoalButton(hasGoal: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.padding(end = 12.dp)
    ) {
        Icon(
            painterResource(R.drawable.ic_edit),
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize)
        )
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(if (hasGoal) R.string.edit_goal else R.string.set_goal), maxLines = 1)
    }
}

@Composable
private fun ReminderSection(
    schedule: ReminderSchedule,
    goalReached: Boolean,
    nextReminder: Instant?,
    fitbitReady: Boolean,
    onToggle: (Boolean) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onEditTime: (Boolean) -> Unit
) {
    val rows = 3
    Column {
        Section(R.string.schedule) {
            ReminderToggle(
                enabled = schedule.enabled,
                goalReached = goalReached,
                nextReminder = nextReminder,
                fitbitReady = fitbitReady,
                shapes = ListItemDefaults.segmentedShapes(0, rows),
                onToggle = onToggle
            )
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(1, rows),
                colors = segmentColors()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.repeat_every))
                    IntervalChoices(schedule.intervalMinutes, onIntervalChange)
                }
            }
            TimeRange(schedule, onEditTime)
        }
        Footnotes(overnight = schedule.end < schedule.start)
    }
}

@Composable
private fun ReminderToggle(
    enabled: Boolean,
    goalReached: Boolean,
    nextReminder: Instant?,
    fitbitReady: Boolean,
    shapes: ListItemShapes,
    onToggle: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val status = when {
        !enabled -> stringResource(R.string.reminders_off)
        goalReached -> stringResource(R.string.reminders_goal_met)
        !fitbitReady -> stringResource(R.string.reminders_blocked)
        nextReminder == null -> stringResource(R.string.reminders_on)
        else -> {
            val time = timeFormatter(showDay = true)
                .format(nextReminder.atZone(ZoneId.systemDefault()))
            stringResource(R.string.reminders_next, time)
        }
    }
    SegmentedListItem(
        checked = enabled,
        onCheckedChange = {
            haptics.performHapticFeedback(
                if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
            )
            onToggle(it)
        },
        shapes = shapes,
        colors = segmentColors(),
        modifier = Modifier.semantics { role = Role.Switch },
        leadingContent = {
            ShapedIcon(
                R.drawable.ic_notifications_active,
                containerColor = if (enabled) colors.secondary else colors.secondaryContainer,
                contentColor = if (enabled) colors.onSecondary else colors.onSecondaryContainer
            )
        },
        supportingContent = { Text(status) },
        trailingContent = {
            Switch(
                checked = enabled,
                onCheckedChange = null,
                thumbContent = if (enabled) {
                    {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                } else {
                    null
                }
            )
        }
    ) { Text(stringResource(R.string.reminders)) }
}

@Composable
private fun IntervalChoices(selected: Int, onSelect: (Int) -> Unit) {
    ConnectedChoices(
        choices = reminderIntervals.map { minutes ->
            if (minutes % 60 == 0) {
                Choice(
                    minutes,
                    stringResource(R.string.interval_hours, minutes / 60),
                    stringResource(R.string.interval_hours_short, minutes / 60)
                )
            } else {
                Choice(
                    minutes,
                    stringResource(R.string.interval_minutes, minutes),
                    stringResource(R.string.interval_minutes_short, minutes)
                )
            }
        },
        selected = selected,
        onSelect = onSelect
    )
}

@Composable
private fun TimeRange(schedule: ReminderSchedule, onEditTime: (Boolean) -> Unit) {
    val formatter = timeFormatter(showDay = false)
    val start = @Composable { modifier: Modifier, shapes: ListItemShapes ->
        TimeSegment(
            R.string.start_time, schedule.start, formatter, shapes, modifier
        ) { onEditTime(true) }
    }
    val end = @Composable { modifier: Modifier, shapes: ListItemShapes ->
        TimeSegment(
            R.string.end_time, schedule.end, formatter, shapes, modifier
        ) { onEditTime(false) }
    }
    val times = listOf(formatter.format(schedule.start), formatter.format(schedule.end))
    BoxWithConstraints {
        val gap = ListItemDefaults.SegmentedGap
        val sideBySide = labelsFit(
            times,
            MaterialTheme.typography.headlineSmallEmphasized,
            (maxWidth - gap) / 2 - 32.dp
        )
        if (sideBySide) {
            // Splits the last row, so each half keeps only its own outer corner.
            val outer = MaterialTheme.shapes.large
            val inner = MaterialTheme.shapes.extraSmall
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                start(
                    Modifier.weight(1f),
                    ListItemDefaults.shapes(shape = inner.copy(bottomStart = outer.bottomStart))
                )
                end(
                    Modifier.weight(1f),
                    ListItemDefaults.shapes(shape = inner.copy(bottomEnd = outer.bottomEnd))
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                start(Modifier, ListItemDefaults.segmentedShapes(1, 3))
                end(Modifier, ListItemDefaults.segmentedShapes(2, 3))
            }
        }
    }
}

@Composable
private fun TimeSegment(
    @StringRes label: Int,
    time: LocalTime,
    formatter: DateTimeFormatter,
    shapes: ListItemShapes,
    modifier: Modifier,
    onClick: () -> Unit
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = segmentColors(),
        modifier = modifier.semantics { role = Role.Button },
        overlineContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painterResource(
                        if (time.hour in 6..17) R.drawable.ic_light_mode else R.drawable.ic_bedtime
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(stringResource(label))
            }
        }
    ) {
        Text(
            formatter.format(time),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            maxLines = 1
        )
    }
}

@Composable
private fun Footnotes(overnight: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val style = MaterialTheme.typography.bodySmall
            if (overnight) Text(stringResource(R.string.overnight), color = color, style = style)
            Text(stringResource(R.string.schedule_timing), color = color, style = style)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FitbitSection(
    availability: FitbitAvailability,
    sendingTest: Boolean,
    onSetup: () -> Unit,
    onTest: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val description = when (availability) {
        FitbitAvailability.NEEDS_PERMISSION -> R.string.fitbit_permission
        FitbitAvailability.BLUETOOTH_OFF -> R.string.fitbit_bluetooth_off
        FitbitAvailability.NOT_PAIRED -> R.string.fitbit_pairing
        FitbitAvailability.MULTIPLE_TRACKERS -> R.string.fitbit_multiple
        FitbitAvailability.UNSUPPORTED -> R.string.fitbit_unsupported
        FitbitAvailability.READY -> R.string.fitbit_ready
    }
    val setupAction = when (availability) {
        FitbitAvailability.NEEDS_PERMISSION -> R.string.allow_nearby
        FitbitAvailability.BLUETOOTH_OFF, FitbitAvailability.MULTIPLE_TRACKERS ->
            R.string.bluetooth_settings
        FitbitAvailability.NOT_PAIRED -> R.string.check_pairing
        else -> null
    }
    val title = when (availability) {
        FitbitAvailability.READY -> R.string.fitbit_paired
        FitbitAvailability.UNSUPPORTED -> R.string.fitbit_unavailable
        else -> R.string.fitbit_attention
    }
    val ready = availability == FitbitAvailability.READY
    val rows = if (ready || setupAction != null) 2 else 1

    Section(R.string.fitbit_air) {
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(0, rows),
            colors = segmentColors(),
            leadingContent = {
                ShapedIcon(
                    R.drawable.ic_watch,
                    containerColor = if (ready) colors.secondaryContainer else colors.tertiaryFixed,
                    contentColor = if (ready) colors.onSecondaryContainer else colors.onTertiaryFixed
                )
            },
            supportingContent = { Text(stringResource(description)) }
        ) { Text(stringResource(title)) }
        if (setupAction != null) {
            SegmentedListItem(
                onClick = onSetup,
                shapes = ListItemDefaults.segmentedShapes(1, rows),
                colors = ListItemDefaults.segmentedColors(
                    containerColor = colors.tertiaryFixed,
                    contentColor = colors.onTertiaryFixed,
                    trailingContentColor = colors.onTertiaryFixed
                ),
                modifier = Modifier.semantics { role = Role.Button },
                trailingContent = {
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
                }
            ) {
                Text(
                    stringResource(setupAction),
                    style = MaterialTheme.typography.titleMediumEmphasized
                )
            }
        }
        if (ready) {
            SegmentedListItem(
                onClick = onTest,
                shapes = ListItemDefaults.segmentedShapes(1, rows),
                colors = segmentColors(),
                modifier = Modifier.semantics { role = Role.Button },
                leadingContent = {
                    ShapedIcon(
                        R.drawable.ic_vibration,
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer
                    )
                },
                trailingContent = if (sendingTest) {
                    { LoadingIndicator(Modifier.size(40.dp)) }
                } else {
                    null
                }
            ) {
                Text(
                    stringResource(if (sendingTest) R.string.sending_test else R.string.send_test),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Column {
        SectionHeader(stringResource(title))
        Spacer(Modifier.size(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            content()
        }
    }
}

/** The brightest surface, so contained rows lift off the surfaceContainer page. */
@Composable
internal fun segmentColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceBright
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTimeDialog(
    isStart: Boolean,
    schedule: ReminderSchedule,
    onSave: (LocalTime) -> Unit,
    onDismiss: () -> Unit
) {
    val initial = if (isStart) schedule.start else schedule.end
    val opposite = if (isStart) schedule.end else schedule.start
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    )
    val time = LocalTime.of(state.hour, state.minute)
    var keyboardMode by rememberSaveable { mutableStateOf(false) }

    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (isStart) R.string.start_time else R.string.end_time),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(bottom = 20.dp)
            )
        },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = { keyboardMode = !keyboardMode },
                displayMode = if (keyboardMode) {
                    TimePickerDisplayMode.Input
                } else {
                    TimePickerDisplayMode.Picker
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(time) },
                enabled = time != opposite && (!keyboardMode || state.isInputValid),
                shapes = ButtonDefaults.shapes()
            ) { Text(stringResource(R.string.save_time)) }
        }
    ) {
        if (keyboardMode) TimeInput(state = state) else TimePicker(state = state)
        if (time == opposite) {
            Text(
                stringResource(R.string.time_conflict),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun timeFormatter(showDay: Boolean): DateTimeFormatter {
    val use24HourClock = DateFormat.is24HourFormat(LocalContext.current)
    val time = if (use24HourClock) "Hm" else "hm"
    return skeletonFormatter(if (showDay) "EEE$time" else time)
}

@Composable
private fun dateFormatter(): DateTimeFormatter = skeletonFormatter("EEEEMMMMd")

@Composable
internal fun skeletonFormatter(skeleton: String): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, skeleton) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
}

@Preview(name = "In progress", showBackground = true, widthDp = 393, heightDp = 1300)
@Composable
private fun InProgressPreview() = ScreenPreview(
    hydration = DailyHydration(goalMl = 2_450, drinksMl = listOf(250, 500, 500)),
    availability = FitbitAvailability.READY
)

@Preview(name = "Goal reached", showBackground = true, widthDp = 393, heightDp = 1300)
@Composable
private fun GoalReachedPreview() = ScreenPreview(
    hydration = DailyHydration(goalMl = 2_000, drinksMl = listOf(500, 500, 500, 500)),
    availability = FitbitAvailability.READY
)

@Preview(name = "First run, dark", showBackground = true, widthDp = 393, heightDp = 1300)
@Composable
private fun FirstRunPreview() = ScreenPreview(
    hydration = DailyHydration(),
    availability = FitbitAvailability.NEEDS_PERMISSION,
    enabled = false,
    darkTheme = true
)

@Composable
private fun ScreenPreview(
    hydration: DailyHydration,
    availability: FitbitAvailability,
    enabled: Boolean = true,
    darkTheme: Boolean = false
) {
    FitBitDrinkingAppTheme(darkTheme = darkTheme, dynamicColor = false) {
        ReminderScreen(
            today = LocalDate.of(2026, 11, 30),
            hydration = hydration,
            profile = BodyProfile(),
            health = HealthState(),
            onConnectHealth = {},
            onSetGoal = { _, _ -> },
            onLogDrink = {},
            onUndoDrink = {},
            schedule = ReminderSchedule(enabled = enabled),
            nextReminder = Instant.parse("2026-11-30T09:00:00Z"),
            fitbitAvailability = availability,
            onToggle = {},
            onIntervalChange = {},
            onChangeTime = { _, _ -> },
            onFitbitSetup = {},
            onTest = { true }
        )
    }
}
