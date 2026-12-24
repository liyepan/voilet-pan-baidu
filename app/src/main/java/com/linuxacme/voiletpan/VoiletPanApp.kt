package com.linuxacme.voiletpan

import android.app.Application
import com.linuxacme.voiletpan.data.api.BaiduPanApiClient
import com.linuxacme.voiletpan.data.storage.PreferencesRepository
import com.linuxacme.voiletpan.data.storage.ShareSubscriptionRepository
import com.linuxacme.voiletpan.data.transfer.TransferManager

class VoiletPanApp : Application() {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var apiClient: BaiduPanApiClient
        private set
    lateinit var transferManager: TransferManager
        private set
    lateinit var shareSubscriptionRepository: ShareSubscriptionRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(this)
        apiClient = BaiduPanApiClient()
        transferManager = TransferManager(this, apiClient, preferencesRepository)
        shareSubscriptionRepository = ShareSubscriptionRepository(this)
    }
}
