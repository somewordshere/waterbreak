package com.example.fitbitdrinkingapp

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.mutableStateOf
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private val now = Instant.parse("2026-11-30T09:00:00Z")

    private fun form(
        birthYear: String = "",
        height: String = "",
        weight: String = "",
        sex: Sex? = null
    ) = ProfileForm(
        mutableStateOf(sex),
        TextFieldState(birthYear),
        TextFieldState(height),
        TextFieldState(weight),
        currentYear = 2026
    )

    @Test
    fun blankDetailsAreAllowed() {
        val blank = form()
        assertTrue(blank.isValid)
        assertFalse(blank.canEstimate)
        assertNull(blank.estimate)
        assertEquals(BodyProfile(), blank.profile)
    }

    @Test
    fun typedDetailsAcceptEitherDecimalSeparator() {
        val expected = BodyProfile(Sex.FEMALE, 1990, 165.0, 60.5)
        assertEquals(expected, form("1990", "165", "60,5", Sex.FEMALE).profile)
        assertEquals(expected, form(" 1990 ", "165.0", "60.5", Sex.FEMALE).profile)
    }

    @Test
    fun outOfRangeDetailsAreRejectedRatherThanSaved() {
        // Height typed in meters, weight in grams, and a two-digit year.
        val wrong = form("90", "1.75", "70000")
        assertFalse(wrong.isValid)
        assertTrue(wrong.birthYearInvalid && wrong.heightInvalid && wrong.weightInvalid)
        assertEquals(BodyProfile(), wrong.profile)
        assertTrue(form(birthYear = "2027").birthYearInvalid)
        assertTrue(form(weight = "NaN").weightInvalid)
        assertTrue(form(height = "abc").heightInvalid)
    }

    @Test
    fun healthConnectFillsOnlyBlankFields() {
        val measurements = BodyMeasurements(Measurement(172.0, now), Measurement(68.4, now))
        val blank = form()
        blank.fillBlanks(measurements)
        assertEquals(172.0, blank.profile.heightCm!!, 0.0)
        assertEquals(68.4, blank.profile.weightKg!!, 0.0)
        assertEquals("172", blank.height.text.toString())

        val typed = form(weight = "70")
        typed.fillBlanks(measurements)
        assertEquals(70.0, typed.profile.weightKg!!, 0.0)
        assertEquals(172.0, typed.profile.heightCm!!, 0.0)
    }

    @Test
    fun onlyNewerMeasurementsReplaceSavedDetails() {
        val measured = Measurement(68.4, now)
        assertEquals(measured, newerMeasurement(null, measured))
        assertEquals(measured, newerMeasurement(now.minusSeconds(1), measured))
        assertNull(newerMeasurement(now, measured))
        assertNull(newerMeasurement(now.plusSeconds(1), measured))
        assertNull(newerMeasurement(now, null))
    }

    @Test
    fun measurementsRoundToOneDecimal() {
        assertEquals(68.4, 68.3999.roundToTenth(), 0.0)
        assertEquals(172.7, 172.72.roundToTenth(), 0.0)
    }
}
