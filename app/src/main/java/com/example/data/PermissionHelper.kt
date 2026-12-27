package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.TimeUnit

data class OemAutostartInfo(
    val brandLabel: String,
    val hint: String,
    val launchIntent: Intent
)

/**
 * API 29–35 safe permission & background-delivery helper for Morgan.
 *
 * - Guards `POST_NOTIFICATIONS` strictly with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU`
 *   so Android 10–12 devices never get false-DENIED results.
 * - Tracks required Microphone (`RECORD_AUDIO`) and Camera (`CAMERA`) runtime permissions,
 *   including permanent-denial detection so tapping Allow opens App Settings directly.
 * - Detects battery optimization throttling (`PowerManager.isIgnoringBatteryOptimizations`).
 * - Detects OEM Autostart settings for Xiaomi/Redmi/Poco, Vivo/iQOO, Oppo/Realme, OnePlus, and Samsung
 *   with `resolveActivity` verification and clean App Info fallback.
 */
object PermissionHelper {
    private const val PREFS_NAME = "morgan_startup_prefs"
    private const val KEY_DISMISSED_AT = "startup_perms_dismissed_at"
    private const val KEY_OEM_AUTOSTART_CHECKED = "oem_autostart_checked"
    private const val KEY_NOTIF_PROMPTED_ONCE = "notif_runtime_prompted_once"
    private const val KEY_MIC_PROMPTED_ONCE = "mic_runtime_prompted_once"
    private const val KEY_CAMERA_PROMPTED_ONCE = "camera_runtime_prompted_once"
    private const val KEY_BATTERY_PROMPTED_ONCE = "battery_auto_prompted_once"
    private val DISMISS_COOLDOWN_MS = TimeUnit.DAYS.toMillis(3)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isNotificationChannelEnabled(
        context: Context,
        channelId: String = AppNotificationManager.CHANNEL_CHAT_MESSAGES
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return runCatching {
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
                as? android.app.NotificationManager ?: return@runCatching true
            val channel = nm.getNotificationChannel(channelId) ?: return@runCatching true
            channel.importance != android.app.NotificationManager.IMPORTANCE_NONE
        }.getOrDefault(true)
    }

