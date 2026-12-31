package com.example.ludo.desktop

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.TreeMap
import java.util.zip.Deflater
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM port of Morgan Android's `AgoraTokenBuilder` (Agora AccessToken2 "007" / RtcTokenBuilder2).
 * Uses `java.util.Base64` with zero Android dependencies and never hardcodes credentials.
 */
object DesktopAgoraTokenBuilder {
    private const val VERSION = "007"
    private const val HMAC_SHA256 = "HmacSHA256"
    private const val MAX_EXPIRE_SECONDS = 86_400

    const val SERVICE_TYPE_RTC: Short = 1
    const val PRIVILEGE_JOIN_CHANNEL: Short = 1
    const val PRIVILEGE_PUBLISH_AUDIO_STREAM: Short = 2

    private val secureRandom = SecureRandom()

    fun sanitizeCredential(raw: String?): String? {
        val trimmed = raw?.trim()?.trim('"', '\'')?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("YOUR_", ignoreCase = true) ||
            trimmed.startsWith("PASTE_", ignoreCase = true) ||
            trimmed.equals("null", ignoreCase = true)
        ) {
            return null
        }
        return trimmed
    }

    fun isValidHex32(value: String): Boolean {
        if (value.length != 32) return false
        return value.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' }
    }

    fun toAgoraUid(firebaseUid: String): Int =
        (firebaseUid.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)

    fun sanitizeChannelId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return cleaned.take(64).ifBlank { "morgan_voice" }
    }

    fun ludoChannelId(roomCode: String): String =
        sanitizeChannelId("ludo_${roomCode.trim().uppercase()}")

    fun buildRtcTokenWithUid(
        appId: String,
        appCertificate: String,
        channelName: String,
        uid: Int,
        expireSeconds: Int = MAX_EXPIRE_SECONDS,
        issueTsSeconds: Int = (System.currentTimeMillis() / 1000L).toInt(),
        salt: Int = secureRandom.nextInt(99_999_999) + 1
    ): String {
        val cleanId = sanitizeCredential(appId).orEmpty()
        val cleanCert = sanitizeCredential(appCertificate).orEmpty()
        if (!isValidHex32(cleanId) || !isValidHex32(cleanCert) || channelName.isBlank()) {
            return ""
        }

        val clampedExpire = expireSeconds.coerceIn(1, MAX_EXPIRE_SECONDS)
        val uidStr = if (uid == 0) "" else Integer.toUnsignedString(uid)

        val privileges = TreeMap<Short, Int>().apply {
            put(PRIVILEGE_JOIN_CHANNEL, clampedExpire)
            put(PRIVILEGE_PUBLISH_AUDIO_STREAM, clampedExpire)
        }

        val signingInfo = LittleEndianBuf().apply {
            putString(cleanId)
            putUint32(issueTsSeconds)
            putUint32(clampedExpire)
            putUint32(salt)
            putUint16(1.toShort())
            putUint16(SERVICE_TYPE_RTC)
            putIntMap(privileges)
            putString(channelName)
            putString(uidStr)
        }.toByteArray()

        val signingStep1 = hmacSha256(
            key = packUint32LE(issueTsSeconds),
            message = cleanCert.toByteArray(StandardCharsets.UTF_8)
        )
        val signingKey = hmacSha256(
            key = packUint32LE(salt),
            message = signingStep1
        )
        val signature = hmacSha256(key = signingKey, message = signingInfo)

        val payload = LittleEndianBuf().apply {
            putBytes(signature)
            putRaw(signingInfo)
        }.toByteArray()

        val encoded = Base64.getEncoder().encodeToString(zlibCompress(payload))
        return VERSION + encoded
    }

    fun isValidTokenFormat(token: String?): Boolean =
        !token.isNullOrBlank() && token.startsWith(VERSION) && token.length > VERSION.length + 12

    private fun packUint32LE(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    private fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(key, HMAC_SHA256))
        return mac.doFinal(message)
    }

    private fun zlibCompress(input: ByteArray): ByteArray {
        val deflater = Deflater()
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val chunk = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(chunk)
                if (count > 0) out.write(chunk, 0, count) else break
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private class LittleEndianBuf {
        private val out = ByteArrayOutputStream()

        fun putUint16(value: Short): LittleEndianBuf {
            val v = value.toInt()
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            return this
        }

        fun putUint32(value: Int): LittleEndianBuf {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 24) and 0xFF)
            return this
        }

        fun putBytes(bytes: ByteArray): LittleEndianBuf {
            putUint16(bytes.size.toShort())
            out.write(bytes)
            return this
        }

        fun putString(value: String): LittleEndianBuf =
            putBytes(value.toByteArray(StandardCharsets.UTF_8))

        fun putIntMap(map: TreeMap<Short, Int>): LittleEndianBuf {
            putUint16(map.size.toShort())
            for ((k, v) in map) {
                putUint16(k)
                putUint32(v)
            }
            return this
        }

        fun putRaw(bytes: ByteArray): LittleEndianBuf {
            out.write(bytes)
            return this
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }
}
