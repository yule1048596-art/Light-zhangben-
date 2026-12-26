package com.example.data.local

import android.content.Context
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
    val liquidGlass: Boolean = false,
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
    suspend fun updateLiquidGlass(enabled: Boolean)
    suspend fun resetPreferences()
}

class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : UserProfileStore {

    constructor(context: Context) : this(context.applicationContext.ledgerPreferencesDataStore)

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val SUBTITLE = stringPreferencesKey("subtitle")
        val LAST_USED_ACCOUNT = stringPreferencesKey("last_used_account")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PURE_BLACK_DARK = booleanPreferencesKey("pure_black_dark")
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
    }

    override val profileFlow: Flow<LocalUserProfile> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            LocalUserProfile(
                displayName = prefs[Keys.DISPLAY_NAME]
                    ?.takeIf { it.isNotBlank() }
                    ?: LocalUserProfile.DEFAULT_DISPLAY_NAME,
                subtitle = prefs[Keys.SUBTITLE]
                    ?.takeIf { it.isNotBlank() }
                    ?: LocalUserProfile.DEFAULT_SUBTITLE,
                lastUsedAccount = prefs[Keys.LAST_USED_ACCOUNT]?.takeIf { it.isNotBlank() },
                themeMode = ThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
                pureBlackDark = prefs[Keys.PURE_BLACK_DARK] ?: false,
                liquidGlass = prefs[Keys.LIQUID_GLASS] ?: false,
            )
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
        dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun updatePureBlackDark(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.PURE_BLACK_DARK] = enabled }
    }

    override suspend fun updateLiquidGlass(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.LIQUID_GLASS] = enabled }
    }

    override suspend fun resetPreferences() {
        dataStore.edit { it.clear() }
    }
}
