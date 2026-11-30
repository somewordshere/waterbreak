package com.example.fitbitdrinkingapp

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.fitbitdrinkingapp.ui.theme.FitBitDrinkingAppTheme
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class SetupStep { WELCOME, HEALTH, DETAILS, GOAL }

/** First-run setup: how the app works, where details come from, and a daily goal. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SetupScreen(
    today: LocalDate,
    goalMl: Int?,
    profile: BodyProfile,
    health: HealthState,
    onConnectHealth: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onFinish: (profile: BodyProfile, goalMl: Int?) -> Unit,
    onSkip: () -> Unit,
    initialStep: SetupStep = SetupStep.WELCOME
) {
    var step by rememberSaveable { mutableStateOf(initialStep) }
    val steps = SetupStep.entries.filter {
        it != SetupStep.HEALTH || health.access != HealthAccess.UNAVAILABLE
    }
    val index = steps.indexOf(step).coerceAtLeast(0)
    fun move(by: Int) {
        step = steps[(index + by).coerceIn(steps.indices)]
    }

    // These live above the steps, so moving back and forth keeps every entry.
    val form = rememberProfileForm(profile, today.year)
    val customGoal = rememberTextFieldState(goalMl?.toString().orEmpty())
    var chosenCustom by rememberSaveable { mutableStateOf(if (goalMl != null) true else null) }
    val custom = chosenCustom ?: (form.estimate == null)
    val selectedGoal = if (custom) customGoal.text.toVolume() else form.estimate

    LaunchedEffect(health.measurements) { form.fillBlanks(health.measurements) }
    BackHandler(enabled = index > 0) { move(-1) }

    val actions: @Composable ColumnScope.(SetupStep) -> Unit = { shown ->
        when (shown) {
            SetupStep.WELCOME -> {
                PrimaryAction(R.string.setup_start, onClick = { move(1) })
                SecondaryAction(R.string.setup_skip, onSkip)
            }
            SetupStep.HEALTH -> HealthActions(health, onConnectHealth) { move(1) }
            SetupStep.DETAILS -> PrimaryAction(
                R.string.setup_continue,
                enabled = form.isValid,
                onClick = { move(1) }
            )
            SetupStep.GOAL -> {
                PrimaryAction(
                    R.string.setup_finish,
                    enabled = selectedGoal != null,
                    onClick = { onFinish(form.profile, selectedGoal) }
                )
                SecondaryAction(
                    if (goalMl == null) R.string.setup_goal_later else R.string.setup_goal_keep
                ) { onFinish(form.profile, null) }
            }
        }
    }

    val colors = MaterialTheme.colorScheme
    val window = LocalWindowInfo.current.containerDpSize
    // Pinned actions would crowd out the page on short windows or with large text.
    val pinActions = window.height / LocalDensity.current.fontScale >= 480.dp
    Surface(color = colors.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(
                WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)
            )
        ) {
            SetupProgress(step = index + 1, count = steps.size, onBack = { move(-1) })
            val motion = MaterialTheme.motionScheme
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(motion.defaultSpatialSpec()) { it / 4 * direction } +
                        fadeIn(motion.defaultEffectsSpec())) togetherWith
                        (slideOutHorizontally(motion.defaultSpatialSpec()) { -it / 4 * direction } +
                            fadeOut(motion.fastEffectsSpec()))
                },
                label = "Setup step",
                modifier = Modifier.weight(1f)
            ) { shown ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    when (shown) {
                        SetupStep.WELCOME -> WelcomePage()
                        SetupStep.HEALTH -> HealthPage(health, onOpenPrivacy)
                        SetupStep.DETAILS -> DetailsPage(form, health.measurements)
                        SetupStep.GOAL -> SetupPage(
                            title = R.string.setup_goal_title,
                            body = R.string.setup_goal_body,
                            icon = R.drawable.ic_local_drink,
                            shape = { MaterialShapes.SoftBurst.toShape() }
                        ) {
                            GoalChoices(custom) { chosenCustom = it }
                            if (custom) {
                                VolumeField(customGoal, R.string.goal_volume)
                            } else {
                                EstimateCard(form)
                                if (form.estimate != null) GuidanceLink(form)
                            }
                            Text(
                                stringResource(R.string.goal_health_note),
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (!pinActions) SetupActions { actions(shown) }
                }
            }
            if (pinActions) SetupActions { actions(step) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupProgress(step: Int, count: Int, onBack: () -> Unit) {
    val progress by animateFloatAsState(
        step.toFloat() / count,
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "Setup progress"
    )
    val description = stringResource(R.string.setup_step, step, count)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.widthIn(max = SetupWidth).fillMaxWidth().heightIn(min = 64.dp)
            .padding(horizontal = 8.dp)
    ) {
        if (step > 1) {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back)
                )
            }
        }
        LinearWavyProgressIndicator(
            progress = { progress },
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp)
                .clearAndSetSemantics { contentDescription = description }
        )
    }
}

private val SetupWidth = 600.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomePage() {
    SetupPage(
        title = R.string.setup_welcome_title,
        body = R.string.setup_welcome_body,
        icon = R.drawable.ic_local_drink,
        shape = { MaterialShapes.Cookie9Sided.toShape() }
    ) {
        InfoRows(
            listOf(
                InfoRow(R.drawable.ic_add, R.string.setup_log_title, R.string.setup_log_body),
                InfoRow(R.drawable.ic_check, R.string.setup_goal_row_title, R.string.setup_goal_row_body),
                InfoRow(
                    R.drawable.ic_vibration, R.string.setup_wrist_title, R.string.setup_wrist_body
                )
            )
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HealthPage(health: HealthState, onOpenPrivacy: () -> Unit) {
    val connected = health.access == HealthAccess.CONNECTED
    SetupPage(
        title = if (connected) R.string.setup_health_connected_title else R.string.setup_health_title,
        body = when {
            !connected -> R.string.setup_health_body
            health.read == HealthRead.READING -> R.string.setup_health_reading_body
            health.read == HealthRead.FAILED -> R.string.setup_health_failed
            health.measurements.isEmpty -> R.string.setup_health_empty
            else -> R.string.setup_health_imported_body
        },
        icon = R.drawable.ic_favorite,
        shape = { MaterialShapes.Cookie6Sided.toShape() }
    ) {
        when {
            connected && health.read == HealthRead.DONE -> ImportedRows(health.measurements)
            connected && health.read == HealthRead.READING -> Unit
            else -> InfoRows(
                listOf(
                    InfoRow(
                        R.drawable.ic_straighten,
                        R.string.setup_health_reads_title,
                        R.string.setup_health_reads_body
                    ),
                    InfoRow(
                        R.drawable.ic_person,
                        R.string.setup_health_missing_title,
                        R.string.setup_health_missing_body
                    ),
                    InfoRow(
                        R.drawable.ic_lock,
                        R.string.setup_health_private_title,
                        R.string.setup_health_private_body
                    )
                )
            )
        }
        if (!connected && health.declined) {
            Text(
                stringResource(R.string.setup_health_declined),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        TextButton(onClick = onOpenPrivacy, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.privacy_link))
        }
    }
}

@Composable
private fun HealthActions(health: HealthState, onConnect: () -> Unit, onNext: () -> Unit) {
    val connected = health.access == HealthAccess.CONNECTED
    when {
        health.read == HealthRead.READING ->
            PrimaryAction(R.string.setup_health_reading, enabled = false, loading = true, onClick = {})
        connected && health.read == HealthRead.DONE ->
            PrimaryAction(R.string.setup_continue, onClick = onNext)
        else -> {
            PrimaryAction(
                when {
                    connected -> R.string.setup_health_retry
                    health.declined -> R.string.setup_health_settings
                    else -> R.string.setup_health_connect
                },
                onClick = onConnect
            )
            SecondaryAction(R.string.setup_health_manual, onNext)
        }
    }
}

@Composable
private fun ImportedRows(measurements: BodyMeasurements) {
    val items = listOfNotNull(
        measurements.heightCm?.let {
            Triple(R.drawable.ic_straighten, R.string.height_value, it)
        },
        measurements.weightKg?.let {
            Triple(R.drawable.ic_scale, R.string.weight_value, it)
        }
    )
    val formatter = skeletonFormatter("dMMMy")
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        items.forEachIndexed { index, (icon, label, measurement) ->
            val date = formatter.format(measurement.measuredAt.atZone(ZoneId.systemDefault()))
            InfoItem(
                icon = icon,
                title = stringResource(label, formatDecimal(measurement.value)),
                body = stringResource(R.string.measured_on, date),
                index = index,
                count = items.size
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailsPage(form: ProfileForm, measurements: BodyMeasurements) {
    SetupPage(
        title = R.string.setup_details_title,
        body = R.string.setup_details_body,
        icon = R.drawable.ic_person,
        shape = { MaterialShapes.Cookie4Sided.toShape() }
    ) {
        ProfileFields(form, measurements)
    }
}

/** One setup page: a shaped icon, a heading, and the page's content. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupPage(
    @StringRes title: Int,
    @StringRes body: Int,
    @DrawableRes icon: Int,
    shape: @Composable () -> Shape,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val pageTitle = stringResource(title)
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.widthIn(max = SetupWidth).fillMaxWidth()
            .semantics { paneTitle = pageTitle }
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally).size(112.dp)
                .clip(shape()).background(colors.primary)
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(48.dp)
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                pageTitle,
                style = MaterialTheme.typography.headlineMediumEmphasized
                    .copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(body),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        content()
    }
}

private class InfoRow(
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val body: Int
)

@Composable
private fun InfoRows(rows: List<InfoRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, row ->
            InfoItem(
                icon = row.icon,
                title = stringResource(row.title),
                body = stringResource(row.body),
                index = index,
                count = rows.size
            )
        }
    }
}

@Composable
private fun InfoItem(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    index: Int,
    count: Int
) {
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentColors(),
        leadingContent = {
            ShapedIcon(
                icon,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer
            )
        },
        supportingContent = { Text(body) }
    ) { Text(title) }
}

@Composable
private fun SetupActions(content: @Composable ColumnScope.() -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.widthIn(max = SetupWidth).fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
        content = content
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrimaryAction(
    @StringRes label: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val height = ButtonDefaults.MediumContainerHeight
    Button(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapesFor(height),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = height)
    ) {
        if (loading) {
            LoadingIndicator(Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            stringResource(label),
            style = ButtonDefaults.textStyleFor(height),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SecondaryAction(@StringRes label: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) { Text(stringResource(label), textAlign = TextAlign.Center) }
}

@Composable
private fun formatDecimal(value: Double): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    }
    return formatter.format(value)
}

@Preview(name = "Welcome", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun WelcomePreview() = SetupPreview(SetupStep.WELCOME)

@Preview(name = "Health Connect", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun HealthPreview() = SetupPreview(
    SetupStep.HEALTH, HealthState(access = HealthAccess.NOT_CONNECTED)
)

@Preview(name = "Health Connect, imported", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun ImportedPreview() = SetupPreview(
    SetupStep.HEALTH,
    HealthState(
        access = HealthAccess.CONNECTED,
        read = HealthRead.DONE,
        measurements = BodyMeasurements(
            heightCm = Measurement(172.0, Instant.parse("2024-03-02T09:00:00Z")),
            weightKg = Measurement(68.4, Instant.parse("2026-11-28T07:00:00Z"))
        )
    )
)

@Preview(name = "Details, dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun DetailsPreview() = SetupPreview(SetupStep.DETAILS, darkTheme = true)

@Preview(name = "Goal", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GoalPreview() = SetupPreview(SetupStep.GOAL)

@Composable
private fun SetupPreview(
    step: SetupStep,
    health: HealthState = HealthState(access = HealthAccess.NOT_CONNECTED),
    darkTheme: Boolean = false
) {
    FitBitDrinkingAppTheme(darkTheme = darkTheme, dynamicColor = false) {
        SetupScreen(
            today = LocalDate.of(2026, 11, 30),
            goalMl = null,
            profile = BodyProfile(Sex.FEMALE, 1990, 172.0, 68.4),
            health = health,
            onConnectHealth = {},
            onOpenPrivacy = {},
            onFinish = { _, _ -> },
            onSkip = {},
            initialStep = step
        )
    }
}
