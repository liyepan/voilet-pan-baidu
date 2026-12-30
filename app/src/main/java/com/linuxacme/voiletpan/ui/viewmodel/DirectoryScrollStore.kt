package com.linuxacme.voiletpan.ui.viewmodel

data class ScrollPosition(
    val index: Int = 0,
    val offset: Int = 0
)

/**
 * Remembers per-directory scroll positions so navigating back to a parent folder
 * restores the user's previous scroll offset in both list and grid views.
 */
class DirectoryScrollStore {
    private val positions = LinkedHashMap<String, ScrollPosition>()

    fun save(path: String, index: Int, offset: Int) {
        positions[normalize(path)] = ScrollPosition(
            index = index.coerceAtLeast(0),
            offset = offset.coerceAtLeast(0)
        )
    }

    fun get(path: String): ScrollPosition =
        positions[normalize(path)] ?: ScrollPosition(0, 0)

    fun hasSaved(path: String): Boolean = normalize(path) in positions

    fun clear(path: String? = null) {
        if (path == null) {
            positions.clear()
        } else {
            positions.remove(normalize(path))
        }
    }

    private fun normalize(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isEmpty() || trimmed == "/") return "/"
        return trimmed.trimEnd('/')
    }
}
