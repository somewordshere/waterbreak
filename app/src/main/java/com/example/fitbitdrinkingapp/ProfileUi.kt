package com.example.fitbitdrinkingapp

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal

private const val EFSA_GUIDANCE = "https://pmc.ncbi.nlm.nih.gov/articles/PMC4473081/"
private const val HSE_GUIDANCE =
    "https://assets.hse.ie/media/documents/ncr/" +
        "food-nutrition-and-hydration-policy-for-adults-accessing-disability-services1.pdf#page=37"

/** The profile while it is being edited. Blank fields are allowed. */
@Stable
internal class ProfileForm(
    sex: MutableState<Sex?>,
    val birthYear: TextFieldState,
    val height: TextFieldState,
    val weight: TextFieldState,
    private val currentYear: Int
) {
    var sex by sex

    val profile: BodyProfile
        get() = BodyProfile(
            sex = sex,
            birthYear = birthYear.number()?.takeIf { it % 1 == 0.0 }?.toInt()
                ?.takeIf { it in birthYearRange(currentYear) },
            heightCm = height.number()?.takeIf { it in heightRangeCm },
            weightKg = weight.number()?.takeIf { it in weightRangeKg }
        )

    val estimate: Int? get() = estimateDailyFluidMl(profile, currentYear)

    val birthYearInvalid get() = birthYear.text.isNotBlank() && profile.birthYear == null
    val heightInvalid get() = height.text.isNotBlank() && profile.heightCm == null
    val weightInvalid get() = weight.text.isNotBlank() && profile.weightKg == null
    val isValid get() = !birthYearInvalid && !heightInvalid && !weightInvalid

    /** Whether there is enough here to estimate a goal, even if the estimate isn't available. */
    val canEstimate get() = profile.birthYear != null && profile.weightKg != null

    /** Adds measurements without replacing anything the user typed. */
    fun fillBlanks(measurements: BodyMeasurements) {
        measurements.heightCm?.let { if (height.text.isBlank()) height.set(it.value) }
        measurements.weightKg?.let { if (weight.text.isBlank()) weight.set(it.value) }
    }

    private fun TextFieldState.set(value: Double) = setTextAndPlaceCursorAtEnd(value.toInput())

    private fun TextFieldState.number(): Double? =
        text.toString().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
            ?.let { if (it < 10_000) it.roundToTenth() else null }
}

private fun Double.toInput(): String = BigDecimal.valueOf(this).stripTrailingZeros().toPlainString()

@Composable
internal fun rememberProfileForm(profile: BodyProfile, currentYear: Int): ProfileForm {
    val sex = rememberSaveable { mutableStateOf(profile.sex) }
    val birthYear = rememberTextFieldState(profile.birthYear?.toString().orEmpty())
    val height = rememberTextFieldState(profile.heightCm?.toInput().orEmpty())
    val weight = rememberTextFieldState(profile.weightKg?.toInput().orEmpty())
    return remember(sex, birthYear, height, weight, currentYear) {
        ProfileForm(sex, birthYear, height, weight, currentYear)
    }
}

@Composable
internal fun ProfileFields(form: ProfileForm, measurements: BodyMeasurements = BodyMeasurements()) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.sex),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge
            )
            ConnectedChoices(
                choices = listOf(
                    Choice<Sex?>(Sex.FEMALE, stringResource(R.string.sex_female)),
                    Choice<Sex?>(Sex.MALE, stringResource(R.string.sex_male)),
                    Choice<Sex?>(
                        null,
                        stringResource(R.string.sex_unspecified),
                        stringResource(R.string.sex_unspecified_short)
                    )
                ),
                selected = form.sex,
                onSelect = { form.sex = it },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
        ProfileField(
            state = form.birthYear,
            label = R.string.birth_year,
            invalid = form.birthYearInvalid,
            error = R.string.birth_year_invalid,
            keyboardType = KeyboardType.Number,
            maxLength = 4
        )
        ProfileField(
            state = form.height,
            label = R.string.body_height,
            suffix = R.string.cm_suffix,
            invalid = form.heightInvalid,
            error = R.string.height_invalid,
            fromHealthConnect = measurements.heightCm?.value.let {
                it != null && it == form.profile.heightCm
            }
        )
        ProfileField(
            state = form.weight,
            label = R.string.body_weight,
            suffix = R.string.kg_suffix,
            invalid = form.weightInvalid,
            error = R.string.weight_invalid,
            imeAction = ImeAction.Done,
            fromHealthConnect = measurements.weightKg?.value.let {
                it != null && it == form.profile.weightKg
            }
        )
    }
}

@Composable
private fun ProfileField(
    state: TextFieldState,
    @StringRes label: Int,
    invalid: Boolean,
    @StringRes error: Int,
    @StringRes suffix: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    maxLength: Int = 6,
    imeAction: ImeAction = ImeAction.Next,
    fromHealthConnect: Boolean = false
) {
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        suffix = suffix?.let { { Text(stringResource(it)) } },
        supportingText = when {
            invalid -> {
                { Text(stringResource(error)) }
            }
            fromHealthConnect -> {
                { Text(stringResource(R.string.from_health_connect)) }
            }
            else -> null
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = InputTransformation.maxLength(maxLength),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        isError = invalid
    )
}

@Composable
internal fun EstimateCard(form: ProfileForm) {
    val estimate = form.estimate
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            if (estimate != null) {
                Text(
                    volumeLabel(estimate),
                    style = MaterialTheme.typography.displaySmallEmphasized
                )
                Text(
                    stringResource(R.string.goal_estimate_caption),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    stringResource(
                        if (form.canEstimate) {
                            R.string.goal_estimate_unavailable
                        } else {
                            R.string.goal_estimate_intro
                        }
                    ),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

/** Links to the source behind the estimate, which depends on the details given. */
@Composable
internal fun GuidanceLink(form: ProfileForm) {
    val uriHandler = LocalUriHandler.current
    val efsa = estimateBasis(form.profile) == EstimateBasis.EFSA
    TextButton(
        onClick = { uriHandler.openUri(if (efsa) EFSA_GUIDANCE else HSE_GUIDANCE) },
        shapes = ButtonDefaults.shapes(),
        contentPadding = ButtonDefaults.TextButtonWithIconContentPadding
    ) {
        Icon(
            painterResource(R.drawable.ic_open_in_new),
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize)
        )
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            stringResource(if (efsa) R.string.goal_guidance_efsa else R.string.goal_guidance_source)
        )
    }
}
