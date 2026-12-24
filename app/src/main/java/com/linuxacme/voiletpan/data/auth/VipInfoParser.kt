package com.linuxacme.voiletpan.data.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class XpanUinfoResult(
    val vipType: Int = 0,
    val uk: Long = 0L,
    val username: String = "",
    val avatarUrl: String = ""
)

object VipInfoParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseXpanUinfo(jsonBody: String): XpanUinfoResult {
        val root = runCatching { json.parseToJsonElement(jsonBody).jsonObject }.getOrNull()
            ?: return XpanUinfoResult()
        val vipType = root["vip_type"]?.jsonPrimitive?.intOrNull ?: 0
        val uk = root["uk"]?.jsonPrimitive?.longOrNull ?: 0L
        val username = root["netdisk_name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: root["baidu_name"]?.jsonPrimitive?.content.orEmpty()
        val avatarUrl = root["avatar_url"]?.jsonPrimitive?.content.orEmpty()
        return XpanUinfoResult(
            vipType = vipType.coerceIn(0, 2),
            uk = uk,
            username = username,
            avatarUrl = avatarUrl
        )
    }

    fun parseMembershipQuery(
        jsonBody: String,
        nowSec: Long = System.currentTimeMillis() / 1000L
    ): Int {
        val root = runCatching { json.parseToJsonElement(jsonBody).jsonObject }.getOrNull()
            ?: return 0
        var vipLevel = 0

        val curTime = root["currenttime"]?.jsonPrimitive?.longOrNull
            ?: root["current_time"]?.jsonPrimitive?.longOrNull
            ?: nowSec

        val productInfos = root["product_infos"] as? JsonArray
        productInfos?.forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val endTime = obj["end_time"]?.jsonPrimitive?.longOrNull ?: 0L
            val status = obj["status"]?.jsonPrimitive?.intOrNull
            val isActive = endTime > curTime || (endTime == 0L && status == 0)
            if (isActive) {
                val productName = obj["product_name"]?.jsonPrimitive?.content.orEmpty()
                val cluster = obj["cluster"]?.jsonPrimitive?.content.orEmpty()
                val detailCluster = obj["detail_cluster"]?.jsonPrimitive?.content.orEmpty()
                val combined = "$productName $cluster $detailCluster"
                when {
                    combined.contains("svip", ignoreCase = true) -> vipLevel = maxOf(vipLevel, 2)
                    combined.contains("vip", ignoreCase = true) -> vipLevel = maxOf(vipLevel, 1)
                }
            }
        }

        // Check top-level cur_svip_type / reminder.svip / user_info.is_svip / is_vip
        val curSvipType = root["cur_svip_type"]?.jsonPrimitive?.intOrNull ?: 0
        if (curSvipType > 0) vipLevel = maxOf(vipLevel, 2)

        val reminder = root["reminder"] as? JsonObject
        val svipReminder = reminder?.get("svip") as? JsonObject
        if ((svipReminder?.get("leftseconds")?.jsonPrimitive?.longOrNull ?: 0L) > 0L) {
            vipLevel = maxOf(vipLevel, 2)
        }
        val vipReminder = reminder?.get("vip") as? JsonObject
        if ((vipReminder?.get("leftseconds")?.jsonPrimitive?.longOrNull ?: 0L) > 0L) {
            vipLevel = maxOf(vipLevel, 1)
        }

        val userInfo = root["user_info"] as? JsonObject
        if ((userInfo?.get("is_svip")?.jsonPrimitive?.intOrNull ?: 0) == 1) {
            vipLevel = maxOf(vipLevel, 2)
        } else if ((userInfo?.get("is_vip")?.jsonPrimitive?.intOrNull ?: 0) == 1) {
            vipLevel = maxOf(vipLevel, 1)
        }

        return vipLevel
    }

    fun parseLoginInfoVip(loginInfo: JsonObject?): Int {
        if (loginInfo == null) return 0
        var vipLevel = 0
        val vipType = loginInfo["vip_type"]?.jsonPrimitive?.intOrNull
            ?: loginInfo["vip_identity"]?.jsonPrimitive?.intOrNull
            ?: 0
        vipLevel = maxOf(vipLevel, vipType.coerceIn(0, 2))
        if ((loginInfo["is_svip"]?.jsonPrimitive?.intOrNull ?: 0) == 1) {
            vipLevel = maxOf(vipLevel, 2)
        } else if ((loginInfo["is_vip"]?.jsonPrimitive?.intOrNull ?: 0) == 1) {
            vipLevel = maxOf(vipLevel, 1)
        }
        return vipLevel
    }
}
