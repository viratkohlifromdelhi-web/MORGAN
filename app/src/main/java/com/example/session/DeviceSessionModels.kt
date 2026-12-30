package com.example.session

import androidx.annotation.Keep
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Keep
enum class DeviceType(val wire: String) {
    PHONE("PHONE"),
    TABLET("TABLET"),
    EMULATOR("EMULATOR");

    companion object {
        fun fromWire(raw: String?): DeviceType {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.wire.equals(clean, ignoreCase = true) } ?: PHONE
        }
    }
}

@Keep
enum class DeviceSessionStatus(val wire: String) {
    ACTIVE("ACTIVE"),
    REVOKED("REVOKED"),
    SIGNED_OUT("SIGNED_OUT");

    companion object {
        fun fromWire(raw: String?): DeviceSessionStatus {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.wire.equals(clean, ignoreCase = true) } ?: ACTIVE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceSession(
    val sessionId: String = "",
    val uid: String = "",
    val deviceName: String = "",
    val manufacturer: String = "",
    val model: String = "",
    val deviceType: String = DeviceType.PHONE.wire,
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
    val fcmToken: String = "",
    val status: String = DeviceSessionStatus.ACTIVE.wire,
    val createdAtMs: Long = 0L,
    val lastActiveAtMs: Long = 0L,
    val revokedAtMs: Long = 0L,
    val revokedBySessionId: String = "",
    val revokedByDeviceName: String = ""
) {
    @get:Exclude
    val statusEnum: DeviceSessionStatus
        get() = DeviceSessionStatus.fromWire(status)

    @get:Exclude
    val deviceTypeEnum: DeviceType
        get() = DeviceType.fromWire(deviceType)

    fun isCurrentSession(currentSessionId: String): Boolean =
        currentSessionId.isNotBlank() && sessionId == currentSessionId

    fun toMap(): Map<String, Any> = mapOf(
        "sessionId" to sessionId,
        "uid" to uid,
        "deviceName" to deviceName,
        "manufacturer" to manufacturer,
        "model" to model,
        "deviceType" to deviceTypeEnum.wire,
        "androidVersion" to androidVersion,
        "apiLevel" to apiLevel,
        "appVersionName" to appVersionName,
        "appVersionCode" to appVersionCode,
        "fcmToken" to fcmToken,
        "status" to statusEnum.wire,
        "createdAtMs" to createdAtMs,
        "lastActiveAtMs" to lastActiveAtMs,
        "revokedAtMs" to revokedAtMs,
        "revokedBySessionId" to revokedBySessionId,
        "revokedByDeviceName" to revokedByDeviceName
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, documentId: String = ""): DeviceSession {
            fun str(key: String): String = (map[key] as? String)?.trim().orEmpty()
            fun intVal(key: String): Int = when (val v = map[key]) {
                is Number -> v.toInt()
                is String -> v.trim().toIntOrNull() ?: 0
                else -> 0
            }
            fun longVal(key: String): Long = when (val v = map[key]) {
                is Number -> v.toLong()
                is String -> v.trim().toLongOrNull() ?: 0L
                else -> 0L
            }

            val resolvedManufacturer = str("manufacturer")
            val resolvedModel = str("model").ifBlank { str("deviceModel") }
            val resolvedDeviceName = str("deviceName").ifBlank {
                buildDeviceDisplayName(resolvedManufacturer, resolvedModel)
            }
            val resolvedAndroidVersion = str("androidVersion").let { raw ->
                when {
                    raw.isBlank() -> ""
                    raw.startsWith("Android", ignoreCase = true) -> raw
                    else -> "Android $raw"
                }
            }
            val resolvedSessionId = str("sessionId").ifBlank { documentId.trim() }
            val resolvedCreatedAt = longVal("createdAtMs")
            val resolvedLastActiveAt = longVal("lastActiveAtMs").takeIf { it > 0L } ?: resolvedCreatedAt

            return DeviceSession(
                sessionId = resolvedSessionId,
                uid = str("uid"),
                deviceName = resolvedDeviceName,
                manufacturer = resolvedManufacturer,
                model = resolvedModel,
                deviceType = DeviceType.fromWire(str("deviceType")).wire,
                androidVersion = resolvedAndroidVersion,
                apiLevel = intVal("apiLevel"),
                appVersionName = str("appVersionName"),
                appVersionCode = intVal("appVersionCode"),
                fcmToken = str("fcmToken"),
                status = DeviceSessionStatus.fromWire(str("status")).wire,
                createdAtMs = resolvedCreatedAt,
                lastActiveAtMs = resolvedLastActiveAt,
                revokedAtMs = longVal("revokedAtMs"),
                revokedBySessionId = str("revokedBySessionId"),
                revokedByDeviceName = str("revokedByDeviceName")
            )
        }
    }
}

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60L * MINUTE_MS
private const val DAY_MS = 24L * HOUR_MS
private const val ACTIVE_NOW_THRESHOLD_MS = 3L * MINUTE_MS

fun formatRelativeLastActive(
    lastActiveAtMs: Long,
    nowMs: Long = System.currentTimeMillis()
): String {
    if (lastActiveAtMs <= 0L) return "Last active recently"
    val diffMs = (nowMs - lastActiveAtMs).coerceAtLeast(0L)
    if (diffMs < ACTIVE_NOW_THRESHOLD_MS) return "ACTIVE NOW"
    return when {
        diffMs < HOUR_MS -> "Last active ${diffMs / MINUTE_MS}m ago"
        diffMs < DAY_MS -> "Last active ${diffMs / HOUR_MS}h ago"
        else -> "Last active ${diffMs / DAY_MS}d ago"
    }
}

fun resolveDeviceType(
    manufacturer: String,
    model: String,
    brand: String,
    hardware: String,
    product: String,
    fingerprint: String,
    smallestScreenWidthDp: Int
): DeviceType {
    val mfg = manufacturer.trim().lowercase(Locale.US)
    val mdl = model.trim().lowercase(Locale.US)
    val brd = brand.trim().lowercase(Locale.US)
    val hw = hardware.trim().lowercase(Locale.US)
    val prod = product.trim().lowercase(Locale.US)
    val fp = fingerprint.trim().lowercase(Locale.US)

    val isEmulator = fp.startsWith("generic") ||
        fp.startsWith("unknown") ||
        fp.contains("emulator") ||
        fp.contains("sdk_gphone") ||
        fp.contains("vbox") ||
        mdl.contains("google_sdk") ||
        mdl.contains("emulator") ||
        mdl.contains("android sdk built for") ||
        mdl.contains("sdk_gphone") ||
        mdl.contains("vbox") ||
        mfg.contains("genymotion") ||
        (brd.startsWith("generic") && mdl.contains("sdk")) ||
        (mfg == "unknown" && prod.contains("sdk")) ||
        hw.contains("goldfish") ||
        hw.contains("ranchu") ||
        hw.contains("vbox86") ||
        hw.contains("nox") ||
        prod.contains("sdk_gphone") ||
        prod.contains("google_sdk") ||
        prod.contains("sdk_x86") ||
        prod.contains("vbox86p") ||
        prod.contains("emulator") ||
        prod.contains("simulator")

    return when {
        isEmulator -> DeviceType.EMULATOR
        smallestScreenWidthDp >= 600 -> DeviceType.TABLET
        else -> DeviceType.PHONE
    }
}

fun buildDeviceDisplayName(manufacturer: String, model: String): String {
    val cleanMfg = manufacturer.trim().replace(Regex("\\s+"), " ")
    val cleanModel = model.trim().replace(Regex("\\s+"), " ")
    if (cleanMfg.isBlank() && cleanModel.isBlank()) return "Android Device"
    val formattedMfg = cleanMfg.replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
    }
    if (cleanModel.isBlank()) return formattedMfg
    if (cleanMfg.isBlank()) {
        return cleanModel.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
        }
    }
    return if (cleanModel.startsWith(cleanMfg, ignoreCase = true)) {
        cleanModel
    } else {
        "$formattedMfg $cleanModel"
    }
}

fun sortSessionsForDisplay(
    sessions: List<DeviceSession>,
    currentSessionId: String
): List<DeviceSession> = sessions.sortedWith(
    compareByDescending<DeviceSession> { it.isCurrentSession(currentSessionId) }
        .thenByDescending { it.statusEnum == DeviceSessionStatus.ACTIVE }
        .thenByDescending { it.lastActiveAtMs }
        .thenByDescending { it.createdAtMs }
        .thenBy { it.sessionId }
)

fun formatSessionTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Unknown"
    return runCatching {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestampMs))
    }.getOrDefault("Unknown")
}
