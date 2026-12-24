package com.linuxacme.voiletpan.data.auth

import java.security.MessageDigest

/**
 * Baidu PCS LocateDownload signature generator adapted from BaiduPCS-Rust / BaiduPCS-Go.
 */
data class LocateSign(
    val time: Long,
    val rand: String,
    val devUid: String
) {
    fun toQueryParams(): Map<String, String> = mapOf(
        "time" to time.toString(),
        "rand" to rand,
        "devuid" to devUid,
        "cuid" to devUid
    )

    companion object {
        private const val MAGIC_STRING = "ebrcUYiuxaZv2XGu7KIYKxUrqfnOfpDF"

        fun generateDevUid(bduss: String): String {
            val md5Hex = md5Hex(bduss.toByteArray(Charsets.UTF_8)).uppercase()
            return "$md5Hex|0"
        }

        fun create(
            uid: Long,
            bduss: String,
            timeSec: Long = System.currentTimeMillis() / 1000L,
            devUid: String = generateDevUid(bduss)
        ): LocateSign {
            val bdussSha1 = sha1Hex(bduss.toByteArray(Charsets.UTF_8))
            val payload = "$bdussSha1$uid$MAGIC_STRING$timeSec$devUid"
            val rand = sha1Hex(payload.toByteArray(Charsets.UTF_8))
            return LocateSign(time = timeSec, rand = rand, devUid = devUid)
        }

        fun md5Hex(bytes: ByteArray): String = digestHex("MD5", bytes)

        fun sha1Hex(bytes: ByteArray): String = digestHex("SHA-1", bytes)

        private fun digestHex(algorithm: String, bytes: ByteArray): String {
            val digest = MessageDigest.getInstance(algorithm).digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append(String.format("%02x", b))
            }
            return sb.toString()
        }
    }
}
