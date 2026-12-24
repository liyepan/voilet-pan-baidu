package com.linuxacme.voiletpan

import com.linuxacme.voiletpan.data.auth.VipInfoParser
import org.junit.Assert.assertEquals
import org.junit.Test

class VipParserTest {
    @Test
    fun parsesXpanNasUinfoSvip() {
        val body = """{"errno":0,"baidu_name":"tester","netdisk_name":"svip_user","uk":123456,"vip_type":2,"avatar_url":"https://example.com/a.jpg"}"""
        val res = VipInfoParser.parseXpanUinfo(body)
        assertEquals(2, res.vipType)
        assertEquals(123456L, res.uk)
        assertEquals("svip_user", res.username)
    }

    @Test
    fun parsesMembershipQueryProductNameSvipEvenWhenClusterIsVip() {
        val body = """{"currenttime":1700000000,"product_infos":[{"cluster":"vip","product_name":"svip2_nd","end_time":9999999999}]}"""
        assertEquals(2, VipInfoParser.parseMembershipQuery(body, nowSec = 1700000000L))
    }

    @Test
    fun parsesMembershipQueryNormalVip() {
        val body = """{"currenttime":1700000000,"product_infos":[{"cluster":"vip","product_name":"vip1_nd","end_time":9999999999}]}"""
        assertEquals(1, VipInfoParser.parseMembershipQuery(body, nowSec = 1700000000L))
    }

    @Test
    fun ignoresExpiredMembership() {
        val body = """{"currenttime":1700000000,"product_infos":[{"cluster":"vip","product_name":"svip2_nd","end_time":1600000000}]}"""
        assertEquals(0, VipInfoParser.parseMembershipQuery(body, nowSec = 1700000000L))
    }
}
