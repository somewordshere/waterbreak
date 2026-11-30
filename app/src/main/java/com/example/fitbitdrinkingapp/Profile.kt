package com.example.fitbitdrinkingapp

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.Instant
import kotlin.math.roundToInt

internal enum class Sex { FEMALE, MALE }

internal val heightRangeCm = 100.0..250.0
internal val weightRangeKg = 30.0..300.0
private const val MAX_AGE_YEARS = 120

internal fun birthYearRange(currentYear: Int): IntRange = currentYear - MAX_AGE_YEARS..currentYear

/** What the user has shared about their body. Every detail is optional. */
internal data class BodyProfile(
    val sex: Sex? = null,
    val birthYear: Int? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null
) {
    fun ageIn(year: Int): Int? = birthYear?.let { year - it }
}

internal data class Measurement(val value: Double, val measuredAt: Instant)

internal data class BodyMeasurements(
    val heightCm: Measurement? = null,
    val weightKg: Measurement? = null
) {
    val isEmpty: Boolean get() = heightCm == null && weightKg == null
}

internal fun Double.roundToTenth(): Double = (this * 10).roundToInt() / 10.0

/** Takes a measurement only if it is newer than the value the app already has. */
internal fun newerMeasurement(storedAt: Instant?, measured: Measurement?): Measurement? =
    measured?.takeIf { storedAt == null || it.measuredAt > storedAt }

internal class ProfileStore(context: Context) {
    // Health details stay on this phone: backup and device transfer exclude this file.
    private val preferences = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    val setupComplete: Boolean
        get() = preferences.getBoolean("setup_complete", false)

    val profile: BodyProfile
        get() = BodyProfile(
            sex = preferences.getString("sex", null)?.let { name ->
                Sex.entries.firstOrNull { it.name == name }
            },
            birthYear = preferences.getInt("birth_year", 0).takeIf { it > 0 },
            heightCm = readNumber("height_cm")?.takeIf { it in heightRangeCm },
            weightKg = readNumber("weight_kg")?.takeIf { it in weightRangeKg }
        )

    fun completeSetup() = preferences.edit { putBoolean("setup_complete", true) }

    fun save(profile: BodyProfile, now: Instant = Instant.now()): BodyProfile {
        val previous = this.profile
        preferences.edit {
            if (profile.sex == null) remove("sex") else putString("sex", profile.sex.name)
            if (profile.birthYear == null) {
                remove("birth_year")
            } else {
                putInt("birth_year", profile.birthYear)
            }
            // Stamp only what changed, so a later measurement can still replace it.
            if (profile.heightCm != previous.heightCm) putNumber("height_cm", profile.heightCm, now)
            if (profile.weightKg != previous.weightKg) putNumber("weight_kg", profile.weightKg, now)
        }
        return this.profile
    }

    fun sync(measurements: BodyMeasurements): BodyProfile {
        val height = newerMeasurement(storedAt("height_cm"), measurements.heightCm)
        val weight = newerMeasurement(storedAt("weight_kg"), measurements.weightKg)
        if (height != null || weight != null) {
            preferences.edit {
                height?.let { putNumber("height_cm", it.value, it.measuredAt) }
                weight?.let { putNumber("weight_kg", it.value, it.measuredAt) }
            }
        }
        return profile
    }

    // A cleared value keeps its timestamp, so an older measurement can't bring it back.
    private fun storedAt(key: String): Instant? =
        preferences.getLong("${key}_at", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    private fun readNumber(key: String): Double? =
        preferences.getFloat(key, 0f).takeIf { it > 0f }?.toDouble()?.roundToTenth()

    private fun SharedPreferences.Editor.putNumber(key: String, value: Double?, at: Instant) {
        if (value == null) remove(key) else putFloat(key, value.toFloat())
        putLong("${key}_at", at.toEpochMilli())
    }
}
