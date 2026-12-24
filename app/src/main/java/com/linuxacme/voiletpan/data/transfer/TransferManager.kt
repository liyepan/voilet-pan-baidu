package com.linuxacme.voiletpan.data.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.linuxacme.voiletpan.data.api.BaiduPanApiClient
import com.linuxacme.voiletpan.data.auth.LocateSign
import com.linuxacme.voiletpan.data.model.AppSettings
import com.linuxacme.voiletpan.data.model.FileItem
import com.linuxacme.voiletpan.data.model.TransferStatus
import com.linuxacme.voiletpan.data.model.TransferTask
import com.linuxacme.voiletpan.data.model.TransferType
import com.linuxacme.voiletpan.data.storage.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class TransferManager(
    private val context: Context,
    private val apiClient: BaiduPanApiClient,
    private val prefs: PreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<TransferTask>>(emptyList())
    val tasks: StateFlow<List<TransferTask>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var semaphore = Semaphore(3)

    @Volatile
    private var currentConcurrency = 3

    init {
        scope.launch {
            prefs.settingsFlow.collect { settings ->
                if (settings.downloadConcurrency != currentConcurrency) {
                    currentConcurrency = settings.downloadConcurrency.coerceIn(1, 6)
                    semaphore = Semaphore(currentConcurrency)
                }
            }
        }
    }

    fun enqueueDownload(item: FileItem) {
        if (item.isDir) return
        val id = UUID.randomUUID().toString()
        val tempFile = File(context.cacheDir, "dl_${id}_${item.serverFilename}")
        val task = TransferTask(
            id = id,
            type = TransferType.DOWNLOAD,
            fileName = item.serverFilename,
            remotePath = item.path,
            localPathOrUri = tempFile.absolutePath,
            totalBytes = item.size,
            status = TransferStatus.QUEUED
        )
        _tasks.update { listOf(task) + it }
        startTask(id)
    }

    fun enqueueUpload(uri: Uri, targetDir: String) {
        val (displayName, size) = queryUriMeta(uri)
        val normalizedDir = if (targetDir == "/") "" else targetDir.trimEnd('/')
        val remotePath = "$normalizedDir/$displayName"
        val id = UUID.randomUUID().toString()
        val task = TransferTask(
            id = id,
            type = TransferType.UPLOAD,
            fileName = displayName,
            remotePath = remotePath,
            localPathOrUri = uri.toString(),
            totalBytes = size,
            status = TransferStatus.QUEUED
        )
        _tasks.update { listOf(task) + it }
        startTask(id)
    }

    fun pauseTask(taskId: String) {
        pausedIds.add(taskId)
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED) {
                it.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0L)
            } else it
        }
    }

    fun resumeTask(taskId: String) {
        pausedIds.remove(taskId)
        cancelledIds.remove(taskId)
        updateTask(taskId) { it.copy(status = TransferStatus.QUEUED, message = null) }
        startTask(taskId)
    }

    fun cancelTask(taskId: String) {
        cancelledIds.add(taskId)
        pausedIds.remove(taskId)
        activeJobs.remove(taskId)?.cancel()
        val task = _tasks.value.firstOrNull { it.id == taskId }
        if (task?.type == TransferType.DOWNLOAD) {
            runCatching { File(task.localPathOrUri).delete() }
        }
        updateTask(taskId) {
            it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0L)
        }
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filterNot {
                it.status == TransferStatus.COMPLETED ||
                    it.status == TransferStatus.CANCELLED
            }
        }
    }

    private fun startTask(taskId: String) {
        val job = scope.launch {
            val task = _tasks.value.firstOrNull { it.id == taskId } ?: return@launch
            try {
                semaphore.withPermit {
                    if (pausedIds.contains(taskId) || cancelledIds.contains(taskId)) return@withPermit
                    updateTask(taskId) { it.copy(status = TransferStatus.RUNNING, message = null) }
                    when (task.type) {
                        TransferType.DOWNLOAD -> runDownload(task)
                        TransferType.UPLOAD -> runUpload(task)
                    }
                }
            } catch (_: CancellationException) {
                // Handled by pauseTask / cancelTask
            } catch (e: Exception) {
                if (!pausedIds.contains(taskId) && !cancelledIds.contains(taskId)) {
                    updateTask(taskId) {
                        it.copy(
                            status = TransferStatus.FAILED,
                            speedBytesPerSec = 0L,
                            message = e.message ?: "传输失败"
                        )
                    }
                }
            } finally {
                activeJobs.remove(taskId)
            }
        }
        activeJobs[taskId] = job
    }

    private suspend fun runDownload(task: TransferTask) = withContext(Dispatchers.IO) {
        val creds = prefs.credentials.value
        val settings = prefs.settingsFlow.first()
        val ua = settings.customUserAgent.ifBlank { AppSettings.DEFAULT_MOBILE_UA }

        val urls = apiClient.getLocateDownloadUrls(creds, task.remotePath, ua)
        val tempFile = File(task.localPathOrUri)
        var existingBytes = if (tempFile.exists()) tempFile.length() else 0L
        if (task.totalBytes > 0L && existingBytes > task.totalBytes) {
            tempFile.delete()
            existingBytes = 0L
        }

        var lastError: Exception? = null
        var succeeded = false

        for (downloadUrl in urls) {
            if (pausedIds.contains(task.id) || cancelledIds.contains(task.id)) return@withContext
            try {
                val reqBuilder = Request.Builder()
                    .url(downloadUrl)
                    .header("Cookie", creds.cookieHeader())
                    .header("User-Agent", ua)
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                apiClient.downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IOException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IOException("空响应体")
                    val append = resp.code == 206 && existingBytes > 0L
                    if (!append) existingBytes = 0L
                    val totalSize = if (task.totalBytes > 0L) {
                        task.totalBytes
                    } else if (body.contentLength() > 0L) {
                        existingBytes + body.contentLength()
                    } else 0L

                    val raf = RandomAccessFile(tempFile, "rw")
                    raf.use { out ->
                        out.seek(existingBytes)
                        val buf = ByteArray(64 * 1024)
                        var downloaded = existingBytes
                        var lastTickMs = System.currentTimeMillis()
                        var bytesSinceTick = 0L

                        body.byteStream().use { input ->
                            while (true) {
                                if (pausedIds.contains(task.id) || cancelledIds.contains(task.id)) {
                                    return@withContext
                                }
                                val read = input.read(buf)
                                if (read == -1) break
                                out.write(buf, 0, read)
                                downloaded += read
                                bytesSinceTick += read

                                val now = System.currentTimeMillis()
                                val deltaMs = now - lastTickMs
                                if (deltaMs >= 400L) {
                                    val speed = (bytesSinceTick * 1000L) / deltaMs
                                    lastTickMs = now
                                    bytesSinceTick = 0L
                                    updateTask(task.id) {
                                        it.copy(
                                            totalBytes = totalSize,
                                            transferredBytes = downloaded,
                                            speedBytesPerSec = speed
                                        )
                                    }
                                }
                            }
                        }
                        updateTask(task.id) {
                            it.copy(
                                totalBytes = maxOf(totalSize, downloaded),
                                transferredBytes = downloaded,
                                speedBytesPerSec = 0L
                            )
                        }
                    }
                }
                succeeded = true
                break
            } catch (e: Exception) {
                lastError = e
            }
        }

        if (!succeeded) {
            throw lastError ?: IOException("所有下载节点均失败")
        }

        val savedLocation = saveToDownloads(tempFile, task.fileName)
        runCatching { tempFile.delete() }
        updateTask(task.id) {
            it.copy(
                status = TransferStatus.COMPLETED,
                speedBytesPerSec = 0L,
                transferredBytes = maxOf(it.totalBytes, it.transferredBytes),
                message = "已保存到 $savedLocation"
            )
        }
    }

    private fun saveToDownloads(tempFile: File, fileName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/VoiletPan")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("无法写入系统下载目录")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempFile).use { input -> input.copyTo(out, 64 * 1024) }
            } ?: throw IOException("无法打开下载输出流")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Downloads/VoiletPan/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "VoiletPan"
            )
            if (!dir.exists()) dir.mkdirs()
            var target = File(dir, fileName)
            if (target.exists()) {
                val base = fileName.substringBeforeLast('.')
                val ext = fileName.substringAfterLast('.', "")
                target = File(
                    dir,
                    if (ext.isNotEmpty()) "${base}_${System.currentTimeMillis()}.$ext"
                    else "${fileName}_${System.currentTimeMillis()}"
                )
            }
            FileInputStream(tempFile).use { input ->
                FileOutputStream(target).use { out -> input.copyTo(out, 64 * 1024) }
            }
            return target.absolutePath
        }
    }

    private suspend fun runUpload(task: TransferTask) = withContext(Dispatchers.IO) {
        val creds = prefs.credentials.value
        val settings = prefs.settingsFlow.first()
        val ua = settings.customUserAgent.ifBlank { AppSettings.DEFAULT_MOBILE_UA }
        val uri = Uri.parse(task.localPathOrUri)

        val chunkSize = 4 * 1024 * 1024 // 4MB Baidu PCS standard chunk size
        val resolver = context.contentResolver

        // Pass 1: compute block_list MD5s and exact size
        val md5List = mutableListOf<String>()
        var totalSize = 0L
        resolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(chunkSize)
            while (true) {
                val read = readFullChunk(input, buf)
                if (read <= 0) break
                totalSize += read
                val slice = if (read == buf.size) buf else buf.copyOf(read)
                md5List += LocateSign.md5Hex(slice)
            }
        } ?: throw IOException("无法读取待上传文件")

        if (md5List.isEmpty()) {
            md5List += LocateSign.md5Hex(ByteArray(0))
        }

        updateTask(task.id) { it.copy(totalBytes = totalSize) }
        val blockListJson = buildJsonArray { md5List.forEach { add(JsonPrimitive(it)) } }.toString()

        // Step 1: Precreate (also attempts Rapid Upload / 秒传)
        val precreate = apiClient.precreate(creds, task.remotePath, totalSize, blockListJson, ua)
        if (precreate.isRapidUpload) {
            updateTask(task.id) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    transferredBytes = totalSize,
                    speedBytesPerSec = 0L,
                    message = "秒传成功"
                )
            }
            return@withContext
        }

        // Step 2: Upload chunks via superfile2
        val uploadedMd5s = mutableListOf<String>()
        var uploadedBytes = 0L
        resolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(chunkSize)
            var partSeq = 0
            while (true) {
                if (pausedIds.contains(task.id) || cancelledIds.contains(task.id)) return@withContext
                val read = readFullChunk(input, buf)
                if (read <= 0) break
                val slice = if (read == buf.size) buf else buf.copyOf(read)
                val startMs = System.currentTimeMillis()
                val resp = apiClient.uploadChunk(
                    creds = creds,
                    remotePath = task.remotePath,
                    uploadId = precreate.uploadid,
                    partSeq = partSeq,
                    data = slice,
                    mobileUa = ua
                )
                val elapsedMs = maxOf(1L, System.currentTimeMillis() - startMs)
                uploadedBytes += read
                val speed = (read.toLong() * 1000L) / elapsedMs
                uploadedMd5s += resp.md5.ifBlank { md5List.getOrElse(partSeq) { "" } }
                updateTask(task.id) {
                    it.copy(transferredBytes = uploadedBytes, speedBytesPerSec = speed)
                }
                partSeq++
            }
        } ?: throw IOException("读取文件分片失败")

        // Step 3: Commit / Merge file
        val finalBlockList = buildJsonArray {
            (if (uploadedMd5s.isNotEmpty()) uploadedMd5s else md5List).forEach {
                add(JsonPrimitive(it))
            }
        }.toString()

        apiClient.createUploadedFile(
            creds = creds,
            remotePath = task.remotePath,
            fileSize = totalSize,
            uploadId = precreate.uploadid,
            blockListJson = finalBlockList,
            mobileUa = ua
        )

        updateTask(task.id) {
            it.copy(
                status = TransferStatus.COMPLETED,
                transferredBytes = totalSize,
                speedBytesPerSec = 0L,
                message = "上传完成"
            )
        }
    }

    private fun readFullChunk(input: java.io.InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read == -1) break
            offset += read
        }
        return offset
    }

    private fun queryUriMeta(uri: Uri): Pair<String, Long> {
        var name = "upload_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun updateTask(taskId: String, transform: (TransferTask) -> TransferTask) {
        _tasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }
}
