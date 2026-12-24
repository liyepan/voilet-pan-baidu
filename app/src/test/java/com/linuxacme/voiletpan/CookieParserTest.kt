package com.linuxacme.voiletpan

import com.linuxacme.voiletpan.data.auth.CookieParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CookieParserTest {
    @Test
    fun parsesStandardCookieHeader() {
        val creds = CookieParser.toCredentials("Cookie: BDUSS=abc123; STOKEN=xyz789; PTOKEN=p001")
        assertNotNull(creds)
        assertEquals("abc123", creds!!.bduss)
        assertEquals("xyz789", creds.stoken)
        assertEquals("p001", creds.ptoken)
    }

    @Test
    fun parsesBareBdussValue() {
        val creds = CookieParser.toCredentials("bare_bduss_token_value", extraStoken = "my_stoken")
        assertNotNull(creds)
        assertEquals("bare_bduss_token_value", creds!!.bduss)
        assertEquals("my_stoken", creds.stoken)
    }

    @Test
    fun validatesFilenames() {
        assertNull(CookieParser.validateFilename("document_2026.pdf"))
        assertNotNull(CookieParser.validateFilename(""))
        assertNotNull(CookieParser.validateFilename("bad/name.txt"))
        assertNotNull(CookieParser.validateFilename("CON.txt"))
        assertNotNull(CookieParser.validateFilename("trailing."))
    }
}
