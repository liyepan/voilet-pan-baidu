package com.linuxacme.voiletpan

import com.linuxacme.voiletpan.data.auth.LocateSign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocateSignTest {
    @Test
    fun generateDevUidMatchesBaiduPcsRustVector() {
        assertEquals("D41D8CD98F00B204E9800998ECF8427E|0", LocateSign.generateDevUid(""))
        val devUid = LocateSign.generateDevUid("test_bduss")
        assertTrue(devUid.endsWith("|0"))
        assertEquals(34, devUid.length)
    }

    @Test
    fun createLocateSignProducesDeterministicSha1Rand() {
        val sign1 = LocateSign.create(uid = 123456L, bduss = "sample_bduss", timeSec = 1700000000L)
        val sign2 = LocateSign.create(uid = 123456L, bduss = "sample_bduss", timeSec = 1700000000L)
        assertEquals(sign1.rand, sign2.rand)
        assertEquals(40, sign1.rand.length)
        assertEquals(sign1.devUid, sign1.toQueryParams()["devuid"])
        assertEquals(sign1.devUid, sign1.toQueryParams()["cuid"])
    }
}
