package com.linuxacme.voiletpan.data.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.linuxacme.voiletpan.VoiletPanApp
import com.linuxacme.voiletpan.data.model.ShareSubscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.subscriptionDataStore by preferencesDataStore(name = "voilet_pan_subscriptions")

class ShareSubscriptionRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    val subscriptionsFlow: Flow<List<ShareSubscription>> = context.subscriptionDataStore.data.map { prefs ->
        val raw = prefs[KEY_SUBS_JSON].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching {
                json.decodeFromString(ListSerializer(ShareSubscription.serializer()), raw)
            }.getOrDefault(emptyList())
        }
    }

    suspend fun getAll(): List<ShareSubscription> = subscriptionsFlow.first()

    suspend fun upsert(
        surl: String,
        shareUrl: String,
        pwd: String,
        title: String,
        targetPath: String,
        initialFsIds: Set<Long>,
        initialSavedCount: Int
    ): ShareSubscription {
        val list = getAll().toMutableList()
        val existingIdx = list.indexOfFirst { it.surl == surl && it.targetPath == targetPath }
        val now = System.currentTimeMillis()
        val item = if (existingIdx >= 0) {
            val old = list[existingIdx]
            old.copy(
                shareUrl = shareUrl,
                pwd = pwd.ifBlank { old.pwd },
                title = title.ifBlank { old.title },
                knownFsIds = old.knownFsIds + initialFsIds,
                enabled = true,
                lastCheckedAt = now,
                lastStatus = if (initialSavedCount > 0) "已保存 $initialSavedCount 个项目" else "已订阅",
                totalSavedCount = old.totalSavedCount + initialSavedCount
            ).also { list[existingIdx] = it }
        } else {
            ShareSubscription(
                id = UUID.randomUUID().toString(),
                surl = surl,
                shareUrl = shareUrl,
                pwd = pwd,
                title = title.ifBlank { "分享 $surl" },
                targetPath = targetPath,
                knownFsIds = initialFsIds,
                enabled = true,
                lastCheckedAt = now,
                lastStatus = if (initialSavedCount > 0) "已保存 $initialSavedCount 个项目" else "已订阅",
                totalSavedCount = initialSavedCount
            ).also { list.add(0, it) }
        }
        saveList(list)
        ShareSyncScheduler.refreshSchedule(context, list.any { it.enabled })
        return item
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        val list = getAll().map { if (it.id == id) it.copy(enabled = enabled) else it }
        saveList(list)
        ShareSyncScheduler.refreshSchedule(context, list.any { it.enabled })
    }

    suspend fun updateTargetPath(id: String, newPath: String) {
        val list = getAll().map { if (it.id == id) it.copy(targetPath = newPath) else it }
        saveList(list)
    }

    suspend fun remove(id: String) {
        val list = getAll().filterNot { it.id == id }
        saveList(list)
        ShareSyncScheduler.refreshSchedule(context, list.any { it.enabled })
    }

    suspend fun recordSyncResult(
        id: String,
        newFsIds: Set<Long>,
        addedCount: Int,
        statusMessage: String,
        updatedTitle: String? = null
    ) {
        val now = System.currentTimeMillis()
        val list = getAll().map { sub ->
            if (sub.id == id) {
                sub.copy(
                    title = updatedTitle?.takeIf { it.isNotBlank() } ?: sub.title,
                    knownFsIds = sub.knownFsIds + newFsIds,
                    lastCheckedAt = now,
                    lastStatus = statusMessage,
                    totalSavedCount = sub.totalSavedCount + addedCount
                )
            } else sub
        }
        saveList(list)
    }

    private suspend fun saveList(list: List<ShareSubscription>) {
        val encoded = json.encodeToString(ListSerializer(ShareSubscription.serializer()), list)
        context.subscriptionDataStore.edit { it[KEY_SUBS_JSON] = encoded }
    }

    companion object {
        private val KEY_SUBS_JSON = stringPreferencesKey("subscriptions_json")
    }
}

object ShareSyncScheduler {
    private const val WORK_NAME = "voilet_pan_share_sync"

    fun refreshSchedule(context: Context, hasEnabledSubscriptions: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!hasEnabledSubscriptions) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<ShareSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class ShareSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? VoiletPanApp ?: return Result.success()
        val creds = app.preferencesRepository.credentials.value
        if (!creds.isLoggedIn) return Result.success()

        val repo = app.shareSubscriptionRepository
        val api = app.apiClient
        val subs = repo.getAll().filter { it.enabled }

        for (sub in subs) {
            try {
                val res = api.resolveShareAndList(creds, sub.surl, sub.pwd)
                val newFiles = res.files.filter { it.fsId !in sub.knownFsIds }
                if (newFiles.isNotEmpty()) {
                    api.transferShareFiles(
                        creds = creds,
                        surl = sub.surl,
                        shareId = res.shareId,
                        uk = res.uk,
                        randsk = res.randsk,
                        fsIds = newFiles.map { it.fsId },
                        targetPath = sub.targetPath
                    )
                    repo.recordSyncResult(
                        id = sub.id,
                        newFsIds = newFiles.map { it.fsId }.toSet(),
                        addedCount = newFiles.size,
                        statusMessage = "新增转存 ${newFiles.size} 项",
                        updatedTitle = res.title
                    )
                } else {
                    repo.recordSyncResult(
                        id = sub.id,
                        newFsIds = emptySet(),
                        addedCount = 0,
                        statusMessage = "已是最新",
                        updatedTitle = res.title
                    )
                }
            } catch (e: Exception) {
                repo.recordSyncResult(
                    id = sub.id,
                    newFsIds = emptySet(),
                    addedCount = 0,
                    statusMessage = "同步失败：${e.message?.take(40) ?: "未知错误"}"
                )
            }
        }
        return Result.success()
    }
}
