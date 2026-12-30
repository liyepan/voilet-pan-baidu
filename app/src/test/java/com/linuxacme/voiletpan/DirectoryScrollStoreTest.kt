package com.linuxacme.voiletpan

import com.linuxacme.voiletpan.ui.viewmodel.DirectoryScrollStore
import com.linuxacme.voiletpan.ui.viewmodel.ScrollPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryScrollStoreTest {

    @Test
    fun unseenFolderDefaultsToTop() {
        val store = DirectoryScrollStore()
        assertEquals(ScrollPosition(0, 0), store.get("/unknown"))
        assertFalse(store.hasSaved("/unknown"))
    }

    @Test
    fun savesAndRestoresNormalizedDirectoryPaths() {
        val store = DirectoryScrollStore()
        store.save("/Docs/", 18, 240)
        assertTrue(store.hasSaved("/Docs"))
        assertEquals(ScrollPosition(18, 240), store.get("/Docs"))
        assertEquals(ScrollPosition(18, 240), store.get("/Docs/"))

        store.save("", 5, 42)
        assertEquals(ScrollPosition(5, 42), store.get("/"))
    }

    @Test
    fun clampsNegativeIndicesAndOffsets() {
        val store = DirectoryScrollStore()
        store.save("/Media", -3, -100)
        assertEquals(ScrollPosition(0, 0), store.get("/Media"))
    }

    @Test
    fun clearingChildFolderPreservesParentPosition() {
        val store = DirectoryScrollStore()
        store.save("/", 12, 88)
        store.save("/Photos", 4, 16)

        store.clear("/Photos")
        assertFalse(store.hasSaved("/Photos"))
        assertEquals(ScrollPosition(0, 0), store.get("/Photos"))
        assertEquals(ScrollPosition(12, 88), store.get("/"))

        store.clear()
        assertFalse(store.hasSaved("/"))
    }
}
