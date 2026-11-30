package com.example.fitbitdrinkingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HydrationTest {
    private fun estimate(
        age: Int?,
        weightKg: Double?,
        heightCm: Double? = null,
        sex: Sex? = null
    ): Int? = estimateDailyFluidMl(BodyProfile(sex, age?.let { 2026 - it }, heightCm, weightKg), 2026)

    @Test
    fun adultEstimateUsesBothAgeAndWeight() {
        assertEquals(2_450, estimate(60, 70.0))
        assertEquals(2_100, estimate(61, 70.0))
        assertEquals(2_100, estimate(30, 60.0))
        assertEquals(2_500, estimate(30, 71.4))
    }

    @Test
    fun sexAndHeightMakeTheEstimateMoreSpecific() {
        assertEquals(2_100, estimate(30, 70.0, 175.0, Sex.MALE))
        assertEquals(1_700, estimate(30, 60.0, 165.0, Sex.FEMALE))
        assertEquals(2_500, estimate(30, 100.0, 175.0, Sex.MALE))
        // A taller person of the same weight gets a higher estimate.
        assertEquals(2_350, estimate(30, 85.0, 180.0, Sex.MALE))
        assertEquals(2_450, estimate(30, 85.0, 195.0, Sex.MALE))
    }

    @Test
    fun estimateNeverFallsBelowTheReferenceIntake() {
        assertEquals(2_000, estimate(80, 55.0, 160.0, Sex.MALE))
        assertEquals(1_600, estimate(80, 45.0, 150.0, Sex.FEMALE))
    }

    @Test
    fun partialDetailsUseTheWeightEstimate() {
        assertEquals(2_450, estimate(30, 70.0, heightCm = 175.0))
        assertEquals(2_450, estimate(30, 70.0, sex = Sex.MALE))
        assertEquals(EstimateBasis.HSE, estimateBasis(BodyProfile(sex = Sex.MALE)))
        assertEquals(EstimateBasis.HSE, estimateBasis(BodyProfile(heightCm = 175.0)))
        assertEquals(
            EstimateBasis.EFSA, estimateBasis(BodyProfile(sex = Sex.MALE, heightCm = 175.0))
        )
    }

    @Test
    fun unsupportedInputsRequireACustomGoal() {
        assertNull(estimate(null, 70.0))
        assertNull(estimate(30, null))
        assertNull(estimate(17, 70.0))
        assertNull(estimate(44, Double.NaN))
        assertNull(estimate(44, 180.0))
        assertNull(estimate(44, 0.0))
        assertNull(estimate(17, 70.0, 175.0, Sex.MALE))
        assertNull(estimate(25, 220.0, 200.0, Sex.MALE))
    }

    @Test
    fun progressCountsAllLoggedDrinksAndStopsAtTheGoal() {
        val early = DailyHydration(1_000, listOf(250, 400))
        assertEquals(350, early.remainingMl)
        assertEquals(0.65f, early.progress, 0.001f)
        assertFalse(early.goalReached)

        val complete = early.copy(drinksMl = early.drinksMl + 500)
        assertEquals(1_150, complete.totalMl)
        assertEquals(0, complete.remainingMl)
        assertEquals(1f, complete.progress, 0f)
        assertTrue(complete.goalReached)
        assertFalse(complete.copy(goalMl = null).goalReached)
    }
}