    fun isNotificationAllowed(context: Context): Boolean {
        val appCtx = context.applicationContext
        val systemEnabled = runCatching {
            NotificationManagerCompat.from(appCtx).areNotificationsEnabled()
        }.getOrDefault(true)
        if (!systemEnabled) return false

        val permGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!permGranted) return false
        return isNotificationChannelEnabled(appCtx, AppNotificationManager.CHANNEL_CHAT_MESSAGES)
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        }.getOrDefault(false)
    }

    fun isMicGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun isCameraGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    fun areRequiredRuntimePermissionsGranted(context: Context): Boolean =
        isNotificationAllowed(context) && isMicGranted(context) && isCameraGranted(context)

    fun areCoreDeliveryPermissionsReady(context: Context): Boolean =
        areRequiredRuntimePermissionsGranted(context) && isBatteryUnrestricted(context)

    fun missingRequiredRuntimePermissions(context: Context): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isNotificationAllowed(context)) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!isMicGranted(context)) {
            add(Manifest.permission.RECORD_AUDIO)
        }
        if (!isCameraGranted(context)) {
            add(Manifest.permission.CAMERA)
        }
    }.toTypedArray()

    fun hasPromptedNotificationRuntimeOnce(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_NOTIF_PROMPTED_ONCE, false) }.getOrDefault(false)

    fun markNotificationRuntimePrompted(context: Context) {
        runCatching {
            prefs(context).edit().putBoolean(KEY_NOTIF_PROMPTED_ONCE, true).apply()
        }
    }

    fun hasPromptedMicRuntimeOnce(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_MIC_PROMPTED_ONCE, false) }.getOrDefault(false)

    fun markMicRuntimePrompted(context: Context) {
        runCatching {
            prefs(context).edit().putBoolean(KEY_MIC_PROMPTED_ONCE, true).apply()
        }
    }

    fun hasPromptedCameraRuntimeOnce(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_CAMERA_PROMPTED_ONCE, false) }.getOrDefault(false)

    fun markCameraRuntimePrompted(context: Context) {
        runCatching {
            prefs(context).edit().putBoolean(KEY_CAMERA_PROMPTED_ONCE, true).apply()
        }
    }

    fun hasPromptedBatteryAutoOnce(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_BATTERY_PROMPTED_ONCE, false) }.getOrDefault(false)

    fun markBatteryAutoPrompted(context: Context) {
        runCatching {
            prefs(context).edit().putBoolean(KEY_BATTERY_PROMPTED_ONCE, true).apply()
        }
    }

    fun isPermanentlyDenied(activity: Activity?, context: Context, permission: String): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            context.applicationContext,
            permission
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return false
        val promptedBefore = when (permission) {
            Manifest.permission.POST_NOTIFICATIONS -> hasPromptedNotificationRuntimeOnce(context)
            Manifest.permission.RECORD_AUDIO -> hasPromptedMicRuntimeOnce(context)
            Manifest.permission.CAMERA -> hasPromptedCameraRuntimeOnce(context)
            else -> false
        }
        if (!promptedBefore || activity == null) return false
        return !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    fun isOemAutostartChecked(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_OEM_AUTOSTART_CHECKED, false) }.getOrDefault(false)

    fun markOemAutostartChecked(context: Context) {
        runCatching {
            prefs(context).edit().putBoolean(KEY_OEM_AUTOSTART_CHECKED, true).apply()
        }
    }

    /**
     * Automatically shows the Startup Permissions Sheet on launch whenever Notifications,
     * Microphone, or Camera is not yet granted (or when battery optimization is still active
     * outside the dismiss cooldown).
     */
    fun shouldAutoShowStartupPermissions(context: Context): Boolean {
        if (!isNotificationAllowed(context) || !isMicGranted(context) || !isCameraGranted(context)) {
            return true
        }
        if (isBatteryUnrestricted(context)) return false
        val dismissedAt = runCatching { prefs(context).getLong(KEY_DISMISSED_AT, 0L) }.getOrDefault(0L)
        if (dismissedAt <= 0L) return true
        return (System.currentTimeMillis() - dismissedAt) >= DISMISS_COOLDOWN_MS
    }

    fun markStartupPermissionsDismissed(context: Context) {
        runCatching {
            prefs(context).edit()
                .putLong(KEY_DISMISSED_AT, System.currentTimeMillis())
                .putBoolean("startup_permissions_prompted", true)
                .apply()
        }
    }

    @SuppressLint("BatteryLife")
    fun requestBatteryUnrestricted(context: Context) {
        val pkg = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$pkg")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(direct) }.isSuccess) return

            val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(listIntent) }.isSuccess) return
        }
        openAppDetailsSettings(context)
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent("android.settings.APP_NOTIFICATION_SETTINGS").apply {
                putExtra("app_package", context.packageName)
                putExtra("app_uid", context.applicationInfo.uid)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (runCatching { context.startActivity(intent) }.isFailure) {
            openAppDetailsSettings(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun detectOemAutostartInfo(context: Context): OemAutostartInfo? {
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase(Locale.US)
        val brand = Build.BRAND.orEmpty().lowercase(Locale.US)
        val combined = "$manufacturer $brand"
        val pm = context.packageManager

        fun resolveFirst(candidates: List<Pair<String, String>>): Intent? {
            for ((pkg, cls) in candidates) {
                val intent = Intent().apply {
                    component = ComponentName(pkg, cls)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val match = runCatching {
                    pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrNull()
                if (match != null) return intent
            }
            return null
        }

        val fallbackAppDetails = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return when {
            combined.contains("xiaomi") || combined.contains("redmi") || combined.contains("poco") -> {
                val intent = resolveFirst(
                    listOf(
                        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
                        "com.miui.securitycenter" to "com.miui.powercenter.PowerSettings"
                    )
                ) ?: fallbackAppDetails
                OemAutostartInfo(
                    brandLabel = "Xiaomi / MIUI",
                    hint = "Enable Background Autostart and set Battery Saver to No restrictions.",
                    launchIntent = intent
                )
            }
            combined.contains("vivo") || combined.contains("iqoo") -> {
                val intent = resolveFirst(
                    listOf(
                        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
                        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
                    )
                ) ?: fallbackAppDetails
                OemAutostartInfo(
                    brandLabel = "Vivo / iQOO",
                    hint = "Allow Autostart and High background power consumption for Morgan.",
                    launchIntent = intent
                )
            }
            combined.contains("oppo") || combined.contains("realme") -> {
                val intent = resolveFirst(
                    listOf(
                        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
                        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity"
                    )
                ) ?: fallbackAppDetails
                OemAutostartInfo(
                    brandLabel = "Oppo / Realme",
                    hint = "Allow Auto-launch and Background activity in Battery usage.",
                    launchIntent = intent
                )
            }
            combined.contains("oneplus") -> {
                val intent = resolveFirst(
                    listOf(
                        "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
                        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity"
                    )
                ) ?: fallbackAppDetails
                OemAutostartInfo(
                    brandLabel = "OnePlus",
                    hint = "Enable Allow auto-launch & Allow background activity.",
                    launchIntent = intent
                )
            }
            combined.contains("samsung") -> {
                val intent = resolveFirst(
                    listOf(
                        "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
                        "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity"
                    )
                ) ?: fallbackAppDetails
                OemAutostartInfo(
                    brandLabel = "Samsung",
                    hint = "Set Battery to Unrestricted and keep Morgan out of Sleeping apps.",
                    launchIntent = intent
                )
            }
            else -> null
        }
    }
}
