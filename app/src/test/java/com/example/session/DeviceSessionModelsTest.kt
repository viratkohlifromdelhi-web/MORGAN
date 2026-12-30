package com.example.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSessionModelsTest {

    @Test
    fun deviceSessionToMapFromMapRoundTripsAllFieldsAndEnums() {
        val original = DeviceSession(
            sessionId = "sess-abc-123",
            uid = "user-42",
            deviceName = "Xiaomi Redmi 10",
            manufacturer = "Xiaomi",
            model = "Redmi 10",
            deviceType = DeviceType.PHONE.wire,
            androidVersion = "Android 13",
            apiLevel = 33,
            appVersionName = "2.41",
            appVersionCode = 170,
            fcmToken = "fcm-token-xyz",
            status = DeviceSessionStatus.ACTIVE.wire,
            createdAtMs = 1_700_000_000_000L,
            lastActiveAtMs = 1_700_000_600_000L,
            revokedAtMs = 0L,
            revokedBySessionId = "",
            revokedByDeviceName = ""
        )

        val restored = DeviceSession.fromMap(original.toMap())
        assertEquals(original, restored)
        assertEquals(DeviceType.PHONE, restored.deviceTypeEnum)
        assertEquals(DeviceSessionStatus.ACTIVE, restored.statusEnum)
        assertTrue(restored.isCurrentSession("sess-abc-123"))
        assertFalse(restored.isCurrentSession("other-session"))
        assertFalse(restored.isCurrentSession(""))
    }

    @Test
    fun fromMapHandlesFallbacksAndWireNormalization() {
        val mapped = mapOf<String, Any?>(
            "uid" to "user-9",
            "manufacturer" to "samsung",
            "deviceModel" to "SM-T870",
            "deviceType" to "tablet",
            "androidVersion" to "14",
            "apiLevel" to 34L,
            "appVersionName" to "2.41",
            "appVersionCode" to "170",
            "status" to "revoked",
            "createdAtMs" to 5_000_000L,
            "revokedAtMs" to 5_100_000L,
            "revokedBySessionId" to "admin-sess",
            "revokedByDeviceName" to "Pixel 8"
        )

        val session = DeviceSession.fromMap(mapped, documentId = "doc-fallback-id")
        assertEquals("doc-fallback-id", session.sessionId)
        assertEquals("Samsung SM-T870", session.deviceName)
        assertEquals(DeviceType.TABLET, session.deviceTypeEnum)
        assertEquals("Android 14", session.androidVersion)
        assertEquals(34, session.apiLevel)
        assertEquals(170, session.appVersionCode)
        assertEquals(DeviceSessionStatus.REVOKED, session.statusEnum)
        assertEquals(5_000_000L, session.lastActiveAtMs)
        assertEquals("Pixel 8", session.revokedByDeviceName)

        assertEquals(DeviceType.PHONE, DeviceType.fromWire("unknown_type"))
        assertEquals(DeviceSessionStatus.ACTIVE, DeviceSessionStatus.fromWire("bogus"))
    }

    @Test
    fun buildDeviceDisplayNameAvoidsDuplicateBrandAndHandlesBlanks() {
        assertEquals("Xiaomi Redmi 10", buildDeviceDisplayName("xiaomi", "Redmi 10"))
        assertEquals("Xiaomi Redmi 10", buildDeviceDisplayName("Xiaomi", "Xiaomi Redmi 10"))
        assertEquals("samsung Galaxy S24", buildDeviceDisplayName("Samsung", "samsung Galaxy S24"))
        assertEquals("Pixel 8 Pro", buildDeviceDisplayName("", "pixel 8 Pro"))
        assertEquals("OnePlus", buildDeviceDisplayName("onePlus", ""))
        assertEquals("Android Device", buildDeviceDisplayName("   ", "  "))
    }

    @Test
    fun resolveDeviceTypeDistinguishesPhoneTabletAndEmulator() {
        assertEquals(
            DeviceType.PHONE,
            resolveDeviceType(
                manufacturer = "Xiaomi",
                model = "21061119BI",
                brand = "Redmi",
                hardware = "mt6768",
                product = "selene_in",
                fingerprint = "Redmi/selene_in/selene:13/TP1A.220624.014:user/release-keys",
                smallestScreenWidthDp = 392
            )
        )
        assertEquals(
            DeviceType.TABLET,
            resolveDeviceType(
                manufacturer = "Samsung",
                model = "SM-X710",
                brand = "samsung",
                hardware = "qcom",
                product = "gts9wifixx",
                fingerprint = "samsung/gts9wifixx/gts9wifi:14/UP1A.231005.007:user/release-keys",
                smallestScreenWidthDp = 800
            )
        )
        assertEquals(
            DeviceType.EMULATOR,
            resolveDeviceType(
                manufacturer = "Google",
                model = "sdk_gphone64_arm64",
                brand = "google",
                hardware = "ranchu",
                product = "sdk_gphone64_arm64",
                fingerprint = "google/sdk_gphone64_arm64/emu64a:14/UE1A/userdebug",
                smallestScreenWidthDp = 411
            )
        )
    }

    @Test
    fun formatRelativeLastActiveFormatsActiveNowMinutesHoursAndDays() {
        val now = 10_000_000_000L
        assertEquals("ACTIVE NOW", formatRelativeLastActive(now - 30_000L, now))
        assertEquals("ACTIVE NOW", formatRelativeLastActive(now - 179_999L, now))
        assertEquals("ACTIVE NOW", formatRelativeLastActive(now + 60_000L, now))
        assertEquals("Last active 3m ago", formatRelativeLastActive(now - 180_000L, now))
        assertEquals("Last active 5m ago", formatRelativeLastActive(now - 5 * 60_000L, now))
        assertEquals("Last active 2h ago", formatRelativeLastActive(now - 2 * 3_600_000L, now))
        assertEquals("Last active 3d ago", formatRelativeLastActive(now - 3 * 86_400_000L, now))
        assertEquals("Last active recently", formatRelativeLastActive(0L, now))
    }

    @Test
    fun sortSessionsForDisplayPinsCurrentDeviceFirstThenActiveNewestFirst() {
        val olderCurrent = DeviceSession(
            sessionId = "current",
            deviceName = "Xiaomi Redmi 10",
            status = DeviceSessionStatus.ACTIVE.wire,
            lastActiveAtMs = 1_000L
        )
        val newestOther = DeviceSession(
            sessionId = "other-new",
            deviceName = "Pixel 8",
            status = DeviceSessionStatus.ACTIVE.wire,
            lastActiveAtMs = 9_000L
        )
        val midOther = DeviceSession(
            sessionId = "other-mid",
            deviceName = "Samsung Tab",
            status = DeviceSessionStatus.ACTIVE.wire,
            lastActiveAtMs = 5_000L
        )
        val revokedRecent = DeviceSession(
            sessionId = "revoked-new",
            deviceName = "Old Phone",
            status = DeviceSessionStatus.REVOKED.wire,
            lastActiveAtMs = 12_000L
        )

        val sorted = sortSessionsForDisplay(
            sessions = listOf(revokedRecent, midOther, olderCurrent, newestOther),
            currentSessionId = "current"
        )

        assertEquals(
            listOf("current", "other-new", "other-mid", "revoked-new"),
            sorted.map { it.sessionId }
        )
    }
}
