package com.linuxacme.voiletpan.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.linuxacme.voiletpan.data.model.FileItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")
private val VIDEO_EXTS = setOf("mp4", "mkv", "avi", "mov", "flv", "webm", "wmv")
private val AUDIO_EXTS = setOf("mp3", "flac", "wav", "aac", "ogg", "m4a")
private val DOC_EXTS = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md")
private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
private val BYTE_UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

private val TIMESTAMP_FORMATTER = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
}

fun fileIconFor(item: FileItem): ImageVector {
    if (item.isDir) return Icons.Rounded.Folder
    val ext = item.serverFilename.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        ext in IMAGE_EXTS || item.category == 3 -> Icons.Rounded.Image
        ext in VIDEO_EXTS || item.category == 1 -> Icons.Rounded.Movie
        ext in AUDIO_EXTS || item.category == 2 -> Icons.Rounded.AudioFile
        ext == "pdf" -> Icons.Rounded.PictureAsPdf
        ext in DOC_EXTS || item.category == 4 -> Icons.Rounded.Description
        ext in ARCHIVE_EXTS -> Icons.Rounded.FolderZip
        ext == "apk" -> Icons.Rounded.Android
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
}

fun fileTintFor(item: FileItem): Color {
    if (item.isDir) return Color(0xFFFFB300)
    val ext = item.serverFilename.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        ext in IMAGE_EXTS || item.category == 3 -> Color(0xFF43A047)
        ext in VIDEO_EXTS || item.category == 1 -> Color(0xFFE53935)
        ext in AUDIO_EXTS || item.category == 2 -> Color(0xFF8E24AA)
        ext == "pdf" -> Color(0xFFD81B60)
        ext in DOC_EXTS || item.category == 4 -> Color(0xFF1E88E5)
        ext in ARCHIVE_EXTS -> Color(0xFFFB8C00)
        ext == "apk" -> Color(0xFF00ACC1)
        else -> Color(0xFF757575)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < BYTE_UNITS.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx == 0) {
        String.format(Locale.US, "%d %s", bytes, BYTE_UNITS[unitIdx])
    } else {
        String.format(Locale.US, "%.2f %s", value, BYTE_UNITS[unitIdx])
    }
}

fun formatSpeed(bytesPerSec: Long): String = if (bytesPerSec <= 0L) "0 B/s" else "${formatBytes(bytesPerSec)}/s"

fun formatTimestamp(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return "-"
    val sdf = TIMESTAMP_FORMATTER.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(epochSeconds * 1000L))
}
