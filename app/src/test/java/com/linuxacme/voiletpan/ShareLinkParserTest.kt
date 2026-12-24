package com.linuxacme.voiletpan

import com.linuxacme.voiletpan.data.share.ShareLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ShareLinkParserTest {
    @Test
    fun parsesShortSurlWithThreeCharPwd() {
        val parsed = ShareLinkParser.parse("https://pan.baidu.com/s/1ntz7vgl?pwd=pwd")
        assertNotNull(parsed)
        assertEquals("ntz7vgl", parsed!!.surl)
        assertEquals("pwd", parsed.pwd)
    }

    @Test
    fun parsesStandardSurlWithFourCharPwd() {
        val parsed = ShareLinkParser.parse("https://pan.baidu.com/s/1tuJW74dKwFYnT_DKhwOT8w?pwd=6666")
        assertNotNull(parsed)
        assertEquals("tuJW74dKwFYnT_DKhwOT8w", parsed!!.surl)
        assertEquals("6666", parsed.pwd)
    }

    @Test
    fun parsesChineseShareCopyText() {
        val raw = "通过网盘分享的文件：资料合集\n链接: https://pan.baidu.com/s/1AbCdEfGh123456 提取码: aB9z 复制这段内容后打开百度网盘"
        val parsed = ShareLinkParser.parse(raw)
        assertNotNull(parsed)
        assertEquals("AbCdEfGh123456", parsed!!.surl)
        assertEquals("aB9z", parsed.pwd)
    }

    @Test
    fun parsesShareInitUrl() {
        val parsed = ShareLinkParser.parse("https://pan.baidu.com/share/init?surl=xyz98765&pwd=9988")
        assertNotNull(parsed)
        assertEquals("xyz98765", parsed!!.surl)
        assertEquals("9988", parsed.pwd)
    }

    @Test
    fun returnsNullForNonBaiduLinks() {
        assertNull(ShareLinkParser.parse("https://github.com/d4go/purepan"))
        assertNull(ShareLinkParser.parse("hello world"))
        assertNull(ShareLinkParser.parse(""))
    }
}
