package com.example.fitbitdrinkingapp

import kotlin.math.roundToInt

internal val loggedVolumeRange = 1..10_000

internal data class DailyHydration(
    val goalMl: Int? = null,
    val drinksMl: List<Int> = emptyList()
) {
    val totalMl: Int = drinksMl.sum()
    val remainingMl: Int? = goalMl?.let { (it - totalMl).coerceAtLeast(0) }
    val goalReached: Boolean = remainingMl == 0
    val progress: Float = goalMl?.let { (totalMl.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
}

// Sources: research/goal-estimate. EFSA is EFSA Journal 2010;8(3):1459.
// The activity level EFSA's amounts apply to (abstract).
private const val MODERATE_ACTIVITY = 1.6
// EFSA p. 38 says drinks give "up to 80%" of total water, and p. 36 gives 70 to 80%.
private const val SHARE_FROM_DRINKS = 0.8

// EFSA p. 38: the amounts for a urine osmolarity of 500 mosm/L, taken as drinks. Used as the
// lowest estimate, including for older adults, whose amount EFSA keeps the same (6.7).
private fun referenceFluidMl(sex: Sex): Double = if (sex == Sex.MALE) 2_000.0 else 1_600.0

internal enum class EstimateBasis { EFSA, HSE }

internal fun estimateBasis(profile: BodyProfile): EstimateBasis =
    if (profile.sex != null && profile.heightCm != null) EstimateBasis.EFSA else EstimateBasis.HSE

/** A daily amount from drinks, or null when the estimate doesn't cover these details. */
internal fun estimateDailyFluidMl(profile: BodyProfile, currentYear: Int): Int? {
    val age = profile.ageIn(currentYear)
    val weight = profile.weightKg
    if (age == null || age !in 18..120 || weight == null) return null

    val estimate = if (profile.sex != null && profile.heightCm != null) {
        // Resting energy use: Mifflin et al. 1990, measured in adults aged 19 to 78.
        // ASSUMPTION: 1 mL of water per kcal. EFSA 6.3.2 reports this as national advice, higher
        // for the elderly, and doesn't base its own amounts on it. Not confirmed by our check.
        val restingKcal = 10 * weight + 6.25 * profile.heightCm - 5 * age +
            if (profile.sex == Sex.MALE) 5 else -161
        maxOf(restingKcal * MODERATE_ACTIVITY * SHARE_FROM_DRINKS, referenceFluidMl(profile.sex))
    } else {
        // HSE adult care guidance 2020, section 3.4 (p. 37), by age band. This can fall below
        // EFSA's amount for lighter adults.
        weight * if (age <= 60) 35 else 30
    }
    // ASSUMPTION: the app's own limits. Outside them, let the user select a custom goal.
    if (estimate !in 1_000.0..3_500.0) return null

    return (estimate / 50).roundToInt() * 50
}
