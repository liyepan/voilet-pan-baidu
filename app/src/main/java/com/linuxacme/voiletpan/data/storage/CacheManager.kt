package com.linuxacme.voiletpan.data.storage

import android.content.Context
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object CacheManager {

    suspend fun calculateCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        var total = 0L
        total += dirSize(context.cacheDir)
        context.externalCacheDir?.let { total += dirSize(it) }
        total += orphanedTempSize(context.filesDir)
        total
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearAllCache(
        context: Context,
        protectedFilePaths: Set<String> = emptySet()
    ): Long = withContext(Dispatchers.IO) {
        val before = calculateCacheSizeBytes(context)

        // Clear Coil memory and disk cache
        runCatching {
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }

        // Clear internal and external cache directories (skip active transfer temp files)
        deleteDirContents(context.cacheDir, protectedFilePaths)
        context.externalCacheDir?.let { deleteDirContents(it, protectedFilePaths) }

        // Clear any orphaned .part / .tmp files in filesDir
        deleteOrphanedTemps(context.filesDir, protectedFilePaths)

        val after = calculateCacheSizeBytes(context)
        maxOf(0L, before - after)
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += dirSize(child)
        }
        return sum
    }

    private fun orphanedTempSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var sum = 0L
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                sum += orphanedTempSize(child)
            } else if (isTempFile(child)) {
                sum += child.length()
            }
        }
        return sum
    }

    private fun deleteDirContents(dir: File?, protectedPaths: Set<String>) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                deleteDirContents(child, protectedPaths)
                if (child.listFiles().isNullOrEmpty()) {
                    runCatching { child.delete() }
                }
            } else if (child.absolutePath !in protectedPaths) {
                runCatching { child.delete() }
            }
        }
    }

    private fun deleteOrphanedTemps(dir: File?, protectedPaths: Set<String>) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                deleteOrphanedTemps(child, protectedPaths)
            } else if (isTempFile(child) && child.absolutePath !in protectedPaths) {
                runCatching { child.delete() }
            }
        }
    }

    private fun isTempFile(file: File): Boolean {
        val name = file.name.lowercase()
        return name.endsWith(".part") || name.endsWith(".tmp") || name.startsWith("dl_")
    }
}
