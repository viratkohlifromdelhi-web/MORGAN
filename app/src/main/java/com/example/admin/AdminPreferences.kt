package com.example.admin

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

@Immutable
data class AdminSettings(
    val masterEnabled: Boolean = false,
    val manualDicePicker: Boolean = true,
    val autoLuckyEnabled: Boolean = false,
    val noTripleSixPenalty: Boolean = false,
    val tokenShieldEnabled: Boolean = false,
    val opponentControlEnabled: Boolean = false,
    val pinHash: String = ""
) {
    val hasPinConfigured: Boolean get() = pinHash.isNotBlank()
}

private val Context.adminDataStore: DataStore<Preferences> by preferencesDataStore(name = "morgan_admin_prefs")

object AdminPinHasher {
    private const val SALT = "morgan_ludo_admin_v1"

    fun hashPin(uid: String, rawPin: String): String {
        val cleanPin = rawPin.trim()
        if (cleanPin.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$SALT:$uid:$cleanPin".toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { b -> "%02x".format(b) }
    }

    fun verifyPin(uid: String, rawPin: String, expectedHash: String): Boolean {
        if (expectedHash.isBlank()) return true
        return hashPin(uid, rawPin).equals(expectedHash, ignoreCase = true)
    }
}

class AdminPreferences(
    private val context: Context,
    private val uid: String
) {
    private val masterKey = booleanPreferencesKey("admin_master_$uid")
    private val manualDiceKey = booleanPreferencesKey("admin_manual_dice_$uid")
    private val autoLuckyKey = booleanPreferencesKey("admin_auto_lucky_$uid")
    private val noTripleSixKey = booleanPreferencesKey("admin_no_triple_six_$uid")
    private val tokenShieldKey = booleanPreferencesKey("admin_token_shield_$uid")
    private val opponentControlKey = booleanPreferencesKey("admin_opponent_ctrl_$uid")
    private val pinHashKey = stringPreferencesKey("admin_pin_hash_$uid")

    val settingsFlow: Flow<AdminSettings> = context.applicationContext.adminDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
        AdminSettings(
            masterEnabled = prefs[masterKey] ?: false,
            manualDicePicker = prefs[manualDiceKey] ?: true,
            autoLuckyEnabled = prefs[autoLuckyKey] ?: false,
            noTripleSixPenalty = prefs[noTripleSixKey] ?: false,
            tokenShieldEnabled = prefs[tokenShieldKey] ?: false,
            opponentControlEnabled = prefs[opponentControlKey] ?: false,
            pinHash = prefs[pinHashKey].orEmpty()
        )
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        context.applicationContext.adminDataStore.edit { it[masterKey] = enabled }
    }

    suspend fun setManualDicePicker(enabled: Boolean) {
        context.applicationContext.adminDataStore.edit { it[manualDiceKey] = enabled }
    }

    suspend fun setAutoLuckyEnabled(enabled: Boolean) {
        context.applicationContext.adminDataStore.edit { it[autoLuckyKey] = enabled }
    }

    suspend fun setNoTripleSixPenalty(enabled: Boolean) {
        context.applicationContext.adminDataStore.edit { it[noTripleSixKey] = enabled }
    }

    suspend fun setTokenShieldEnabled(enabled: Boolean) {
        context.applicationContext.adminDataStore.edit { it[tokenShieldKey] = enabled }
    }

    suspend fun setOpponentControlEnabled(enabled: Boolean) {
        context.applicationContext.adminDataStore.edit { it[opponentControlKey] = enabled }
    }

    suspend fun savePin(rawPin: String) {
        val hash = AdminPinHasher.hashPin(uid, rawPin)
        context.applicationContext.adminDataStore.edit { it[pinHashKey] = hash }
    }

    suspend fun clearPin() {
        context.applicationContext.adminDataStore.edit { it[pinHashKey] = "" }
    }

    suspend fun resetToNormalMode() {
        context.applicationContext.adminDataStore.edit { prefs ->
            prefs[masterKey] = false
        }
    }
}
