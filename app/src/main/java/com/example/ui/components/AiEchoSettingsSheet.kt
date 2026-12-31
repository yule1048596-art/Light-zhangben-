package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AiEchoConfig
import com.example.data.local.AiEchoProvider
import com.example.data.local.AiProviderProfile
import com.example.ui.AiEchoUiState
import ui.feice.mochi.basic.*
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.*
import ui.feice.mochi.navigation.*
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

private const val Home = "echo.home"
private const val Provider = "echo.provider"
private const val Models = "echo.models"

private val ORDERED_PROVIDERS = listOf(
    AiEchoProvider.DEEPSEEK, AiEchoProvider.DOUBAO, AiEchoProvider.GEMINI,
    AiEchoProvider.QWEN, AiEchoProvider.SILICONFLOW, AiEchoProvider.OPENAI_COMPAT,
)

private fun providerIcon(provider: AiEchoProvider): String = when (provider) {
    AiEchoProvider.DEEPSEEK -> "compass"
    AiEchoProvider.DOUBAO -> "message-circle"
    AiEchoProvider.GEMINI -> "sparkles"
    AiEchoProvider.QWEN -> "cloud"
    AiEchoProvider.SILICONFLOW -> "layers"
    AiEchoProvider.OPENAI_COMPAT -> "cable"
}

