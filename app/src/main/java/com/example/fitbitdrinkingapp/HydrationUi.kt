package com.example.fitbitdrinkingapp

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.launch

private const val QUICK_DRINK_ML = 250
private val presetDrinksMl = listOf(150, 330, 500, 750)

/** The hero moment: today's progress and the one primary action on the screen. */
@Composable
internal fun HydrationHero(
    hydration: DailyHydration,
    onLogDrink: (Int) -> Unit,
    onEnterAmount: () -> Unit,
    onUndoDrink: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraExtraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            HydrationRing(hydration)

            val remaining = hydration.remainingMl
            Text(
                when {
                    remaining == null -> stringResource(R.string.track_drinks)
                    remaining == 0 -> stringResource(R.string.hydration_goal_reached)
                    else -> stringResource(R.string.hydration_remaining, volumeLabel(remaining))
                },
                style = if (remaining == null) {
                    MaterialTheme.typography.bodyLarge
                } else {
                    MaterialTheme.typography.headlineSmallEmphasized
                }.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center
            )
            DrinkActions(
                canUndo = hydration.drinksMl.isNotEmpty(),
                onLogDrink = onLogDrink,
                onEnterAmount = onEnterAmount,
                onUndoDrink = onUndoDrink
            )
        }
    }
}

@Composable
private fun HydrationRing(hydration: DailyHydration) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val progress by animateFloatAsState(
        hydration.progress, motion.slowEffectsSpec(), label = "Hydration progress"
    )
    val total by animateIntAsState(
        hydration.totalMl, motion.slowEffectsSpec(), label = "Hydration total"
    )
    val goal = hydration.goalMl
    val shapeFraction by animateFloatAsState(
        when {
            goal == null -> 0.9f
            hydration.goalReached -> 0.78f
            else -> 0.66f
        },
        motion.slowSpatialSpec(),
        label = "Shape size"
    )
    // One lobe of the 9-sided cookie per drink, then upright when the goal is reached.
    val lobeDegrees = hydration.drinksMl.size * 40
    val rotation by animateFloatAsState(
        if (hydration.goalReached) (lobeDegrees + 359) / 360 * 360f else lobeDegrees.toFloat(),
        motion.slowSpatialSpec(),
        label = "Shape rotation"
    )
    // Fixed roles keep the same sunny yellow in light and dark themes.
    val shapeColor by animateColorAsState(
        if (hydration.goalReached) colors.tertiaryFixed else colors.primary,
        motion.slowEffectsSpec(),
        label = "Shape color"
    )
    val onShapeColor by animateColorAsState(
        if (hydration.goalReached) colors.onTertiaryFixed else colors.onPrimary,
        motion.slowEffectsSpec(),
        label = "Shape content color"
    )
    val morph by animateFloatAsState(
        if (hydration.goalReached) 1f else 0f, motion.slowSpatialSpec(), label = "Shape morph"
    )
    val summary = volumeLabel(hydration.totalMl) + " " + if (goal == null) {
        stringResource(R.string.logged_today)
    } else {
        stringResource(R.string.hydration_of_goal, volumeLabel(goal))
    }

    Box(
        contentAlignment = Alignment.Center,
        // The numerals count up, so announce only the settled value.
        modifier = Modifier.widthIn(max = 264.dp).fillMaxWidth().aspectRatio(1f)
            .clearAndSetSemantics {
                contentDescription = summary
                liveRegion = LiveRegionMode.Polite
                if (goal != null) {
                    progressBarRangeInfo = ProgressBarRangeInfo(hydration.progress, 0f..1f)
                }
            }
    ) {
        if (goal != null) {
            val stroke = with(LocalDensity.current) {
                Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
            }
            CircularWavyProgressIndicator(
                progress = { progress },
                color = colors.primary,
                trackColor = colors.surface,
                stroke = stroke,
                trackStroke = stroke,
                gapSize = 6.dp,
                wavelength = 48.dp,
                waveSpeed = 12.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize(shapeFraction)) {
            GoalShape(
                color = shapeColor,
                morph = { morph },
                modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation }
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(0.7f)
            ) {
                val typography = MaterialTheme.typography
                Text(
                    formatNumber(total),
                    color = onShapeColor,
                    style = typography.displayMediumEmphasized,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 20.sp,
                        maxFontSize = typography.displayMediumEmphasized.fontSize
                    )
                )
                Text(
                    if (goal == null) {
                        stringResource(R.string.ml_logged_today)
                    } else {
                        stringResource(R.string.of_volume, volumeLabel(goal))
                    },
                    color = onShapeColor,
                    style = typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 10.sp,
                        maxFontSize = typography.titleMedium.fontSize
                    )
                )
            }
        }
    }
}

