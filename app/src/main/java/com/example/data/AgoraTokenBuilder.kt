package com.example.data

import android.util.Base64
import com.example.BuildConfig
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.TreeMap
import java.util.zip.Deflater
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin implementation of Agora's official AccessToken2 ("007") / RtcTokenBuilder2
 * specification (matching AgoraIO/Tools DynamicKey `AccessToken2.java` and `RtcTokenBuilder2.java`).
 *
 * Credentials are injected securely via BuildConfig from AI Studio Secrets (`AGORA_APP_ID` and
 * `AGORA_APP_CERTIFICATE`), never hardcoded in source control.
 */
object AgoraTokenBuilder {
    private const val VERSION = "007"
    private const val HMAC_SHA256 = "HmacSHA256"
    private const val MAX_EXPIRE_SECONDS = 86_400

    const val SERVICE_TYPE_RTC: Short = 1
    const val PRIVILEGE_JOIN_CHANNEL: Short = 1
    const val PRIVILEGE_PUBLISH_AUDIO_STREAM: Short = 2

    private val secureRandom = SecureRandom()

    fun resolveAppId(): String? = sanitizeCredential(BuildConfig.AGORA_APP_ID)

    fun resolveAppCertificate(): String? = sanitizeCredential(BuildConfig.AGORA_APP_CERTIFICATE)

    fun diagnosticCredentialStatus(): String {
        val idLen = resolveAppId()?.length ?: 0
        val certLen = resolveAppCertificate()?.length ?: 0
        return "appIdLen=$idLen, certLen=$certLen"
    }

    private fun sanitizeCredential(raw: String?): String? {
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

    /**
     * Generates an Agora AccessToken2 ("007") RTC broadcaster audio token using credentials
     * from `BuildConfig.AGORA_APP_ID` and `BuildConfig.AGORA_APP_CERTIFICATE`.
     *
     * Returns an empty string if credentials are missing or invalid.
     */
    fun buildRtcTokenWithUid(
        channelName: String,
        uid: Int,
        expireSeconds: Int = MAX_EXPIRE_SECONDS
    ): String {
        val appId = resolveAppId() ?: return ""
        val appCertificate = resolveAppCertificate() ?: return ""
        return buildRtcTokenWithUid(
            appId = appId,
            appCertificate = appCertificate,
            channelName = channelName,
            uid = uid,
            expireSeconds = expireSeconds
        )
    }

    /**
     * Generates an Agora AccessToken2 ("007") RTC token for [channelName] and [uid] with
     * `PRIVILEGE_JOIN_CHANNEL (1)` and `PRIVILEGE_PUBLISH_AUDIO_STREAM (2)`.
     */
    fun buildRtcTokenWithUid(
        appId: String,
        appCertificate: String,
        channelName: String,
        uid: Int,
        expireSeconds: Int = MAX_EXPIRE_SECONDS,
        issueTsSeconds: Int = (System.currentTimeMillis() / 1000L).toInt(),
        salt: Int = secureRandom.nextInt(99_999_999) + 1
    ): String {
        if (!isValidHex32(appId) || !isValidHex32(appCertificate) || channelName.isBlank()) {
            return ""
        }

        val clampedExpire = expireSeconds.coerceIn(1, MAX_EXPIRE_SECONDS)
        val uidStr = if (uid == 0) "" else Integer.toUnsignedString(uid)

        // 1. Pack ServiceRtc (serviceType = 1, sorted privileges map, channelName, uidStr)
        val privileges = TreeMap<Short, Int>().apply {
            put(PRIVILEGE_JOIN_CHANNEL, clampedExpire)
            put(PRIVILEGE_PUBLISH_AUDIO_STREAM, clampedExpire)
        }

        val signingInfoBuf = LittleEndianBuf().apply {
            putString(appId)
            putUint32(issueTsSeconds)
            putUint32(clampedExpire)
            putUint32(salt)
            putUint16(1.toShort()) // 1 service (ServiceRtc)
            // ServiceRtc.pack()
            putUint16(SERVICE_TYPE_RTC)
            putIntMap(privileges)
            putString(channelName)
            putString(uidStr)
        }
        val signingInfo = signingInfoBuf.toByteArray()

        // 2. Chained HMAC-SHA256 signing key derivation (exact Agora AccessToken2 order):
        //    signing1 = HMAC(key = packUint32(issueTs), msg = appCertificate)
        //    signing2 = HMAC(key = packUint32(salt),    msg = signing1)
        //    signature = HMAC(key = signing2,           msg = signingInfo)
        val signingStep1 = hmacSha256(
            key = packUint32LE(issueTsSeconds),
            message = appCertificate.toByteArray(StandardCharsets.UTF_8)
        )
        val signingKey = hmacSha256(
            key = packUint32LE(salt),
            message = signingStep1
        )
        val signature = hmacSha256(
            key = signingKey,
            message = signingInfo
        )

        // 3. Final payload: packBytes(signature) + raw signingInfo -> zlib Deflater -> Base64 -> "007" prefix
        val payloadBuf = LittleEndianBuf().apply {
            putBytes(signature)
            putRaw(signingInfo)
        }
        val compressed = zlibCompress(payloadBuf.toByteArray())
        val encoded = Base64.encodeToString(compressed, Base64.NO_WRAP)
        return VERSION + encoded
    }

    fun isValidTokenFormat(token: String?): Boolean {
        return !token.isNullOrBlank() && token.startsWith(VERSION) && token.length > VERSION.length + 12
    }

    private fun isValidHex32(value: String): Boolean {
        if (value.length != 32) return false
        return value.all { ch ->
            ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
        }
    }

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
                if (count > 0) {
                    out.write(chunk, 0, count)
                } else {
                    break
                }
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

        fun putString(value: String): LittleEndianBuf {
            return putBytes(value.toByteArray(StandardCharsets.UTF_8))
        }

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
