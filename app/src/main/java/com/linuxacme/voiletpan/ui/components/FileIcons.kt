package com.linuxacme.voiletpan.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.linuxacme.voiletpan.data.model.FileItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun fileIconFor(item: FileItem): ImageVector {
    if (item.isDir) return Icons.Rounded.Folder
    val ext = item.serverFilename.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic") || item.category == 3 ->
            Icons.Rounded.Image
        ext in setOf("mp4", "mkv", "avi", "mov", "flv", "webm", "wmv") || item.category == 1 ->
            Icons.Rounded.Movie
        ext in setOf("mp3", "flac", "wav", "aac", "ogg", "m4a") || item.category == 2 ->
            Icons.Rounded.AudioFile
        ext == "pdf" -> Icons.Rounded.PictureAsPdf
        ext in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md") || item.category == 4 ->
            Icons.Rounded.Description
        ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") ->
            Icons.Rounded.FolderZip
        ext == "apk" -> Icons.Rounded.Android
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
}

@Composable
fun fileTintFor(item: FileItem): Color {
    if (item.isDir) return Color(0xFFFFB300)
    val ext = item.serverFilename.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic") || item.category == 3 ->
            Color(0xFF43A047)
        ext in setOf("mp4", "mkv", "avi", "mov", "flv", "webm", "wmv") || item.category == 1 ->
            Color(0xFFE53935)
        ext in setOf("mp3", "flac", "wav", "aac", "ogg", "m4a") || item.category == 2 ->
            Color(0xFF8E24AA)
        ext == "pdf" -> Color(0xFFD81B60)
        ext in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md") || item.category == 4 ->
            Color(0xFF1E88E5)
        ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") ->
            Color(0xFFFB8C00)
        ext == "apk" -> Color(0xFF00ACC1)
        else -> Color(0xFF757575)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx == 0) {
        String.format(Locale.US, "%d %s", bytes, units[unitIdx])
    } else {
        String.format(Locale.US, "%.2f %s", value, units[unitIdx])
    }
}

fun formatSpeed(bytesPerSec: Long): String = if (bytesPerSec <= 0L) "0 B/s" else "${formatBytes(bytesPerSec)}/s"

fun formatTimestamp(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return "-"
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(epochSeconds * 1000L))
}
