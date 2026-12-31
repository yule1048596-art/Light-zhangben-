package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiMemoryEchoService
import com.example.data.local.AiEchoConfig
import com.example.data.local.AiKeyCipher
import com.example.data.local.UserPreferencesRepository
import java.io.File
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiKeyStorageTest {
    private val legacy = stringPreferencesKey("ai_echo_api_key")
    private val sealed = stringPreferencesKey("ai_echo_key_gcm_v1")

    @Test
    fun migrationRetriesAndClearsPlaintextOnlyAfterVerification() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("ai-test", ".preferences_pb", app.cacheDir).apply { delete() }
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val secret = "test-value-for-storage"
        data.edit { it[legacy] = secret }
        val blocked = UserPreferencesRepository(data, cipher = AiKeyCipher { error("device locked") })
        val disabled = blocked.aiConfigFlow.first()
        assertTrue(disabled.keyUnavailable)
        assertFalse(disabled.isConfigured)
        assertEquals("", disabled.apiKey)
        assertEquals(secret, data.data.first()[legacy])

        val key = KeyGenerator.getInstance("AES").generateKey()
        val repo = UserPreferencesRepository(data, cipher = AiKeyCipher { key })
        assertEquals(secret, repo.aiConfigFlow.first().apiKey)
        val migrated = data.data.first()
        assertNull(migrated[legacy])
        assertNotEquals(secret, migrated[sealed])
        assertFalse(file.readBytes().toString(Charsets.UTF_8).contains(secret))
        repo.updateAiConfig(AiEchoConfig(apiKey = secret))
        assertNotEquals(migrated[sealed], data.data.first()[sealed])
        assertEquals(secret, repo.aiConfigFlow.first().apiKey)
        assertFalse(blocked.aiConfigFlow.first().isConfigured)
        assertNotNull(data.data.first()[sealed])
        repo.updateAiConfig(AiEchoConfig(apiKey = ""))
        assertNull(data.data.first()[sealed])
    }

    @Test
    fun refusesInsecureOrAmbiguousDestinationsBeforeNetwork() = runTest {
        var calls = 0
        val service = AiMemoryEchoService(httpPost = { _, _, _ -> calls++; 200 to "" })
        for (base in listOf("http://example.com", "https://alice@example.com", "https://", "https://host/?key=test")) {
            val config = AiEchoConfig(apiKey = "test", baseUrl = base)
            assertFalse(config.isConfigured)
            assertTrue(service.testConnection(config).isFailure)
        }
        assertEquals(0, calls)
    }

    @Test
    fun multiProviderProfilesStayEncryptedAndIsolatedAcrossSwitches() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("ai-multi", ".preferences_pb", app.cacheDir).apply { delete() }
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val key = KeyGenerator.getInstance("AES").generateKey()
        val repo = UserPreferencesRepository(data, cipher = AiKeyCipher { key })
        val deepseek = com.example.data.local.AiProviderProfile(
            provider = com.example.data.local.AiEchoProvider.DEEPSEEK,
            apiKey = "ds-secret-1234",
            model = "deepseek-flash",
        )
        val gemini = com.example.data.local.AiProviderProfile(
            provider = com.example.data.local.AiEchoProvider.GEMINI,
            apiKey = "gm-secret-5678",
            model = "gemini-2.5-flash",
        )
        // First ready provider auto-activates when active provider has no key
        repo.saveProviderProfile(deepseek, activate = false)
        val s1 = repo.aiConfigFlow.first()
        assertEquals(com.example.data.local.AiEchoProvider.DEEPSEEK, s1.provider)
        assertEquals("ds-secret-1234", s1.apiKey)
        assertNotNull(data.data.first()[sealed])

        // Saving a second provider keeps DeepSeek active and stores Gemini isolated
        repo.saveProviderProfile(gemini, activate = false)
        val s2 = repo.aiConfigFlow.first()
        assertEquals(com.example.data.local.AiEchoProvider.DEEPSEEK, s2.provider)
        assertEquals("ds-secret-1234", s2.apiKey)
        assertEquals("gm-secret-5678", s2.profileFor(com.example.data.local.AiEchoProvider.GEMINI).apiKey)
        val raw = file.readBytes().toString(Charsets.UTF_8)
        assertFalse(raw.contains("ds-secret-1234"))
        assertFalse(raw.contains("gm-secret-5678"))

        // Switching to Gemini preserves DeepSeek key intact
        repo.setActiveProvider(com.example.data.local.AiEchoProvider.GEMINI)
        val s3 = repo.aiConfigFlow.first()
        assertEquals(com.example.data.local.AiEchoProvider.GEMINI, s3.provider)
        assertEquals("gm-secret-5678", s3.apiKey)
        assertEquals("ds-secret-1234", s3.profileFor(com.example.data.local.AiEchoProvider.DEEPSEEK).apiKey)

        // Clearing active provider key also clears mirrored single-key slot
        repo.saveProviderProfile(gemini.copy(apiKey = ""), activate = false)
        val s4 = repo.aiConfigFlow.first()
        assertEquals("", s4.apiKey)
        assertNull(data.data.first()[sealed])
        assertEquals("ds-secret-1234", s4.profileFor(com.example.data.local.AiEchoProvider.DEEPSEEK).apiKey)
    }
}