/** Morphs from a soft cookie into a burst when the daily goal is reached. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GoalShape(color: Color, morph: () -> Float, modifier: Modifier = Modifier) {
    val shapes = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst) }
    Spacer(
        modifier.drawWithCache {
            val path = Path()
            val scale = Matrix().apply { scale(size.width, size.height) }
            onDrawBehind {
                shapes.toPath(morph(), path)
                path.transform(scale)
                drawPath(path, color)
            }
        }
    )
}

@Composable
private fun DrinkActions(
    canUndo: Boolean,
    onLogDrink: (Int) -> Unit,
    onEnterAmount: () -> Unit,
    onUndoDrink: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val logHeight = ButtonDefaults.LargeContainerHeight
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onLogDrink(QUICK_DRINK_ML)
            },
            shapes = ButtonDefaults.shapesFor(logHeight),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = logHeight)
        ) {
            Icon(
                painterResource(R.drawable.ic_add),
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.iconSizeFor(logHeight))
            )
            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(logHeight)))
            // The Large button label style, in its emphasized form.
            val style = MaterialTheme.typography.headlineSmallEmphasized
            Text(
                stringResource(R.string.add_drink, volumeLabel(QUICK_DRINK_ML)),
                style = style,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize)
            )
        }
        val actions = buildList {
            add(
                DrinkAction(
                    stringResource(R.string.custom_amount), R.drawable.ic_local_drink, onEnterAmount
                )
            )
            if (canUndo) {
                add(DrinkAction(stringResource(R.string.undo), R.drawable.ic_undo, onUndoDrink))
            }
        }
        BoxWithConstraints {
            val height = ButtonDefaults.MediumContainerHeight
            val labelWidth = (maxWidth - SecondaryActionSpacing) / 2 - SecondaryActionPadding * 2 -
                ButtonDefaults.iconSizeFor(height) - ButtonDefaults.iconSpacingFor(height)
            val sideBySide = labelsFit(
                actions.map { it.label }, ButtonDefaults.textStyleFor(height), labelWidth
            )
            if (sideBySide) {
                SecondaryActions(actions)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(SecondaryActionSpacing)) {
                    actions.forEach { SecondaryActions(listOf(it)) }
                }
            }
        }
    }
}

private class DrinkAction(
    val label: String,
    @param:DrawableRes val icon: Int,
    val onClick: () -> Unit
)

private val SecondaryActionSpacing = 12.dp
private val SecondaryActionPadding = 16.dp

/** A standard button group: pressing one action squeezes its neighbor. */
@Composable
private fun SecondaryActions(actions: List<DrinkAction>) {
    val height = ButtonDefaults.MediumContainerHeight
    val colors = MaterialTheme.colorScheme
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        horizontalArrangement = Arrangement.spacedBy(SecondaryActionSpacing),
        modifier = Modifier.fillMaxWidth()
    ) {
        actions.forEach { action ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = action.onClick,
                        shapes = ButtonDefaults.shapesFor(height),
                        // Secondary container would blend into the hero, so use a surface role.
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.surface,
                            contentColor = colors.onSurface
                        ),
                        contentPadding = PaddingValues(
                            horizontal = SecondaryActionPadding,
                            vertical = 8.dp
                        ),
                        interactionSource = interactionSource,
                        modifier = Modifier.weight(1f).animateWidth(interactionSource)
                            .heightIn(min = height)
                    ) {
                        Icon(
                            painterResource(action.icon),
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
                        )
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                        Text(
                            action.label,
                            style = ButtonDefaults.textStyleFor(height),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        onClick = {
                            action.onClick()
                            menuState.dismiss()
                        }
                    )
                }
            )
        }
    }
}

