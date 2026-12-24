package com.linuxacme.voiletpan.data.auth

import com.linuxacme.voiletpan.data.model.BaiduAuthCredentials

object CookieParser {
    private val ILLEGAL_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    /**
     * Parses raw Cookie header string, semicolon/newline-separated pairs, or a bare BDUSS token.
     * Modeled after purepan / BaiduPCS-Rust cookie_login.rs.
     */
    fun parseCookieString(raw: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return result

        // Support pasting a bare BDUSS token directly without "BDUSS=" prefix
        if (!trimmed.contains('=') && !trimmed.contains(';') && !trimmed.contains('\n')) {
            result["BDUSS"] = trimmed
            return result
        }

        val parts = trimmed.split(';', '\n', '\r')
        for (rawPart in parts) {
            var part = rawPart.trim()
            if (part.isEmpty()) continue
            if (part.startsWith("cookie:", ignoreCase = true)) {
                part = part.substring(7).trim()
            }
            val eqIdx = part.indexOf('=')
            if (eqIdx <= 0) continue
            val key = part.substring(0, eqIdx).trim()
            val value = part.substring(eqIdx + 1).trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    fun toCredentials(rawInput: String, extraStoken: String = ""): BaiduAuthCredentials? {
        val map = parseCookieString(rawInput)
        val bduss = map["BDUSS"] ?: map.entries.firstOrNull { it.key.equals("BDUSS", ignoreCase = true) }?.value
        if (bduss.isNullOrBlank()) return null

        val stoken = extraStoken.trim().ifBlank {
            map["STOKEN"] ?: map.entries.firstOrNull { it.key.equals("STOKEN", ignoreCase = true) }?.value.orEmpty()
        }
        val ptoken = map["PTOKEN"] ?: map.entries.firstOrNull { it.key.equals("PTOKEN", ignoreCase = true) }?.value.orEmpty()

        return BaiduAuthCredentials(
            bduss = bduss,
            stoken = stoken,
            ptoken = ptoken,
            rawCookie = rawInput.trim()
        )
    }

    fun validateFilename(name: String): String? {
        if (name.isEmpty()) return "名称不能为空"
        if (name.length > 255) return "名称过长（最长 255 个字符）"
        if (name == "." || name == "..") return "名称不能为 $name"
        val illegal = name.firstOrNull { it in ILLEGAL_CHARS }
        if (illegal != null) return "名称包含非法字符: $illegal"
        if (name.any { it.code < 0x20 || it.code == 0x7F }) return "名称不能包含控制字符"
        if (name.startsWith(' ') || name.endsWith(' ')) return "名称不能以空格开头或结尾"
        if (name.endsWith('.')) return "名称不能以 . 结尾"
        val stem = name.substringBefore('.').uppercase()
        if (stem in RESERVED_NAMES) return "名称不能使用系统保留词: $stem"
        return null
    }
}
