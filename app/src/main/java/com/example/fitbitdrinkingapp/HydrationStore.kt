package com.example.fitbitdrinkingapp

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

internal class HydrationStore(context: Context) {
    // Keep the goal and latest day's entries private. ProfileStore holds the estimate inputs.
    private val preferences = context.getSharedPreferences("hydration", Context.MODE_PRIVATE)

    fun today(date: LocalDate = LocalDate.now()): DailyHydration = DailyHydration(
        goalMl = preferences.getInt("goal_ml", 0).takeIf { it in loggedVolumeRange },
        drinksMl = if (preferences.getString("date", null) == date.toString()) {
            preferences.getString("drinks_ml", "").orEmpty().split(',')
                .mapNotNull { it.toIntOrNull()?.takeIf { amount -> amount in loggedVolumeRange } }
        } else {
            emptyList()
        }
    )

    fun setGoal(goalMl: Int): DailyHydration {
        require(goalMl in loggedVolumeRange)
        preferences.edit { putInt("goal_ml", goalMl) }
        return today()
    }

    fun log(amountMl: Int): DailyHydration {
        require(amountMl in loggedVolumeRange)
        val date = LocalDate.now()
        val day = today(date)
        return saveDrinks(date, day.copy(drinksMl = day.drinksMl + amountMl))
    }

    fun undoLastDrink(): DailyHydration {
        val date = LocalDate.now()
        val day = today(date)
        if (day.drinksMl.isEmpty()) return day
        return saveDrinks(date, day.copy(drinksMl = day.drinksMl.dropLast(1)))
    }

    private fun saveDrinks(date: LocalDate, day: DailyHydration): DailyHydration {
        preferences.edit {
            putString("date", date.toString())
            putString("drinks_ml", day.drinksMl.joinToString(","))
        }
        return day
    }
}
