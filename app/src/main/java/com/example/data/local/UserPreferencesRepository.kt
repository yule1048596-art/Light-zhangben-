package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.LedgerCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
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
    val hiddenDefaultAccountIds: Set<String> = emptySet(),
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
    suspend fun updateHiddenDefaultAccountIds(ids: Set<String>)
    suspend fun resetPreferences()
}

class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val bootPrefs: SharedPreferences? = null,
    private val cipher: AiKeyCipher = AiKeyCipher(),
) : UserProfileStore, AiEchoConfigStore {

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
        val HIDDEN_DEFAULT_ACCOUNT_IDS = stringSetPreferencesKey("hidden_default_account_ids")
        val AI_ENABLED = booleanPreferencesKey("ai_echo_enabled")
        val AI_PROVIDER = stringPreferencesKey("ai_echo_provider")
        val ENCRYPTED_KEY = stringPreferencesKey("ai_echo_key_gcm_v1")
        val AI_API_KEY = stringPreferencesKey("ai_echo_api_key")
        val AI_BASE_URL = stringPreferencesKey("ai_echo_base_url")
        val AI_MODEL = stringPreferencesKey("ai_echo_model")
        val AI_CONFIRM_BEFORE_SEND = booleanPreferencesKey("ai_echo_confirm_before_send")
        fun providerEncryptedKey(p: AiEchoProvider) = stringPreferencesKey("ai_echo_key_gcm_v1_${p.name}")
        fun providerBaseUrl(p: AiEchoProvider) = stringPreferencesKey("ai_echo_url_${p.name}")
        fun providerModel(p: AiEchoProvider) = stringPreferencesKey("ai_echo_model_${p.name}")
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
                hiddenDefaultAccountIds = prefs[Keys.HIDDEN_DEFAULT_ACCOUNT_IDS]
                    ?.filter { it in LedgerCatalog.defaultAccountIds }
                    ?.toSet()
                    ?: emptySet(),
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

    override suspend fun updateHiddenDefaultAccountIds(ids: Set<String>) {
        val validIds = ids.filter { it in LedgerCatalog.defaultAccountIds }.toSet()
        dataStore.edit { prefs ->
            if (validIds.isEmpty()) {
                prefs.remove(Keys.HIDDEN_DEFAULT_ACCOUNT_IDS)
            } else {
                prefs[Keys.HIDDEN_DEFAULT_ACCOUNT_IDS] = validIds
            }
        }
    }

    override suspend fun resetPreferences() {
        bootPrefs?.edit()
            ?.remove(BOOT_KEY_THEME_MODE)
            ?.remove(BOOT_KEY_PURE_BLACK_DARK)
            ?.apply()
        dataStore.edit { it.clear() }
    }

    private fun seal(secret: String): String {
        val encrypted = cipher.encrypt(secret)
        check(cipher.decrypt(encrypted) == secret) { "无法验证本机密钥" }
        return encrypted
    }

    private suspend fun migrateLegacyKey() {
        if (dataStore.data.first()[Keys.AI_API_KEY] == null) return
        // One atomic edit. A failed device key operation leaves the old value available for retry.
        dataStore.edit { prefs ->
            val old = prefs[Keys.AI_API_KEY]?.trim() ?: return@edit
            if (old.isNotEmpty() && prefs[Keys.ENCRYPTED_KEY] == null) {
                prefs[Keys.ENCRYPTED_KEY] = seal(old)
            }
            prefs.remove(Keys.AI_API_KEY)
        }
    }

    override val aiConfigFlow: Flow<AiEchoConfig> = dataStore.data
        .onStart {
            try {
                migrateLegacyKey()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Never use the plaintext fallback. Surface recovery in settings.
            }
        }
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val activeProvider = AiEchoProvider.fromRaw(prefs[Keys.AI_PROVIDER])
            val legacyPlain = prefs[Keys.AI_API_KEY]
            val profiles = AiEchoProvider.entries.associateWith { p ->
                val encrypted = prefs[Keys.providerEncryptedKey(p)]
                    ?: if (p == activeProvider) prefs[Keys.ENCRYPTED_KEY] else null
                val secret = encrypted?.let { runCatching { cipher.decrypt(it) }.getOrNull() }
                val url = prefs[Keys.providerBaseUrl(p)]?.takeIf { it.isNotBlank() }
                    ?: (if (p == activeProvider) prefs[Keys.AI_BASE_URL]?.takeIf { it.isNotBlank() } else null)
                    ?: p.defaultBaseUrl
                val model = prefs[Keys.providerModel(p)]?.takeIf { it.isNotBlank() }
                    ?: (if (p == activeProvider) prefs[Keys.AI_MODEL]?.takeIf { it.isNotBlank() } else null)
                    ?: p.defaultModel
                val unavailable = (p == activeProvider && legacyPlain != null) || (encrypted != null && secret == null)
                AiProviderProfile(
                    provider = p,
                    apiKey = secret.orEmpty(),
                    baseUrl = url,
                    model = model,
                    keyUnavailable = unavailable,
                )
            }
            val active = profiles.getValue(activeProvider)
            AiEchoConfig(
                keyUnavailable = active.keyUnavailable,
                enabled = prefs[Keys.AI_ENABLED] ?: true,
                provider = activeProvider,
                apiKey = active.apiKey,
                baseUrl = active.resolvedBaseUrl(),
                model = active.resolvedModel(),
                confirmBeforeSend = prefs[Keys.AI_CONFIRM_BEFORE_SEND] ?: false,
                providerProfiles = profiles,
            )
        }.flowOn(Dispatchers.IO)

    override suspend fun updateAiConfig(config: AiEchoConfig) {
        val secret = config.apiKey.trim()
        require(secret.isEmpty() || !config.enabled || config.hasSecureEndpoint) { "请使用有效的 HTTPS 接口地址" }
        val encrypted = if (secret.isEmpty()) null else withContext(Dispatchers.IO) { seal(secret) }
        val resolvedUrl = config.resolvedBaseUrl()
        val resolvedModel = config.resolvedModel()
        dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = config.enabled
            prefs[Keys.AI_PROVIDER] = config.provider.name
            val pKey = Keys.providerEncryptedKey(config.provider)
            if (encrypted == null) {
                prefs.remove(Keys.ENCRYPTED_KEY)
                prefs.remove(pKey)
            } else {
                prefs[Keys.ENCRYPTED_KEY] = encrypted
                prefs[pKey] = encrypted
            }
            prefs.remove(Keys.AI_API_KEY)
            prefs[Keys.AI_BASE_URL] = resolvedUrl
            prefs[Keys.AI_MODEL] = resolvedModel
            prefs[Keys.providerBaseUrl(config.provider)] = resolvedUrl
            prefs[Keys.providerModel(config.provider)] = resolvedModel
            prefs[Keys.AI_CONFIRM_BEFORE_SEND] = config.confirmBeforeSend
        }
    }

    override suspend fun saveProviderProfile(profile: AiProviderProfile, activate: Boolean) {
        val secret = profile.apiKey.trim()
        require(secret.isEmpty() || profile.hasSecureEndpoint) { "请使用有效的 HTTPS 接口地址" }
        val encrypted = if (secret.isEmpty()) null else withContext(Dispatchers.IO) { seal(secret) }
        val resolvedUrl = profile.resolvedBaseUrl()
        val resolvedModel = profile.resolvedModel()
        dataStore.edit { prefs ->
            val currentActive = AiEchoProvider.fromRaw(prefs[Keys.AI_PROVIDER])
            val currentActiveKey = Keys.providerEncryptedKey(currentActive)
            if (prefs[currentActiveKey] == null && prefs[Keys.ENCRYPTED_KEY] != null) {
                prefs[currentActiveKey] = prefs.getValueOrNull(Keys.ENCRYPTED_KEY)
                prefs[Keys.AI_BASE_URL]?.let { prefs[Keys.providerBaseUrl(currentActive)] = it }
                prefs[Keys.AI_MODEL]?.let { prefs[Keys.providerModel(currentActive)] = it }
            }
            val pKey = Keys.providerEncryptedKey(profile.provider)
            if (encrypted == null) prefs.remove(pKey) else prefs[pKey] = encrypted
            prefs[Keys.providerBaseUrl(profile.provider)] = resolvedUrl
            prefs[Keys.providerModel(profile.provider)] = resolvedModel
            val activeHasKey = prefs[currentActiveKey] != null
            val shouldActivate = activate || profile.provider == currentActive || (!activeHasKey && secret.isNotEmpty())
            if (shouldActivate) {
                prefs[Keys.AI_PROVIDER] = profile.provider.name
                if (encrypted == null) prefs.remove(Keys.ENCRYPTED_KEY) else prefs[Keys.ENCRYPTED_KEY] = encrypted
                prefs.remove(Keys.AI_API_KEY)
                prefs[Keys.AI_BASE_URL] = resolvedUrl
                prefs[Keys.AI_MODEL] = resolvedModel
            }
        }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.getValueOrNull(
        key: Preferences.Key<String>,
    ): String = this[key].orEmpty()

    override suspend fun setActiveProvider(provider: AiEchoProvider) {
        dataStore.edit { prefs ->
            val currentActive = AiEchoProvider.fromRaw(prefs[Keys.AI_PROVIDER])
            val currentActiveKey = Keys.providerEncryptedKey(currentActive)
            if (prefs[currentActiveKey] == null && prefs[Keys.ENCRYPTED_KEY] != null) {
                prefs[currentActiveKey] = prefs.getValueOrNull(Keys.ENCRYPTED_KEY)
                prefs[Keys.AI_BASE_URL]?.let { prefs[Keys.providerBaseUrl(currentActive)] = it }
                prefs[Keys.AI_MODEL]?.let { prefs[Keys.providerModel(currentActive)] = it }
            }
            val nextEnc = prefs[Keys.providerEncryptedKey(provider)]
            val nextUrl = prefs[Keys.providerBaseUrl(provider)]?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl
            val nextModel = prefs[Keys.providerModel(provider)]?.takeIf { it.isNotBlank() } ?: provider.defaultModel
            prefs[Keys.AI_PROVIDER] = provider.name
            if (nextEnc.isNullOrEmpty()) prefs.remove(Keys.ENCRYPTED_KEY) else prefs[Keys.ENCRYPTED_KEY] = nextEnc
            prefs.remove(Keys.AI_API_KEY)
            prefs[Keys.AI_BASE_URL] = nextUrl
            prefs[Keys.AI_MODEL] = nextModel
        }
    }

    override suspend fun updateEchoBehavior(enabled: Boolean, confirmBeforeSend: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = enabled
            prefs[Keys.AI_CONFIRM_BEFORE_SEND] = confirmBeforeSend
        }
    }

    private companion object {
        const val BOOT_PREFS_NAME = "qing_ledger_boot_cache"
        const val BOOT_KEY_THEME_MODE = "theme_mode"
        const val BOOT_KEY_PURE_BLACK_DARK = "pure_black_dark"
        const val BOOT_KEY_LAST_NIGHT_MODE = "last_synced_night_mode"
    }
}
