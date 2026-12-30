package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.ledgerPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "qing_ledger_preferences"
)

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

data class LocalUserProfile(
    val displayName: String = DEFAULT_DISPLAY_NAME,
    val subtitle: String = DEFAULT_SUBTITLE,
    val lastUsedAccount: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pureBlackDark: Boolean = false,
) {
    companion object {
        const val DEFAULT_DISPLAY_NAME = "轻账本"
        const val DEFAULT_SUBTITLE = "本机离线存储"
    }
}

interface UserProfileStore {
    val profileFlow: Flow<LocalUserProfile>
    suspend fun updateProfile(displayName: String, subtitle: String)
    suspend fun updateLastUsedAccount(accountName: String)
    suspend fun updateThemeMode(mode: ThemeMode)
    suspend fun updatePureBlackDark(enabled: Boolean)
    suspend fun resetPreferences()
}

class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val bootPrefs: SharedPreferences? = null,
) : UserProfileStore {

    constructor(context: Context) : this(
        dataStore = context.applicationContext.ledgerPreferencesDataStore,
        bootPrefs = context.applicationContext.getSharedPreferences(BOOT_PREFS_NAME, Context.MODE_PRIVATE),
    )

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val SUBTITLE = stringPreferencesKey("subtitle")
        val LAST_USED_ACCOUNT = stringPreferencesKey("last_used_account")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PURE_BLACK_DARK = booleanPreferencesKey("pure_black_dark")
    }

    private fun mirrorBootTheme(themeMode: ThemeMode, pureBlackDark: Boolean) {
        bootPrefs?.edit()
            ?.putString(BOOT_KEY_THEME_MODE, themeMode.name)
            ?.putBoolean(BOOT_KEY_PURE_BLACK_DARK, pureBlackDark)
            ?.apply()
    }

    fun readBootProfile(): LocalUserProfile {
        val prefs = bootPrefs ?: return LocalUserProfile()
        return LocalUserProfile(
            themeMode = ThemeMode.fromRaw(prefs.getString(BOOT_KEY_THEME_MODE, null)),
            pureBlackDark = prefs.getBoolean(BOOT_KEY_PURE_BLACK_DARK, false),
        )
    }

    fun lastSyncedNightMode(): Int =
        bootPrefs?.getInt(BOOT_KEY_LAST_NIGHT_MODE, -1) ?: -1

    fun recordSyncedNightMode(mode: Int) {
        bootPrefs?.edit()?.putInt(BOOT_KEY_LAST_NIGHT_MODE, mode)?.apply()
    }

    suspend fun warmUpBootCache() {
        val current = profileFlow.first()
        mirrorBootTheme(current.themeMode, current.pureBlackDark)
    }

    override val profileFlow: Flow<LocalUserProfile> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val resolved = LocalUserProfile(
                displayName = prefs[Keys.DISPLAY_NAME]
                    ?.takeIf { it.isNotBlank() }
                    ?: LocalUserProfile.DEFAULT_DISPLAY_NAME,
                subtitle = prefs[Keys.SUBTITLE]
                    ?.takeIf { it.isNotBlank() }
                    ?: LocalUserProfile.DEFAULT_SUBTITLE,
                lastUsedAccount = prefs[Keys.LAST_USED_ACCOUNT]?.takeIf { it.isNotBlank() },
                themeMode = ThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
                pureBlackDark = prefs[Keys.PURE_BLACK_DARK] ?: false,
            )
            mirrorBootTheme(resolved.themeMode, resolved.pureBlackDark)
            resolved
        }

    override suspend fun updateProfile(displayName: String, subtitle: String) {
        val cleanName = displayName.trim().take(24).ifEmpty { LocalUserProfile.DEFAULT_DISPLAY_NAME }
        val cleanSubtitle = subtitle.trim().take(48).ifEmpty { LocalUserProfile.DEFAULT_SUBTITLE }
        dataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = cleanName
            prefs[Keys.SUBTITLE] = cleanSubtitle
        }
    }

    override suspend fun updateLastUsedAccount(accountName: String) {
        val cleanAccount = accountName.trim().take(30)
        if (cleanAccount.isEmpty()) return
        dataStore.edit { prefs -> prefs[Keys.LAST_USED_ACCOUNT] = cleanAccount }
    }

    override suspend fun updateThemeMode(mode: ThemeMode) {
        bootPrefs?.edit()?.putString(BOOT_KEY_THEME_MODE, mode.name)?.apply()
        dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun updatePureBlackDark(enabled: Boolean) {
        bootPrefs?.edit()?.putBoolean(BOOT_KEY_PURE_BLACK_DARK, enabled)?.apply()
        dataStore.edit { prefs -> prefs[Keys.PURE_BLACK_DARK] = enabled }
    }

    override suspend fun resetPreferences() {
        bootPrefs?.edit()
            ?.remove(BOOT_KEY_THEME_MODE)
            ?.remove(BOOT_KEY_PURE_BLACK_DARK)
            ?.apply()
        dataStore.edit { it.clear() }
    }

    private companion object {
        const val BOOT_PREFS_NAME = "qing_ledger_boot_cache"
        const val BOOT_KEY_THEME_MODE = "theme_mode"
        const val BOOT_KEY_PURE_BLACK_DARK = "pure_black_dark"
        const val BOOT_KEY_LAST_NIGHT_MODE = "last_synced_night_mode"
    }
}
