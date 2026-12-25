package com.linuxacme.voiletpan

import android.app.Application
import com.linuxacme.voiletpan.data.api.BaiduPanApiClient
import com.linuxacme.voiletpan.data.storage.PreferencesRepository
import com.linuxacme.voiletpan.data.storage.ShareSubscriptionRepository
import com.linuxacme.voiletpan.data.transfer.TransferManager
import com.linuxacme.voiletpan.ui.theme.HolidayThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class VoiletPanApp : Application() {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var apiClient: BaiduPanApiClient
        private set
    lateinit var transferManager: TransferManager
        private set
    lateinit var shareSubscriptionRepository: ShareSubscriptionRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(this)
        apiClient = BaiduPanApiClient()
        transferManager = TransferManager(this, apiClient, preferencesRepository)
        shareSubscriptionRepository = ShareSubscriptionRepository(this)

        HolidayThemeManager.schedulePeriodicCheck(this)
        appScope.launch {
            val mode = preferencesRepository.settingsFlow.first().holidayThemeMode
            val christmas = HolidayThemeManager.isChristmasActiveNow(mode)
            HolidayThemeManager.syncLauncherIcon(this@VoiletPanApp, christmas)
        }
    }
}