@Composable
internal fun HydrationGoalSheet(
    goalMl: Int?,
    profile: BodyProfile,
    health: HealthState,
    currentYear: Int,
    onConnectHealth: () -> Unit,
    onSave: (goalMl: Int, profile: BodyProfile?) -> Unit,
    onDismiss: () -> Unit
) {
    var custom by rememberSaveable { mutableStateOf(goalMl != null) }
    val form = rememberProfileForm(profile, currentYear)
    val customGoal = rememberTextFieldState(goalMl?.toString().orEmpty())
    val selectedGoal = if (custom) {
        customGoal.text.toVolume()
    } else {
        form.estimate.takeIf { form.isValid }
    }
    LaunchedEffect(health.measurements) { form.fillBlanks(health.measurements) }

    InputSheet(
        title = R.string.daily_fluid_goal,
        confirmLabel = R.string.save_goal,
        confirmEnabled = selectedGoal != null,
        onConfirm = { selectedGoal?.let { onSave(it, form.profile.takeUnless { custom }) } },
        onDismiss = onDismiss
    ) {
        GoalChoices(custom) { custom = it }
        AnimatedContent(custom, label = "Goal input") { showCustom ->
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (showCustom) {
                    VolumeField(customGoal, R.string.goal_volume)
                } else {
                    ProfileFields(form, health.measurements)
                    EstimateCard(form)
                    if (health.access == HealthAccess.NOT_CONNECTED) {
                        TextButton(
                            onClick = onConnectHealth,
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_favorite),
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize)
                            )
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.setup_health_connect))
                        }
                    }
                    GuidanceLink(form)
                }
            }
        }
        Text(
            stringResource(R.string.goal_health_note),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** Whether the goal comes from an estimate or the user's own amount. */
@Composable
internal fun GoalChoices(custom: Boolean, onSelect: (Boolean) -> Unit) {
    ConnectedChoices(
        choices = listOf(
            Choice(false, stringResource(R.string.estimate_goal)),
            Choice(true, stringResource(R.string.custom_goal))
        ),
        selected = custom,
        onSelect = onSelect,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    )
}

@Composable
internal fun LogAmountSheet(onLog: (Int) -> Unit, onDismiss: () -> Unit) {
    val amount = rememberTextFieldState()
    val volume = amount.text.toVolume()
    val haptics = LocalHapticFeedback.current

    InputSheet(
        title = R.string.log_amount,
        confirmLabel = R.string.log_drink,
        confirmEnabled = volume != null,
        onConfirm = {
            volume?.let {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onLog(it)
            }
        },
        onDismiss = onDismiss
    ) {
        ConnectedChoices(
            choices = presetDrinksMl.map { Choice(it, volumeLabel(it), formatNumber(it)) },
            selected = volume,
            onSelect = { amount.setTextAndPlaceCursorAtEnd(it.toString()) },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        VolumeField(amount, R.string.drink_volume)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputSheet(
    @StringRes title: Int,
    @StringRes confirmLabel: Int,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    var closing by remember { mutableStateOf(false) }
    fun close() {
        closing = true
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            closing = false
            if (!sheetState.isVisible) onDismiss()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.semantics { heading() }
            )
            content()
            val height = ButtonDefaults.MediumContainerHeight
            Button(
                onClick = {
                    // Save before the sheet animates away, and only once.
                    if (!closing) {
                        onConfirm()
                        close()
                    }
                },
                enabled = confirmEnabled,
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.fillMaxWidth().heightIn(min = height)
            ) {
                Text(stringResource(confirmLabel), style = ButtonDefaults.textStyleFor(height))
            }
            TextButton(
                onClick = { if (!closing) close() },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
internal fun VolumeField(state: TextFieldState, @StringRes label: Int) {
    val invalid = state.text.isNotBlank() && state.text.toVolume() == null
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        suffix = { Text(stringResource(R.string.ml_suffix)) },
        supportingText = {
            Text(
                stringResource(
                    R.string.volume_range,
                    formatNumber(loggedVolumeRange.first),
                    volumeLabel(loggedVolumeRange.last)
                )
            )
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = InputTransformation.maxLength(5),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        isError = invalid
    )
}

internal fun CharSequence.toVolume(): Int? = toString().trim().toIntOrNull()
    ?.takeIf { it in loggedVolumeRange }
