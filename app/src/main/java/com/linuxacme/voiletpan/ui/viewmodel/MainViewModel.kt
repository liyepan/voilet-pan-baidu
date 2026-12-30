package com.linuxacme.voiletpan.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linuxacme.voiletpan.VoiletPanApp
import com.linuxacme.voiletpan.data.auth.CookieParser
import com.linuxacme.voiletpan.data.model.AppSettings
import com.linuxacme.voiletpan.data.model.BaiduAuthCredentials
import com.linuxacme.voiletpan.data.model.FileCategory
import com.linuxacme.voiletpan.data.model.FileItem
import com.linuxacme.voiletpan.data.model.QuotaInfo
import com.linuxacme.voiletpan.data.model.SortField
import com.linuxacme.voiletpan.data.model.HolidayThemeMode
import com.linuxacme.voiletpan.data.model.ThemeMode
import com.linuxacme.voiletpan.ui.theme.HolidayThemeManager
import com.linuxacme.voiletpan.data.model.TransferTask
import com.linuxacme.voiletpan.data.storage.CacheManager
import com.linuxacme.voiletpan.ui.components.formatBytes
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClipboardOperation(
    val items: List<FileItem>,
    val isCopy: Boolean
)

data class FilesUiState(
    val currentPath: String = "/",
    val loadedPath: String = "",
    val navigationGeneration: Long = 0L,
    val files: List<FileItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedCategory: FileCategory = FileCategory.ALL,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val selectedPaths: Set<String> = emptySet(),
    val clipboard: ClipboardOperation? = null
) {
    val isMultiSelectMode: Boolean get() = selectedPaths.isNotEmpty()
    val breadcrumbs: List<Pair<String, String>>
        get() {
            val result = mutableListOf("全部文件" to "/")
            if (currentPath == "/" || currentPath.isBlank()) return result
            val parts = currentPath.trim('/').split('/').filter { it.isNotBlank() }
            var acc = ""
            for (part in parts) {
                acc += "/$part"
                result += part to acc
            }
            return result
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoiletPanApp
    private val prefs = app.preferencesRepository
    private val api = app.apiClient
    private val transferManager = app.transferManager
    private val scrollStore = DirectoryScrollStore()

    fun saveDirectoryScroll(path: String, index: Int, offset: Int) {
        scrollStore.save(path, index, offset)
    }

    fun getSavedScrollPosition(path: String): ScrollPosition =
        scrollStore.get(path)

    val credentials: StateFlow<BaiduAuthCredentials> = prefs.credentials
    val settings: StateFlow<AppSettings> = prefs.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )
    val transfers: StateFlow<List<TransferTask>> = transferManager.tasks

    private val _quota = MutableStateFlow(QuotaInfo())
    val quota: StateFlow<QuotaInfo> = _quota.asStateFlow()

    private val _filesState = MutableStateFlow(FilesUiState())
    val filesState: StateFlow<FilesUiState> = _filesState.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    init {
        if (credentials.value.isLoggedIn) {
            refreshAccountAndFiles()
        }
    }

    fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun loginWithCookieString(rawCookie: String, extraStoken: String = "") {
        val parsed = CookieParser.toCredentials(rawCookie, extraStoken)
        if (parsed == null) {
            emitMessage("未能解析出 BDUSS，请检查输入的 Cookie 内容")
            return
        }
        verifyAndSave(parsed)
    }

    private fun verifyAndSave(initial: BaiduAuthCredentials) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            try {
                val enriched = api.verifyAndFetchAccount(initial)
                prefs.saveCredentials(enriched)
                emitMessage("登录成功：${enriched.username}")
                refreshQuota()
                loadDirectory("/")
            } catch (e: Exception) {
                emitMessage("登录验证失败：${e.message}")
            } finally {
                _isAuthBusy.value = false
            }
        }
    }

    fun logout() {
        prefs.clearCredentials()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        scrollStore.clear()
        _quota.value = QuotaInfo()
        _filesState.value = FilesUiState()
        emitMessage("已退出登录")
    }

    fun refreshAccountInfo() {
        viewModelScope.launch {
            val current = credentials.value
            if (!current.isLoggedIn) return@launch
            runCatching {
                val enriched = api.verifyAndFetchAccount(current)
                prefs.saveCredentials(enriched)
            }
            refreshQuota()
        }
    }

    fun refreshAccountAndFiles() {
        viewModelScope.launch {
            val current = credentials.value
            if (!current.isLoggedIn) return@launch
            runCatching {
                val enriched = api.verifyAndFetchAccount(current)
                prefs.saveCredentials(enriched)
            }
            refreshQuota()
            refreshCurrentView()
        }
    }

    fun refreshQuota() {
        viewModelScope.launch {
            val creds = credentials.value
            if (!creds.isLoggedIn) return@launch
            runCatching { api.getQuota(creds) }
                .onSuccess { _quota.value = it }
        }
    }

    fun loadDirectory(path: String, resetScroll: Boolean = false) {
        if (resetScroll) {
            scrollStore.clear(path)
        }
        _filesState.update {
            it.copy(
                currentPath = path,
                navigationGeneration = it.navigationGeneration + 1L,
                selectedCategory = FileCategory.ALL,
                isSearchActive = false,
                searchQuery = "",
                selectedPaths = emptySet()
            )
        }
        refreshCurrentView()
    }

    fun navigateUp(): Boolean {
        val state = _filesState.value
        if (state.isMultiSelectMode) {
            clearSelection()
            return true
        }
        if (state.isSearchActive) {
            clearSearch()
            return true
        }
        if (state.selectedCategory != FileCategory.ALL) {
            selectCategory(FileCategory.ALL)
            return true
        }
        if (state.currentPath == "/" || state.currentPath.isBlank()) return false
        scrollStore.clear(state.currentPath)
        val parent = state.currentPath.substringBeforeLast('/', "").ifBlank { "/" }
        loadDirectory(parent, resetScroll = false)
        return true
    }

    fun selectCategory(category: FileCategory) {
        _filesState.update {
            it.copy(
                selectedCategory = category,
                navigationGeneration = it.navigationGeneration + 1L,
                isSearchActive = false,
                searchQuery = "",
                selectedPaths = emptySet()
            )
        }
        refreshCurrentView()
    }

    fun search(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            clearSearch()
            return
        }
        _filesState.update {
            it.copy(
                searchQuery = trimmed,
                isSearchActive = true,
                navigationGeneration = it.navigationGeneration + 1L,
                selectedPaths = emptySet()
            )
        }
        refreshCurrentView()
    }

    fun clearSearch() {
        _filesState.update {
            it.copy(
                searchQuery = "",
                isSearchActive = false,
                navigationGeneration = it.navigationGeneration + 1L,
                selectedPaths = emptySet()
            )
        }
        refreshCurrentView()
    }

    fun refreshCurrentView() {
        viewModelScope.launch {
            val creds = credentials.value
            if (!creds.isLoggedIn) return@launch
            val state = _filesState.value
            val requestPath = state.currentPath
            val requestCategory = state.selectedCategory
            val requestSearchActive = state.isSearchActive
            val requestSearchQuery = state.searchQuery
            val currentSettings = settings.value
            _filesState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val items = when {
                    requestSearchActive && requestSearchQuery.isNotBlank() ->
                        api.searchFiles(creds, requestSearchQuery)
                    requestCategory != FileCategory.ALL && requestCategory.apiValue != null ->
                        api.listCategory(
                            creds = creds,
                            category = requestCategory.apiValue,
                            order = currentSettings.sortField,
                            desc = currentSettings.sortDesc
                        )
                    else ->
                        api.listFiles(
                            creds = creds,
                            dir = requestPath,
                            order = currentSettings.sortField,
                            desc = currentSettings.sortDesc,
                            mobileUa = currentSettings.customUserAgent
                        )
                }
                _filesState.update { latest ->
                    val sameTarget = latest.currentPath == requestPath &&
                        latest.selectedCategory == requestCategory &&
                        latest.isSearchActive == requestSearchActive &&
                        latest.searchQuery == requestSearchQuery
                    if (!sameTarget) {
                        latest
                    } else {
                        latest.copy(
                            files = items,
                            loadedPath = requestPath,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
            } catch (e: Exception) {
                _filesState.update { latest ->
                    if (latest.currentPath != requestPath) latest
                    else latest.copy(isLoading = false, errorMessage = e.message ?: "加载文件列表失败")
                }
            }
        }
    }

    fun toggleSelect(path: String) {
        _filesState.update { state ->
            val next = state.selectedPaths.toMutableSet()
            if (!next.add(path)) next.remove(path)
            state.copy(selectedPaths = next)
        }
    }

    fun selectAll() {
        _filesState.update { state ->
            state.copy(selectedPaths = state.files.map { it.path }.toSet())
        }
    }

    fun clearSelection() {
        _filesState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun startMoveOrCopy(items: List<FileItem>, isCopy: Boolean) {
        if (items.isEmpty()) return
        _filesState.update {
            it.copy(
                clipboard = ClipboardOperation(items = items, isCopy = isCopy),
                selectedPaths = emptySet()
            )
        }
        emitMessage("请进入目标目录后点击「粘贴到此目录」")
    }

    fun cancelClipboard() {
        _filesState.update { it.copy(clipboard = null) }
    }

    fun pasteClipboardHere() {
        val op = _filesState.value.clipboard ?: return
        val destDir = _filesState.value.currentPath
        viewModelScope.launch {
            try {
                api.moveOrCopyFiles(credentials.value, op.items, destDir, op.isCopy)
                _filesState.update { it.copy(clipboard = null) }
                emitMessage(if (op.isCopy) "复制成功" else "移动成功")
                refreshCurrentView()
            } catch (e: Exception) {
                emitMessage("操作失败：${e.message}")
            }
        }
    }

    fun createFolder(name: String) {
        val validationError = CookieParser.validateFilename(name)
        if (validationError != null) {
            emitMessage(validationError)
            return
        }
        val base = _filesState.value.currentPath.let { if (it == "/") "" else it.trimEnd('/') }
        val remotePath = "$base/$name"
        viewModelScope.launch {
            try {
                api.createFolder(credentials.value, remotePath)
                emitMessage("已创建文件夹：$name")
                refreshCurrentView()
            } catch (e: Exception) {
                emitMessage("新建文件夹失败：${e.message}")
            }
        }
    }

    fun renameFile(item: FileItem, newName: String) {
        val validationError = CookieParser.validateFilename(newName)
        if (validationError != null) {
            emitMessage(validationError)
            return
        }
        viewModelScope.launch {
            try {
                api.renameFile(credentials.value, item.path, newName)
                emitMessage("重命名成功")
                refreshCurrentView()
            } catch (e: Exception) {
                emitMessage("重命名失败：${e.message}")
            }
        }
    }

    fun deleteItems(items: List<FileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            try {
                api.deleteFiles(credentials.value, items.map { it.path })
                clearSelection()
                emitMessage("已删除 ${items.size} 项")
                refreshCurrentView()
                refreshQuota()
            } catch (e: Exception) {
                emitMessage("删除失败：${e.message}")
            }
        }
    }

    fun downloadItems(items: List<FileItem>) {
        if (items.isEmpty()) return
        clearSelection()
        val filesOnly = items.filterNot { it.isDir }
        val folders = items.filter { it.isDir }

        filesOnly.forEach { transferManager.enqueueDownload(it) }

        if (folders.isEmpty()) {
            emitMessage("已添加 ${filesOnly.size} 个下载任务到传输列表")
            return
        }

        emitMessage("正在解析文件夹…")
        viewModelScope.launch {
            val creds = credentials.value
            val ua = settings.value.customUserAgent
            var totalQueued = filesOnly.size
            var failedFolders = 0
            for (folder in folders) {
                try {
                    val nested = api.listFilesRecursive(creds, folder, ua)
                    nested.forEach { (fileItem, relSubDir) ->
                        transferManager.enqueueDownload(fileItem, relSubDir)
                    }
                    totalQueued += nested.size
                } catch (e: Exception) {
                    failedFolders++
                    emitMessage("解析文件夹「${folder.serverFilename}」失败：${e.message}")
                }
            }
            if (totalQueued > 0) {
                emitMessage("已添加 $totalQueued 个文件到下载队列")
            } else if (failedFolders == 0) {
                emitMessage("所选文件夹为空，无可下载文件")
            }
        }
    }

    fun uploadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val targetDir = _filesState.value.currentPath
        uris.forEach { uri -> transferManager.enqueueUpload(uri, targetDir) }
        emitMessage("已添加 ${uris.size} 个上传任务到传输列表")
    }

    fun pauseTransfer(id: String) = transferManager.pauseTask(id)
    fun resumeTransfer(id: String) = transferManager.resumeTask(id)
    fun cancelTransfer(id: String) = transferManager.cancelTask(id)
    fun deleteTransfer(id: String, deleteLocalFile: Boolean = false) {
        transferManager.deleteTask(id, deleteLocalFile)
        refreshCacheSize()
    }
    fun clearFinishedTransfers() {
        transferManager.clearFinished()
        refreshCacheSize()
    }
    fun clearAllTransfers() {
        transferManager.clearAllTasks()
        refreshCacheSize()
        emitMessage("已清空全部传输记录与临时文件")
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = CacheManager.calculateCacheSizeBytes(app)
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = CacheManager.clearAllCache(app, transferManager.activeTempPaths())
            _cacheSizeBytes.value = CacheManager.calculateCacheSizeBytes(app)
            emitMessage("已清理缓存：${formatBytes(freed)}")
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefs.setDynamicColor(enabled) }
    }

    fun setHolidayThemeMode(mode: HolidayThemeMode) {
        viewModelScope.launch {
            prefs.setHolidayThemeMode(mode)
            val active = HolidayThemeManager.isChristmasActiveNow(mode)
            val flipped = HolidayThemeManager.syncLauncherIcon(app, active)
            if (flipped) {
                emitMessage("桌面图标将在几秒内刷新")
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setDownloadConcurrency(value: Int) {
        viewModelScope.launch { prefs.setDownloadConcurrency(value) }
    }

    fun setCustomUserAgent(ua: String) {
        viewModelScope.launch {
            prefs.setCustomUserAgent(ua)
            emitMessage("User-Agent 已保存")
        }
    }

    fun toggleGridView() {
        viewModelScope.launch { prefs.setGridView(!settings.value.isGridView) }
    }

    fun setSort(field: SortField, desc: Boolean) {
        viewModelScope.launch {
            prefs.setSort(field, desc)
            refreshCurrentView()
        }
    }

    // ========================================================================
    // Share Link, Clipboard Capture, Subscriptions, Groups & Friends
    // ========================================================================

    private val shareSubRepo = app.shareSubscriptionRepository

    val subscriptions: StateFlow<List<com.linuxacme.voiletpan.data.model.ShareSubscription>> =
        shareSubRepo.subscriptionsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private val _showShareSheet = MutableStateFlow(false)
    val showShareSheet: StateFlow<Boolean> = _showShareSheet.asStateFlow()

    private val _pendingShareLink = MutableStateFlow<com.linuxacme.voiletpan.data.model.ParsedShareLink?>(null)
    val pendingShareLink: StateFlow<com.linuxacme.voiletpan.data.model.ParsedShareLink?> = _pendingShareLink.asStateFlow()

    private var lastHandledClipboardKey: String? = null

    private val _groups = MutableStateFlow<List<com.linuxacme.voiletpan.data.model.BaiduGroup>>(emptyList())
    val groups: StateFlow<List<com.linuxacme.voiletpan.data.model.BaiduGroup>> = _groups.asStateFlow()

    private val _friends = MutableStateFlow<List<com.linuxacme.voiletpan.data.model.BaiduFriend>>(emptyList())
    val friends: StateFlow<List<com.linuxacme.voiletpan.data.model.BaiduFriend>> = _friends.asStateFlow()

    private val _groupsLoading = MutableStateFlow(false)
    val groupsLoading: StateFlow<Boolean> = _groupsLoading.asStateFlow()

    private val _groupsError = MutableStateFlow<String?>(null)
    val groupsError: StateFlow<String?> = _groupsError.asStateFlow()

    private val _friendsLoading = MutableStateFlow(false)
    val friendsLoading: StateFlow<Boolean> = _friendsLoading.asStateFlow()

    private val _friendsError = MutableStateFlow<String?>(null)
    val friendsError: StateFlow<String?> = _friendsError.asStateFlow()

    fun setClipboardAutoCapture(enabled: Boolean) {
        viewModelScope.launch { prefs.setClipboardAutoCapture(enabled) }
    }

    fun inspectClipboardText(rawText: String?) {
        if (!credentials.value.isLoggedIn || !settings.value.clipboardAutoCapture) return
        if (_showShareSheet.value) return
        val parsed = com.linuxacme.voiletpan.data.share.ShareLinkParser.parse(rawText) ?: return
        if (parsed.dedupKey == lastHandledClipboardKey) return
        lastHandledClipboardKey = parsed.dedupKey
        _pendingShareLink.value = parsed
        _showShareSheet.value = true
    }

    fun openManualShareSheet() {
        _pendingShareLink.value = null
        _showShareSheet.value = true
    }

    fun dismissShareSheet() {
        _showShareSheet.value = false
    }

    suspend fun listRemoteFolders(dir: String): List<FileItem> {
        return api.listFiles(
            creds = credentials.value,
            dir = dir,
            order = SortField.NAME,
            desc = false,
            mobileUa = settings.value.customUserAgent
        )
    }

    suspend fun createFolderDirect(parentPath: String, name: String) {
        val err = CookieParser.validateFilename(name)
        if (err != null) throw IllegalArgumentException(err)
        val baseDir = if (parentPath == "/") "" else parentPath.trimEnd('/')
        api.createFolder(credentials.value, "$baseDir/$name")
    }

    suspend fun resolveShare(
        surl: String,
        pwd: String,
        dir: String? = null,
        shareId: String = "",
        uk: String = "",
        randsk: String = ""
    ): com.linuxacme.voiletpan.data.model.ShareListResult {
        return api.resolveShareAndList(
            creds = credentials.value,
            surl = surl,
            pwd = pwd,
            dir = dir,
            existingShareId = shareId,
            existingUk = uk,
            existingRandsk = randsk
        )
    }

    suspend fun saveShareToPan(
        parsed: com.linuxacme.voiletpan.data.model.ParsedShareLink,
        shareResult: com.linuxacme.voiletpan.data.model.ShareListResult,
        selectedFsIds: List<Long>,
        targetPath: String,
        subscribe: Boolean
    ) {
        api.transferShareFiles(
            creds = credentials.value,
            surl = parsed.surl,
            shareId = shareResult.shareId,
            uk = shareResult.uk,
            randsk = shareResult.randsk,
            fsIds = selectedFsIds,
            targetPath = targetPath
        )
        if (subscribe) {
            shareSubRepo.upsert(
                surl = parsed.surl,
                shareUrl = parsed.normalizedUrl,
                pwd = parsed.pwd,
                title = shareResult.title,
                targetPath = targetPath,
                initialFsIds = selectedFsIds.toSet(),
                initialSavedCount = selectedFsIds.size
            )
            emitMessage("已保存到 $targetPath 并开启订阅（${selectedFsIds.size} 项）")
        } else {
            emitMessage("已保存到 $targetPath（${selectedFsIds.size} 项）")
        }
        refreshQuota()
        if (_filesState.value.currentPath == targetPath) {
            refreshCurrentView()
        }
    }

    fun setSubscriptionEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { shareSubRepo.setEnabled(id, enabled) }
    }

    fun updateSubscriptionTargetPath(id: String, path: String) {
        viewModelScope.launch {
            shareSubRepo.updateTargetPath(id, path)
            emitMessage("订阅保存目录已修改为：$path")
        }
    }

    fun removeSubscription(id: String) {
        viewModelScope.launch {
            shareSubRepo.remove(id)
            emitMessage("已取消订阅")
        }
    }

    fun syncSubscription(sub: com.linuxacme.voiletpan.data.model.ShareSubscription) {
        viewModelScope.launch {
            val creds = credentials.value
            if (!creds.isLoggedIn) return@launch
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
                    shareSubRepo.recordSyncResult(
                        id = sub.id,
                        newFsIds = newFiles.map { it.fsId }.toSet(),
                        addedCount = newFiles.size,
                        statusMessage = "新增转存 ${newFiles.size} 项",
                        updatedTitle = res.title
                    )
                    emitMessage("「${res.title}」新增转存 ${newFiles.size} 项")
                } else {
                    shareSubRepo.recordSyncResult(
                        id = sub.id,
                        newFsIds = emptySet(),
                        addedCount = 0,
                        statusMessage = "已是最新",
                        updatedTitle = res.title
                    )
                    emitMessage("「${res.title}」已是最新")
                }
            } catch (e: Exception) {
                shareSubRepo.recordSyncResult(
                    id = sub.id,
                    newFsIds = emptySet(),
                    addedCount = 0,
                    statusMessage = "同步失败：${e.message?.take(40) ?: "未知错误"}"
                )
                emitMessage("同步失败：${e.message}")
            }
        }
    }

    fun syncAllSubscriptions() {
        val enabled = subscriptions.value.filter { it.enabled }
        if (enabled.isEmpty()) {
            emitMessage("暂无已启用的订阅")
            return
        }
        emitMessage("开始检查 ${enabled.size} 个订阅…")
        enabled.forEach { syncSubscription(it) }
    }

    fun loadGroups() {
        viewModelScope.launch {
            if (!credentials.value.isLoggedIn) return@launch
            _groupsLoading.value = true
            _groupsError.value = null
            try {
                _groups.value = api.listGroups(credentials.value)
            } catch (e: Exception) {
                _groupsError.value = e.message ?: "加载群组失败"
            } finally {
                _groupsLoading.value = false
            }
        }
    }

    fun loadFriends() {
        viewModelScope.launch {
            if (!credentials.value.isLoggedIn) return@launch
            _friendsLoading.value = true
            _friendsError.value = null
            try {
                _friends.value = api.listFriends(credentials.value)
            } catch (e: Exception) {
                _friendsError.value = e.message ?: "加载好友失败"
            } finally {
                _friendsLoading.value = false
            }
        }
    }

    suspend fun loadGroupShares(gid: String) = api.listGroupShares(credentials.value, gid)

    suspend fun loadFriendShares(uk: Long) = api.listFriendShares(credentials.value, uk)

    suspend fun loadMboxSubfolder(
        fromUk: Long,
        msgId: String,
        fsId: Long,
        type: Int,
        gid: String
    ) = api.listMboxSubfolder(credentials.value, fromUk, msgId, fsId, type, gid)

    fun saveMboxFileToPan(
        fromUk: Long,
        msgId: String,
        fsId: Long,
        fileName: String,
        targetPath: String,
        type: Int,
        gid: String
    ) {
        viewModelScope.launch {
            try {
                api.transferMboxFiles(
                    creds = credentials.value,
                    fromUk = fromUk,
                    msgId = msgId,
                    fsIds = listOf(fsId),
                    targetPath = targetPath,
                    type = type,
                    gid = gid
                )
                emitMessage("已将「$fileName」保存到 $targetPath")
                refreshQuota()
            } catch (e: Exception) {
                emitMessage("保存失败：${e.message}")
            }
        }
    }

}
