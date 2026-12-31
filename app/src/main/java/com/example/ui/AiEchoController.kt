package com.example.ui

import android.content.Context
import com.example.data.AiMemoryEchoService
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerRepository
import com.example.data.TransactionAiEcho
import com.example.data.local.AiEchoConfig
import com.example.data.local.AiEchoConfigStore
import com.example.data.local.AiEchoProvider
import com.example.data.local.AiProviderProfile
import com.example.data.local.MemoryPhotoStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AiEchoUiState(
    val generatingIds: Set<String> = emptySet(),
    val refreshingQuoteIds: Set<String> = emptySet(),
    val replyingIds: Set<String> = emptySet(),
    val errorsById: Map<String, String> = emptyMap(),
    val isTestingConnection: Boolean = false,
    val testResultMessage: String? = null,
    val testResultSuccess: Boolean? = null,
    val isFetchingModels: Boolean = false,
    val availableModels: List<String> = emptyList(),
    val modelsForKey: String = "",
    val modelsError: String? = null,
)

// Each instance is a single-use request. It never enters saved state or a backup.
internal class EchoSend(
    val config: AiEchoConfig,
    val id: String,
    val refresh: Boolean = false,
    val reply: String? = null,
)

internal class AiEchoController(
    private val scope: CoroutineScope,
    private val repository: LedgerRepository,
    private val aiConfigStore: AiEchoConfigStore?,
    private val aiEchoService: AiMemoryEchoService,
    private val _snackbarEvents: MutableSharedFlow<String>,
    private val categories: () -> List<LedgerCategory>,
) {
    val aiEchoConfig: StateFlow<AiEchoConfig> = (aiConfigStore?.aiConfigFlow ?: flowOf(AiEchoConfig())).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AiEchoConfig(),
    )

    private val _aiEchoUiState = MutableStateFlow(AiEchoUiState())
    val aiEchoUiState: StateFlow<AiEchoUiState> = _aiEchoUiState.asStateFlow()
    private var fetchModelsJob: Job? = null
    private var fetchModelsSeq: Long = 0L

    // ---- AI Time Echo (Multimodal Postcard) ----

    fun updateAiEchoConfig(config: AiEchoConfig, onComplete: () -> Unit = {}) {
        val store = aiConfigStore ?: return
        scope.launch {
            try {
                store.updateAiConfig(config)
                _snackbarEvents.tryEmit("AI 时光回响设置已保存")
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "保存设置失败")
            }
        }
    }

    fun saveProviderProfile(profile: AiProviderProfile, activate: Boolean = false, silent: Boolean = true) {
        val store = aiConfigStore ?: return
        scope.launch {
            try {
                store.saveProviderProfile(profile, activate)
                if (!silent) {
                    _snackbarEvents.tryEmit(
                        if (profile.apiKey.isBlank()) "已清除 ${profile.provider.label} 密钥"
                        else "已保存 ${profile.provider.label} 配置",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "保存服务配置失败")
            }
        }
    }

    fun activateProvider(provider: AiEchoProvider) {
        val store = aiConfigStore ?: return
        scope.launch {
            try {
                store.setActiveProvider(provider)
                _snackbarEvents.tryEmit("已切换至 ${provider.label}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "切换服务商失败")
            }
        }
    }

    fun updateEchoBehavior(enabled: Boolean, confirmBeforeSend: Boolean) {
        val store = aiConfigStore ?: return
        scope.launch {
            try {
                store.updateEchoBehavior(enabled, confirmBeforeSend)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "更新开关失败")
            }
        }
    }

    fun clearAiTestResult() {
        _aiEchoUiState.value = _aiEchoUiState.value.copy(testResultMessage = null, testResultSuccess = null)
    }

    fun fetchAiModels(config: AiEchoConfig, force: Boolean = false) {
        if (config.apiKey.isBlank() || !config.hasSecureEndpoint || config.keyUnavailable) return
        val key = config.modelFetchKey()
        val state = _aiEchoUiState.value
        if (!force && state.modelsForKey == key && (state.availableModels.isNotEmpty() || state.isFetchingModels)) {
            return
        }
        fetchModelsJob?.cancel()
        val seq = ++fetchModelsSeq
        _aiEchoUiState.value = state.copy(
            isFetchingModels = true,
            modelsForKey = key,
            availableModels = if (state.modelsForKey == key) state.availableModels else emptyList(),
            modelsError = null,
        )
        fetchModelsJob = scope.launch {
            val result = aiEchoService.fetchModels(config)
            if (seq != fetchModelsSeq) return@launch
            result.onSuccess { list ->
                _aiEchoUiState.value = _aiEchoUiState.value.copy(
                    isFetchingModels = false,
                    availableModels = list,
                    modelsForKey = key,
                    modelsError = null,
                )
            }.onFailure { err ->
                _aiEchoUiState.value = _aiEchoUiState.value.copy(
                    isFetchingModels = false,
                    modelsForKey = key,
                    modelsError = err.localizedMessage ?: "获取模型列表失败",
                )
            }
        }
    }

    fun testAiEchoConnection(config: AiEchoConfig) {
        if (_aiEchoUiState.value.isTestingConnection) return
        scope.launch {
            _aiEchoUiState.value = _aiEchoUiState.value.copy(
                isTestingConnection = true,
                testResultMessage = null,
                testResultSuccess = null,
            )
            aiEchoService.testConnection(config)
                .onSuccess { latencyMs ->
                    _aiEchoUiState.value = _aiEchoUiState.value.copy(
                        isTestingConnection = false,
                        testResultMessage = "连接成功（${latencyMs}ms）",
                        testResultSuccess = true,
                    )
                }
                .onFailure { err ->
                    _aiEchoUiState.value = _aiEchoUiState.value.copy(
                        isTestingConnection = false,
                        testResultMessage = err.localizedMessage ?: "连接失败，请检查配置",
                        testResultSuccess = false,
                    )
                }
        }
    }

    private val pending = MutableStateFlow<EchoSend?>(null)
    val pendingSend = pending.asStateFlow()

    fun requestSend(context: Context, id: String, refresh: Boolean = false, reply: String? = null) {
        val config = aiEchoConfig.value
        if (config.isConfigured) {
            if (config.confirmBeforeSend) {
                pending.value = EchoSend(config, id, refresh, reply)
            } else {
                dispatchSend(context, config, id, refresh, reply)
            }
        } else if (reply != null) {
            submitMemoryFollowUpReply(id, reply, null)
        }
    }

    fun cancelSend(request: EchoSend) {
        pending.compareAndSet(request, null)
    }

    fun confirmSend(context: Context, request: EchoSend) {
        if (!pending.compareAndSet(request, null)) return
        val config = request.config
        if (!config.isConfigured || config != aiEchoConfig.value) return
        dispatchSend(context, config, request.id, request.refresh, request.reply)
    }

    private fun dispatchSend(context: Context, config: AiEchoConfig, id: String, refresh: Boolean, reply: String?) {
        when {
            reply != null -> submitMemoryFollowUpReply(id, reply, config)
            refresh -> refreshMemoryQuote(context, id, config)
            else -> generateMemoryEcho(context, id, config)
        }
    }

    private fun generateMemoryEcho(context: Context, transactionId: String, config: AiEchoConfig) {
        if (!config.isConfigured || transactionId.isBlank() || transactionId in _aiEchoUiState.value.generatingIds) return
        val appContext = context.applicationContext
        scope.launch {
            _aiEchoUiState.value = _aiEchoUiState.value.copy(
                generatingIds = _aiEchoUiState.value.generatingIds + transactionId,
                errorsById = _aiEchoUiState.value.errorsById - transactionId,
            )
            try {
                val record = repository.dao.getTransactionById(transactionId)?.toRecord()
                    ?: throw IllegalStateException("找不到这条账单记录")
                val catName = LedgerCatalog.findCategory(record.categoryId, record.resolvedType(), categories()).name
                val photos = record.photoFileNames.mapNotNull { MemoryPhotoStore.loadCompressedBase64Jpeg(appContext, it) }
                aiEchoService.generateInitialEcho(config, record, catName, photos)
                    .onSuccess { res ->
                        repository.saveTransactionAiEcho(
                            transactionId,
                            TransactionAiEcho(
                                title = res.title,
                                reply = res.reply,
                                quote = res.quote,
                                quoteSource = res.quoteSource,
                                quoteKind = res.quoteKind,
                                followUpQuestion = res.followUpQuestion,
                                generatedAtMillis = System.currentTimeMillis(),
                            ),
                        )
                    }
                    .onFailure { err ->
                        _aiEchoUiState.value = _aiEchoUiState.value.copy(
                            errorsById = _aiEchoUiState.value.errorsById + (transactionId to (err.localizedMessage ?: "生成回响失败，请稍后重试")),
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiEchoUiState.value = _aiEchoUiState.value.copy(
                    errorsById = _aiEchoUiState.value.errorsById + (transactionId to (e.localizedMessage ?: "生成回响失败，请稍后重试")),
                )
            } finally {
                _aiEchoUiState.value = _aiEchoUiState.value.copy(generatingIds = _aiEchoUiState.value.generatingIds - transactionId)
            }
        }
    }

    private fun refreshMemoryQuote(context: Context, transactionId: String, config: AiEchoConfig) {
        if (!config.isConfigured || transactionId.isBlank() || transactionId in _aiEchoUiState.value.refreshingQuoteIds) return
        val appContext = context.applicationContext
        scope.launch {
            _aiEchoUiState.value = _aiEchoUiState.value.copy(
                refreshingQuoteIds = _aiEchoUiState.value.refreshingQuoteIds + transactionId,
                errorsById = _aiEchoUiState.value.errorsById - transactionId,
            )
            try {
                val record = repository.dao.getTransactionById(transactionId)?.toRecord() ?: return@launch
                val catName = LedgerCatalog.findCategory(record.categoryId, record.resolvedType(), categories()).name
                val photos = record.photoFileNames.take(1).mapNotNull { MemoryPhotoStore.loadCompressedBase64Jpeg(appContext, it) }
                aiEchoService.refreshQuote(config, record, catName, photos, record.aiEcho.quote)
                    .onSuccess { q ->
                        repository.saveTransactionAiEcho(
                            transactionId,
                            record.aiEcho.copy(
                                quote = q.quote,
                                quoteSource = q.quoteSource,
                                quoteKind = q.quoteKind,
                                generatedAtMillis = System.currentTimeMillis(),
                            ),
                        )
                    }
                    .onFailure { err ->
                        _snackbarEvents.tryEmit(err.localizedMessage ?: "换一条失败，请重试")
                    }
            } finally {
                _aiEchoUiState.value = _aiEchoUiState.value.copy(refreshingQuoteIds = _aiEchoUiState.value.refreshingQuoteIds - transactionId)
            }
        }
    }

    private fun submitMemoryFollowUpReply(transactionId: String, replyText: String, config: AiEchoConfig?) {
        val cleanReply = replyText.trim().take(280)
        if (cleanReply.isEmpty() || transactionId.isBlank() || transactionId in _aiEchoUiState.value.replyingIds) return
        scope.launch {
            val record = repository.dao.getTransactionById(transactionId)?.toRecord() ?: return@launch
            val updatedImmediate = record.aiEcho.copy(userFollowUpReply = cleanReply)
            repository.saveTransactionAiEcho(transactionId, updatedImmediate)
            if (config == null || !config.isConfigured) return@launch
            _aiEchoUiState.value = _aiEchoUiState.value.copy(replyingIds = _aiEchoUiState.value.replyingIds + transactionId)
            try {
                val catName = LedgerCatalog.findCategory(record.categoryId, record.resolvedType(), categories()).name
                aiEchoService.replyFollowUp(config, record.copy(aiEcho = updatedImmediate), catName, cleanReply)
                    .onSuccess { res ->
                        repository.saveTransactionAiEcho(
                            transactionId,
                            updatedImmediate.copy(
                                followUpClosing = res.closing,
                                title = res.refinedTitle.ifBlank { updatedImmediate.title },
                            ),
                        )
                    }
                    .onFailure { err ->
                        _snackbarEvents.tryEmit(err.localizedMessage ?: "已记录你的补充")
                    }
            } finally {
                _aiEchoUiState.value = _aiEchoUiState.value.copy(replyingIds = _aiEchoUiState.value.replyingIds - transactionId)
            }
        }
    }
}