@Composable
fun AiEchoSettingsSheet(
    state: MochiSheetState,
    config: AiEchoConfig,
    uiState: AiEchoUiState,
    onClearTestResult: () -> Unit,
    onFetchModels: (AiEchoConfig, Boolean) -> Unit,
    onTestConnection: (AiEchoConfig) -> Unit,
    onSaveProfile: (AiProviderProfile, Boolean, Boolean) -> Unit,
    onActivateProvider: (AiEchoProvider) -> Unit,
    onUpdateBehavior: (Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val nav = rememberMochiNavigator(Home)
    val focus = LocalFocusManager.current
    var inspectingProvider by remember { mutableStateOf(config.provider) }
    // Keep edits detached from live DataStore emissions so switching apps never resets focus or text.
    val drafts = remember { mutableStateMapOf<AiEchoProvider, AiProviderProfile>() }
    val activeDraft = drafts[inspectingProvider] ?: config.profileFor(inspectingProvider)
    val activeConfig = remember(activeDraft, config.enabled, config.confirmBeforeSend) {
        activeDraft.toAiEchoConfig(enabled = config.enabled, confirmBeforeSend = config.confirmBeforeSend)
    }
    LaunchedEffect(Unit) { onClearTestResult() }
    MochiSheet(state = state, navigator = nav, onDismiss = onDismiss) {
        MochiNavHost(
            navigator = nav,
            spec = MochiNavDefaults.spec(pushBackdrop = MochiDefaults.sheetBackground()),
            modifier = Modifier.fillMaxSize(),
        ) { route ->
            when (route) {
                Provider -> ProviderDetailPage(
                    profile = activeDraft,
                    savedProfile = config.profileFor(inspectingProvider),
                    isActiveProvider = config.provider == inspectingProvider && config.profileFor(inspectingProvider).isReady,
                    confirmBeforeSend = config.confirmBeforeSend,
                    uiState = uiState,
                    onUpdateDraft = { drafts[inspectingProvider] = it },
                    onAutoSave = onSaveProfile,
                    onActivate = {
                        if (activeDraft != config.profileFor(inspectingProvider)) onSaveProfile(activeDraft, true, false)
                        else onActivateProvider(inspectingProvider)
                    },
                    onFetchModels = onFetchModels,
                    onTestConnection = onTestConnection,
                    onClearTestResult = onClearTestResult,
                    onOpenAllModels = { focus.clearFocus(); nav.push(Models) },
                    onBack = { focus.clearFocus(); nav.pop() },
                )
                Models -> {
                    val fetchKey = activeConfig.modelFetchKey()
                    ModelPickerPage(
                        draft = activeConfig,
                        models = if (uiState.modelsForKey == fetchKey) uiState.availableModels else emptyList(),
                        isFetching = uiState.isFetchingModels && uiState.modelsForKey == fetchKey,
                        errorMessage = if (uiState.modelsForKey == fetchKey) uiState.modelsError else null,
                        onRefresh = { onFetchModels(activeConfig, true) },
                        onSelectModel = { picked ->
                            val next = activeDraft.copy(model = picked)
                            drafts[inspectingProvider] = next
                            onSaveProfile(next, false, true)
                            nav.pop()
                        },
                        onBack = { focus.clearFocus(); nav.pop() },
                    )
                }
                else -> AiEchoHomePage(
                    config = config,
                    onClose = { state.hide() },
                    onToggleEnabled = { onUpdateBehavior(it, config.confirmBeforeSend) },
                    onToggleConfirm = { onUpdateBehavior(config.enabled, it) },
                    onOpenProvider = { p ->
                        focus.clearFocus()
                        drafts[p] = config.profileFor(p)
                        inspectingProvider = p
                        onClearTestResult()
                        nav.push(Provider)
                    },
                )
            }
        }
    }
}
@Composable
private fun AiEchoHomePage(
    config: AiEchoConfig,
    onClose: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleConfirm: (Boolean) -> Unit,
    onOpenProvider: (AiEchoProvider) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val hasReadyProvider = ORDERED_PROVIDERS.any { config.profileFor(it).isReady }
    val activeReady = config.isConfigured
    val activeSubtitle = when {
        activeReady -> "当前使用 ${config.provider.label}，${config.resolvedModel()}"
        !config.enabled && hasReadyProvider -> "已暂停，照片和手记仍可离线保存"
        config.keyUnavailable -> "本机密钥暂不可用，请重新填写"
        else -> "填入任一服务商密钥即可自动启用"
    }
    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = "AI 时光回响",
                navigationIcon = {
                    MochiBarIconButton(onClick = onClose, modifier = Modifier.testTag("ai_settings_close")) {
                        MochiLucideIcon("x", optical = false, contentDescription = "关闭")
                    }
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            MochiListSection {
                MochiListRow(
                    title = "开启 AI 回响",
                    subtitle = activeSubtitle,
                    trailing = {
                        MochiSwitch(
                            checked = config.enabled && hasReadyProvider,
                            enabled = hasReadyProvider,
                            onCheckedChange = onToggleEnabled,
                            modifier = Modifier.testTag("ai_echo_enabled_switch"),
                        )
                    },
                )
            }

            MochiListSection(header = "模型服务") {
                ORDERED_PROVIDERS.forEach { provider ->
                    val pProfile = config.profileFor(provider)
                    val isCurrent = config.provider == provider && pProfile.isReady
                    val subtitle = when {
                        pProfile.keyUnavailable -> "密钥需重新填写"
                        pProfile.isReady -> pProfile.resolvedModel()
                        else -> null
                    }
                    MochiListRow(
                        title = provider.label,
                        subtitle = subtitle,
                        leading = {
                            MochiLucideIcon(
                                name = providerIcon(provider),
                                size = 20.dp,
                                tint = if (isCurrent) cs.primary else cs.onSurfaceVariant,
                            )
                        },
                        status = if (isCurrent || pProfile.isReady) {
                            { MochiListStatusChip(text = if (isCurrent) "使用中" else "已配置") }
                        } else null,
                        chevron = true,
                        onClick = { onOpenProvider(provider) },
                        modifier = Modifier.testTag("ai_provider_row_${provider.name}"),
                    )
                }
            }

            MochiListSection(header = "偏好设置") {
                MochiListRow(
                    title = "每次发送前确认",
                    subtitle = "默认关闭，保存手记后直接生成回响",
                    trailing = {
                        MochiSwitch(
                            checked = config.confirmBeforeSend,
                            onCheckedChange = onToggleConfirm,
                            modifier = Modifier.testTag("ai_confirm_before_send_switch"),
                        )
                    },
                )
            }

            Text(
                text = "API Key 仅在本机硬件加密存储，不随账本备份导出；测试连接与获取模型仅发送密钥，不发送账单与手记。",
                style = styles.footnote.copy(lineHeight = 20.sp),
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
