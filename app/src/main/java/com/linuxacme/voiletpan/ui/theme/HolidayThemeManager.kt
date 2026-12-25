package com.linuxacme.voiletpan.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.linuxacme.voiletpan.VoiletPanApp
import com.linuxacme.voiletpan.data.model.HolidayThemeMode
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

object HolidayThemeManager {
    private const val ALIAS_DEFAULT = "com.linuxacme.voiletpan.LauncherDefault"
    private const val ALIAS_CHRISTMAS = "com.linuxacme.voiletpan.LauncherChristmas"
    private const val WORK_NAME = "voilet_pan_holiday_icon_sync"

    fun isChristmasActive(
        mode: HolidayThemeMode,
        month: Int,
        dayOfMonth: Int
    ): Boolean = when (mode) {
        HolidayThemeMode.ALWAYS_CHRISTMAS -> true
        HolidayThemeMode.OFF -> false
        HolidayThemeMode.AUTO -> month == Calendar.DECEMBER && dayOfMonth == 25
    }

    fun isChristmasActiveNow(mode: HolidayThemeMode): Boolean {
        val cal = Calendar.getInstance()
        return isChristmasActive(
            mode = mode,
            month = cal.get(Calendar.MONTH),
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Switches between .LauncherDefault and .LauncherChristmas only when needed.
     * Returns true if the active launcher alias actually changed.
     */
    fun syncLauncherIcon(context: Context, christmasActive: Boolean): Boolean {
        return runCatching {
            val pm = context.packageManager
            val defaultComp = ComponentName(context, ALIAS_DEFAULT)
            val christmasComp = ComponentName(context, ALIAS_CHRISTMAS)

            val defaultState = pm.getComponentEnabledSetting(defaultComp)
            val christmasState = pm.getComponentEnabledSetting(christmasComp)

            val currentlyChristmas = christmasState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED &&
                defaultState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val currentlyDefault = (defaultState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                defaultState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) &&
                christmasState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED

            if (christmasActive && currentlyChristmas) return@runCatching false
            if (!christmasActive && currentlyDefault) return@runCatching false

            val enableComp = if (christmasActive) christmasComp else defaultComp
            val disableComp = if (christmasActive) defaultComp else christmasComp

            // Enable target FIRST, then disable old alias so launcher never loses the app icon
            pm.setComponentEnabledSetting(
                enableComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                disableComp,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            true
        }.getOrDefault(false)
    }

    fun schedulePeriodicCheck(context: Context) {
        val request = PeriodicWorkRequestBuilder<HolidayIconWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

class HolidayIconWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? VoiletPanApp ?: return Result.success()
        val settings = app.preferencesRepository.settingsFlow.first()
        val active = HolidayThemeManager.isChristmasActiveNow(settings.holidayThemeMode)
        HolidayThemeManager.syncLauncherIcon(app, active)
        return Result.success()
    }
}
