package com.example.fitbitdrinkingapp

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fitbitdrinkingapp.ui.theme.FitBitDrinkingAppTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class MainActivity : ComponentActivity() {
    private lateinit var scheduler: ReminderScheduler
    private lateinit var fitbit: FitbitHaptics
    private lateinit var hydrationStore: HydrationStore

    private var today by mutableStateOf(LocalDate.now())
    private var hydration by mutableStateOf(DailyHydration())

    private lateinit var profileStore: ProfileStore
    private lateinit var healthConnect: HealthConnect
    private var setupComplete by mutableStateOf(false)
    private var profile by mutableStateOf(BodyProfile())
    private var health by mutableStateOf(HealthState())

    private var schedule by mutableStateOf(ReminderSchedule())
    private var nextReminder by mutableStateOf<Instant?>(null)
    private var fitbitAvailability by mutableStateOf(FitbitAvailability.NEEDS_PERMISSION)

    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        schedule = scheduler.schedule
        nextReminder = scheduler.nextReminder
    }

    private val requestNearbyDevices =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            fitbitAvailability = fitbit.availability()
        }

    private val requestHealthAccess =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            health = health.copy(declined = healthConnect.access() != HealthAccess.CONNECTED)
            refreshHealth()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scheduler = ReminderScheduler(applicationContext)
        fitbit = FitbitHaptics(applicationContext)
        hydrationStore = HydrationStore(applicationContext)
        hydration = hydrationStore.today()
        profileStore = ProfileStore(applicationContext)
        healthConnect = HealthConnect(applicationContext)
        setupComplete = profileStore.setupComplete
        profile = profileStore.profile
        health = HealthState(access = healthConnect.access())
        scheduler.restoreIfNeeded()
        schedule = scheduler.schedule
        nextReminder = scheduler.nextReminder
        fitbitAvailability = fitbit.availability()
        scheduler.preferences.registerOnSharedPreferenceChangeListener(settingsListener)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    today = LocalDate.now()
                    hydration = hydrationStore.today(today)
                    delay(30.seconds)
                }
            }
        }

        enableEdgeToEdge()
        setContent {
            FitBitDrinkingAppTheme(dynamicColor = false) {
                if (setupComplete) {
                    ReminderScreen(
                        today = today,
                        hydration = hydration,
                        profile = profile,
                        health = health,
                        onConnectHealth = ::connectHealth,
                        onSetGoal = ::saveGoal,
                        onLogDrink = { hydration = hydrationStore.log(it) },
                        onUndoDrink = { hydration = hydrationStore.undoLastDrink() },
                        schedule = schedule,
                        nextReminder = nextReminder,
                        fitbitAvailability = fitbitAvailability,
                        onToggle = { enabled -> scheduler.update(schedule.copy(enabled = enabled)) },
                        onIntervalChange = { minutes ->
                            scheduler.update(schedule.copy(intervalMinutes = minutes))
                        },
                        onChangeTime = ::changeTime,
                        onFitbitSetup = ::setupFitbit,
                        onTest = {
                            val tapped = fitbit.tap()
                            fitbitAvailability = fitbit.availability()
                            tapped
                        }
                    )
                } else {
                    SetupScreen(
                        today = today,
                        goalMl = hydration.goalMl,
                        profile = profile,
                        health = health,
                        onConnectHealth = ::connectHealth,
                        onOpenPrivacy = {
                            startActivity(Intent(this, HealthPrivacyActivity::class.java))
                        },
                        onFinish = { details, goalMl ->
                            saveGoal(goalMl, details)
                            finishSetup()
                        },
                        onSkip = ::finishSetup
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        fitbitAvailability = fitbit.availability()
        refreshHealth()
    }

    override fun onDestroy() {
        scheduler.preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        super.onDestroy()
    }

    private fun saveGoal(goalMl: Int?, details: BodyProfile?) {
        details?.let { profile = profileStore.save(it) }
        goalMl?.let { hydration = hydrationStore.setGoal(it) }
    }

    private fun finishSetup() {
        profileStore.completeSetup()
        setupComplete = true
    }

    private fun connectHealth() {
        when {
            health.access == HealthAccess.CONNECTED -> refreshHealth()
            // After a refusal Android may not ask again, so go to the app's Health Connect access.
            health.declined -> startActivity(healthConnect.settingsIntent())
            else -> requestHealthAccess.launch(healthConnect.permissions)
        }
    }

    /** Picks up permission changes and, when connected, the latest height and weight. */
    private fun refreshHealth() {
        val access = healthConnect.access()
        if (access != HealthAccess.CONNECTED) {
            health = HealthState(access = access, declined = health.declined)
            return
        }
        if (health.read == HealthRead.READING) return
        // Keep showing earlier values while they refresh.
        val read = if (health.read == HealthRead.DONE) HealthRead.DONE else HealthRead.READING
        health = health.copy(access = access, read = read, declined = false)
        lifecycleScope.launch {
            val measurements = healthConnect.latestMeasurements()
            health = if (measurements == null) {
                health.copy(read = HealthRead.FAILED)
            } else {
                health.copy(read = HealthRead.DONE, measurements = measurements)
            }
            // Setup saves the details itself once the user has reviewed them.
            if (setupComplete && measurements != null) profile = profileStore.sync(measurements)
        }
    }

    private fun setupFitbit() {
        fitbitAvailability = fitbit.availability()
        when (fitbitAvailability) {
            FitbitAvailability.NEEDS_PERMISSION -> enableNearbyDevices()
            FitbitAvailability.BLUETOOTH_OFF,
            FitbitAvailability.MULTIPLE_TRACKERS ->
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            else -> Unit
        }
    }

    private fun enableNearbyDevices() {
        val permission = Manifest.permission.BLUETOOTH_CONNECT
        val alreadyAsked = scheduler.preferences.getBoolean("asked_for_bluetooth", false)
        if (!alreadyAsked || shouldShowRequestPermissionRationale(permission)) {
            scheduler.preferences.edit { putBoolean("asked_for_bluetooth", true) }
            requestNearbyDevices.launch(permission)
        } else {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", packageName, null))
            )
        }
    }

    private fun changeTime(isStart: Boolean, time: LocalTime) {
        val updated = if (isStart) schedule.copy(start = time) else schedule.copy(end = time)
        scheduler.update(updated)
    }
}
