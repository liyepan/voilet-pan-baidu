package com.linuxacme.voiletpan.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BaiduAuthCredentials(
    val bduss: String = "",
    val stoken: String = "",
    val ptoken: String = "",
    val rawCookie: String = "",
    val bdstoken: String = "",
    val uid: Long = 0L,
    val username: String = "",
    val avatarUrl: String = "",
    val vipType: Int = 0
) {
    val isLoggedIn: Boolean
        get() = bduss.isNotBlank()

    fun cookieHeader(): String {
        val parts = mutableListOf<String>()
        if (bduss.isNotBlank()) parts += "BDUSS=$bduss"
        if (stoken.isNotBlank()) parts += "STOKEN=$stoken"
        if (ptoken.isNotBlank()) parts += "PTOKEN=$ptoken"
        return parts.joinToString("; ")
    }

    fun bdussOnlyCookie(): String = if (bduss.isNotBlank()) "BDUSS=$bduss" else ""

    fun vipLabel(): String = when (vipType) {
        2 -> "超级会员 SVIP"
        1 -> "普通会员 VIP"
        else -> "普通用户"
    }
}

@Serializable
data class QuotaInfo(
    val errno: Int = 0,
    val total: Long = 0L,
    val used: Long = 0L,
    val free: Long = 0L
) {
    val usageRatio: Float
        get() = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
data class FileThumbs(
    val url1: String? = null,
    val url2: String? = null,
    val url3: String? = null,
    val icon: String? = null
) {
    fun bestUrl(): String? = url3 ?: url2 ?: url1 ?: icon
}

@Serializable
data class FileItem(
    @SerialName("fs_id") val fsId: Long = 0L,
    val path: String = "",
    @SerialName("server_filename") val serverFilename: String = "",
    val size: Long = 0L,
    @SerialName("isdir") val isDirInt: Int = 0,
    val category: Int = 6,
    val md5: String = "",
    @SerialName("server_ctime") val serverCtime: Long = 0L,
    @SerialName("server_mtime") val serverMtime: Long = 0L,
    @SerialName("local_ctime") val localCtime: Long = 0L,
    @SerialName("local_mtime") val localMtime: Long = 0L,
    val thumbs: FileThumbs? = null
) {
    val isDir: Boolean get() = isDirInt == 1
    val parentPath: String
        get() {
            val idx = path.lastIndexOf('/')
            return if (idx <= 0) "/" else path.substring(0, idx)
        }
}

@Serializable
data class FileListResponse(
    val errno: Int = 0,
    val errmsg: String = "",
    val list: List<FileItem> = emptyList()
)

@Serializable
data class PrecreateResponse(
    val errno: Int = 0,
    val errmsg: String = "",
    val path: String = "",
    val uploadid: String = "",
    @SerialName("return_type") val returnType: Int = 0,
    @SerialName("block_list") val blockList: List<Int> = emptyList()
) {
    val isRapidUpload: Boolean get() = returnType == 2
}

@Serializable
data class UploadChunkResponse(
    val md5: String = "",
    @SerialName("error_code") val errorCode: Int = 0,
    @SerialName("error_msg") val errorMsg: String = ""
)

@Serializable
data class CreateFileResponse(
    val errno: Int = 0,
    val errmsg: String = "",
    @SerialName("fs_id") val fsId: Long = 0L,
    val path: String = "",
    val size: Long = 0L
)

enum class SortField(val apiValue: String, val label: String) {
    NAME("name", "按名称"),
    TIME("time", "按修改时间"),
    SIZE("size", "按大小")
}

enum class FileCategory(val apiValue: Int?, val label: String) {
    ALL(null, "全部"),
    IMAGE(3, "图片"),
    VIDEO(1, "视频"),
    DOCUMENT(4, "文档"),
    AUDIO(2, "音频"),
    APP_ARCHIVE(5, "应用/其他")
}

enum class HolidayThemeMode(val label: String) {
    AUTO("自动（12/25）"),
    ALWAYS_CHRISTMAS("始终开启"),
    OFF("关闭")
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

data class AppSettings(
    val dynamicColor: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val downloadConcurrency: Int = 3,
    val customUserAgent: String = DEFAULT_MOBILE_UA,
    val isGridView: Boolean = false,
    val sortField: SortField = SortField.NAME,
    val sortDesc: Boolean = false,
    val clipboardAutoCapture: Boolean = true,
    val holidayThemeMode: HolidayThemeMode = HolidayThemeMode.AUTO
) {
    companion object {
        const val DEFAULT_MOBILE_UA =
            "netdisk;P2SP;3.0.0.8;netdisk;11.12.3;ANG-AN00;android-android;10.0;JSbridge4.4.0;jointBridge;1.1.0;"
        const val DEFAULT_WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}

enum class TransferType { DOWNLOAD, UPLOAD }

enum class TransferStatus(val label: String) {
    QUEUED("等待中"),
    RUNNING("传输中"),
    PAUSED("已暂停"),
    COMPLETED("已完成"),
    FAILED("失败"),
    CANCELLED("已取消")
}

data class TransferTask(
    val id: String,
    val type: TransferType,
    val fileName: String,
    val remotePath: String,
    val localPathOrUri: String,
    val totalBytes: Long,
    val transferredBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: TransferStatus = TransferStatus.QUEUED,
    val message: String? = null,
    val fsId: Long = 0L,
    val relativeSubDir: String = "",
    val savedUriOrPath: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (totalBytes > 0L) (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}


data class ParsedShareLink(
    val surl: String,
    val pwd: String = "",
    val normalizedUrl: String = "https://pan.baidu.com/s/1$surl"
) {
    val dedupKey: String get() = "${surl}|${pwd.lowercase()}"
}

data class ShareListResult(
    val shareId: String,
    val uk: String,
    val title: String,
    val randsk: String,
    val files: List<FileItem>
)

@Serializable
data class ShareSubscription(
    val id: String,
    val surl: String,
    val shareUrl: String,
    val pwd: String = "",
    val title: String = "",
    val targetPath: String = "/",
    val knownFsIds: Set<Long> = emptySet(),
    val enabled: Boolean = true,
    val lastCheckedAt: Long = 0L,
    val lastStatus: String = "尚未同步",
    val totalSavedCount: Int = 0
)

data class BaiduGroup(
    val gid: String,
    val name: String,
    val avatarUrl: String = "",
    val memberCount: Int = 0
)

data class BaiduFriend(
    val uk: Long,
    val uname: String,
    val nickName: String = "",
    val remark: String = "",
    val avatarUrl: String = ""
) {
    val displayName: String
        get() = remark.ifBlank { nickName.ifBlank { uname.ifBlank { "用户 $uk" } } }
}

data class MboxSharedEntry(
    val msgId: String,
    val fromUk: Long,
    val fromName: String = "",
    val ctime: Long = 0L,
    val file: FileItem
)
