package com.linuxacme.voiletpan.data.share

import com.linuxacme.voiletpan.data.model.ParsedShareLink

object ShareLinkParser {
    private val SHORT_LINK_REGEX = Regex(
        """https?://(?:pan|yun)\.baidu\.com/s/([A-Za-z0-9_-]{4,64})(?:[?#][^\s\u4e00-\u9fa5]*)?""",
        RegexOption.IGNORE_CASE
    )

    private val INIT_LINK_REGEX = Regex(
        """https?://(?:pan|yun)\.baidu\.com/share/init\?[^\s\u4e00-\u9fa5]*""",
        RegexOption.IGNORE_CASE
    )

    private val QUERY_SURL_REGEX = Regex("""(?:[?&])surl=([A-Za-z0-9_-]{4,64})""", RegexOption.IGNORE_CASE)
    private val QUERY_PWD_REGEX = Regex("""(?:[?&])pwd=([A-Za-z0-9]{3,8})""", RegexOption.IGNORE_CASE)
    private val TEXT_PWD_REGEX = Regex(
        """(?:提取码|密码|访问码|提取密码|code|pwd)\s*[:：]?\s*([A-Za-z0-9]{4})""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawText: String?): ParsedShareLink? {
        if (rawText.isNullOrBlank()) return null
        val text = rawText.trim()

        var surl: String? = null
        var matchedUrl: String? = null

        val shortMatch = SHORT_LINK_REGEX.find(text)
        if (shortMatch != null) {
            matchedUrl = shortMatch.value
            val rawKey = shortMatch.groupValues[1]
            surl = if (rawKey.startsWith("1") && rawKey.length > 1) rawKey.substring(1) else rawKey
        } else {
            val initMatch = INIT_LINK_REGEX.find(text)
            if (initMatch != null) {
                matchedUrl = initMatch.value
                val qSurl = QUERY_SURL_REGEX.find(matchedUrl)?.groupValues?.getOrNull(1)
                if (!qSurl.isNullOrBlank()) {
                    surl = qSurl
                }
            }
        }

        if (surl.isNullOrBlank()) return null

        val pwdFromQuery = matchedUrl?.let { QUERY_PWD_REGEX.find(it)?.groupValues?.getOrNull(1) }
        val pwdFromText = TEXT_PWD_REGEX.find(text)?.groupValues?.getOrNull(1)
        val pwd = (pwdFromQuery ?: pwdFromText).orEmpty().trim()

        val normalized = buildString {
            append("https://pan.baidu.com/s/1").append(surl)
            if (pwd.isNotEmpty()) append("?pwd=").append(pwd)
        }

        return ParsedShareLink(
            surl = surl,
            pwd = pwd,
            normalizedUrl = normalized
        )
    }
}
