package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AiEchoConfig
import com.example.data.local.AiProviderProfile
import com.example.ui.AiEchoUiState
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.*
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private val DetailGroupShape = MochiRoundedRectangle(22.dp)

@Composable
internal fun ProviderDetailPage(
    profile: AiProviderProfile,
    savedProfile: AiProviderProfile,
    isActiveProvider: Boolean,
    confirmBeforeSend: Boolean,
    uiState: AiEchoUiState,
    onUpdateDraft: (AiProviderProfile) -> Unit,
    onAutoSave: (AiProviderProfile, Boolean, Boolean) -> Unit,
    onActivate: () -> Unit,
    onFetchModels: (AiEchoConfig, Boolean) -> Unit,
    onTestConnection: (AiEchoConfig) -> Unit,
    onClearTestResult: () -> Unit,
    onOpenAllModels: () -> Unit,
    onBack: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val semantic = LocalLedgerColors.current
    val focus = LocalFocusManager.current
    val localConfig = remember(profile, confirmBeforeSend) {
        profile.toAiEchoConfig(enabled = true, confirmBeforeSend = confirmBeforeSend)
    }
    val fetchKey = localConfig.modelFetchKey()
    val activeModels = if (uiState.modelsForKey == fetchKey) uiState.availableModels else emptyList()
    val activeModelsError = if (uiState.modelsForKey == fetchKey) uiState.modelsError else null
    val isFetching = uiState.isFetchingModels && uiState.modelsForKey == fetchKey
    var showManual by remember(profile.provider) { mutableStateOf(false) }
    var manualModel by remember(profile.provider, profile.model) { mutableStateOf(profile.model) }
    var localWarning by remember(profile.provider) { mutableStateOf<String?>(null) }
    var savedBadge by remember(profile.provider) { mutableStateOf(savedProfile.isReady) }
    var lastAutoAdjustedKey by remember(profile.provider) { mutableStateOf("") }

    val latestProfile by rememberUpdatedState(profile)
    val latestSaved by rememberUpdatedState(savedProfile)
    val latestOnAutoSave by rememberUpdatedState(onAutoSave)

    LaunchedEffect(profile.apiKey, profile.baseUrl, profile.model) {
        if (profile == savedProfile) {
            savedBadge = savedProfile.isReady
            return@LaunchedEffect
        }
        savedBadge = false
        if (profile.apiKey.isNotBlank() && !profile.hasSecureEndpoint) return@LaunchedEffect
        delay(450)
        onAutoSave(profile, false, true)
        savedBadge = profile.isReady
    }
    DisposableEffect(profile.provider) {
        onDispose {
            val validToSave = latestProfile.apiKey.isBlank() || latestProfile.hasSecureEndpoint
            if (validToSave && latestProfile != latestSaved) {
                latestOnAutoSave(latestProfile, false, true)
            }
        }
    }
    LaunchedEffect(fetchKey) {
        if (profile.apiKey.length >= 8 && profile.hasSecureEndpoint && !profile.keyUnavailable && uiState.modelsForKey != fetchKey) {
            delay(550)
            onFetchModels(localConfig, false)
        }
    }
    LaunchedEffect(uiState.modelsForKey, activeModels) {
        if (uiState.modelsForKey == fetchKey && activeModels.isNotEmpty() && lastAutoAdjustedKey != fetchKey) {
            lastAutoAdjustedKey = fetchKey
            if (profile.resolvedModel() !in activeModels) {
                val chosen = profile.provider.defaultModel.takeIf { it in activeModels } ?: activeModels.first()
                val updated = profile.copy(model = chosen)
                onUpdateDraft(updated)
                onAutoSave(updated, false, true)
            }
        }
    }
    fun edit(next: AiProviderProfile) {
        localWarning = null
        onClearTestResult()
        onUpdateDraft(next)
    }
    val statusBadge = when {
        isActiveProvider -> "使用中"
        profile.isReady -> "已配置"
        else -> "未配置"
    }
    val busy = uiState.isTestingConnection

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = profile.provider.label,
                navigationIcon = { MochiBackButton(onClick = { focus.clearFocus(); onBack() }) },
                actions = {
                    val chipBg = when {
                        isActiveProvider -> semantic.income.copy(alpha = 0.14f)
                        profile.isReady -> cs.primaryContainer
                        else -> cs.surfaceContainerHigh
                    }
                    val chipFg = when {
                        isActiveProvider -> semantic.income
                        profile.isReady -> cs.primary
                        else -> cs.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier.clip(MochiCapsule).background(chipBg).padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(statusBadge, style = styles.footnote.emphasized(), color = chipFg, maxLines = 1)
                    }
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            val credFooter = when {
                profile.keyUnavailable -> "本机密钥暂不可用，请重新填写 API Key"
                profile.apiKey.isNotBlank() && !profile.hasSecureEndpoint -> "请填写有效的 HTTPS 接口地址（不含用户名、参数或密钥）"
                savedBadge -> "已本机硬件加密保存，不随备份导出；测试与拉取仅发送密钥"
                else -> "填写后自动本机加密保存，不随备份导出，无需手动保存"
            }
            MochiListSection(header = "连接凭证", footer = credFooter) {
                DetailKeyRow(
                    value = profile.apiKey,
                    enabled = !busy,
                    onChange = { edit(profile.copy(apiKey = it.trim(), keyUnavailable = false)) },
                )
                DetailEndpointRow(
                    value = profile.baseUrl,
                    defaultValue = profile.provider.defaultBaseUrl,
                    enabled = !busy,
                    onChange = { edit(profile.copy(baseUrl = it.replace("\n", "").replace("\r", ""))) },
                    onReset = { focus.clearFocus(); edit(profile.copy(baseUrl = profile.provider.defaultBaseUrl)) },
                )
            }
            DetailModelsSection(
                profile = profile,
                models = activeModels,
                isFetching = isFetching,
                errorMessage = activeModelsError,
                showManual = showManual,
                manualModel = manualModel,
                onToggleManual = { showManual = !showManual },
                onManualChange = { manualModel = it.replace("\n", "").replace("\r", "") },
                onRefresh = { focus.clearFocus(); onFetchModels(localConfig, true) },
                onSelectModel = { picked -> focus.clearFocus(); edit(profile.copy(model = picked)) },
                onOpenAllModels = onOpenAllModels,
            )

            val testMessage = localWarning ?: uiState.testResultMessage
            val isSuccess = localWarning == null && uiState.testResultSuccess == true
            MochiListSection {
                if (profile.isReady) {
                    MochiListButton(
                        text = if (busy) "连接中…" else "测试连接",
                        centered = true,
                        onClick = {
                            if (busy) return@MochiListButton
                            focus.clearFocus()
                            localWarning = null
                            onAutoSave(profile, false, true)
                            onTestConnection(localConfig)
                        },
                        modifier = Modifier.testTag("ai_test_connection_button"),
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp)
                            .testTag("ai_test_connection_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "测试连接",
                            style = styles.body.emphasized(),
                            color = cs.onSurfaceVariant.copy(alpha = 0.45f),
                        )
                    }
                }
                if (profile.isReady && !isActiveProvider) {
                    MochiListButton(
                        text = "设为当前使用",
                        centered = true,
                        onClick = { focus.clearFocus(); onActivate() },
                        modifier = Modifier.testTag("ai_activate_provider_button"),
                    )
                }
                if (savedProfile.apiKey.isNotBlank() || profile.apiKey.isNotBlank()) {
                    MochiListButton(
                        text = "清除密钥",
                        destructive = true,
                        centered = true,
                        onClick = {
                            focus.clearFocus()
                            val cleared = profile.copy(apiKey = "", keyUnavailable = false)
                            edit(cleared)
                            onAutoSave(cleared, false, false)
                        },
                        modifier = Modifier.testTag("ai_clear_key_button"),
                    )
                }
            }
            if (testMessage != null) {
                Text(
                    text = testMessage,
                    style = styles.subhead,
                    color = if (isSuccess) semantic.income else cs.error,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}
@Composable
private fun DetailKeyRow(value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val cs = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val focus = LocalFocusManager.current
    var visible by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MochiLucideIcon("key-round", size = 18.dp, tint = cs.primary)
        BasicTextField(
            value = value, enabled = enabled, onValueChange = onChange,
            textStyle = styles.body.copy(color = cs.onSurface), singleLine = true,
            cursorBrush = SolidColor(cs.primary),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.weight(1f).testTag("ai_api_key_input"),
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text("粘贴 API Key", style = styles.body, color = cs.onSurfaceVariant.copy(alpha = 0.65f))
                    field()
                }
            },
        )
        Box(
            modifier = Modifier.size(44.dp).clip(MochiCapsule)
                .mochiPressDeform(scale = 0.92f, follow = 0.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { visible = !visible },
            contentAlignment = Alignment.Center,
        ) {
            MochiLucideIcon(
                if (visible) "eye-off" else "eye", size = 18.dp, tint = cs.onSurfaceVariant,
                contentDescription = if (visible) "隐藏密钥" else "显示密钥",
            )
        }
    }
}

@Composable
private fun DetailEndpointRow(
    value: String, defaultValue: String, enabled: Boolean,
    onChange: (String) -> Unit, onReset: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val focus = LocalFocusManager.current
    val modified = value.trim().trimEnd('/').ifEmpty { defaultValue } != defaultValue
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("接口地址", style = styles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (modified) {
                Text(
                    "恢复默认", style = styles.footnote.emphasized(), color = cs.primary,
                    modifier = Modifier.mochiPressDeform(scale = 0.95f, follow = 0.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onReset)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        BasicTextField(
            value = value, enabled = enabled, onValueChange = onChange,
            singleLine = true,
            textStyle = styles.subhead.copy(fontSize = 15.sp, color = cs.onSurface),
            cursorBrush = SolidColor(cs.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth().testTag("ai_base_url_input"),
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().heightIn(min = 30.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(defaultValue, style = styles.subhead, color = cs.onSurfaceVariant.copy(alpha = 0.65f))
                    field()
                }
            },
        )
    }
}
@Composable
private fun DetailModelsSection(
    profile: AiProviderProfile, models: List<String>, isFetching: Boolean, errorMessage: String?,
    showManual: Boolean, manualModel: String,
    onToggleManual: () -> Unit, onManualChange: (String) -> Unit,
    onRefresh: () -> Unit, onSelectModel: (String) -> Unit, onOpenAllModels: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val focus = LocalFocusManager.current
    val canFetch = profile.apiKey.isNotBlank() && profile.hasSecureEndpoint && !profile.keyUnavailable
    val currentModel = profile.resolvedModel()
    val previewModels = remember(models, currentModel) {
        if (models.size <= 6) models
        else (listOfNotNull(currentModel.takeIf { it in models }) + models.filterNot { it == currentModel }).take(5)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("可用模型", style = styles.subhead.emphasized(), color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (canFetch) {
                Row(
                    modifier = Modifier.clip(MochiCapsule).mochiPressDeform(scale = 0.94f, follow = 0.dp)
                        .clickable(enabled = !isFetching, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onRefresh)
                        .padding(horizontal = 6.dp, vertical = 2.dp).testTag("ai_detail_refresh_models"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isFetching) MochiActivityIndicator(size = 13.dp, color = cs.primary)
                    else MochiLucideIcon("refresh-cw", size = 13.dp, tint = cs.primary)
                    Text(if (isFetching) "获取中" else "刷新", style = styles.footnote.emphasized(), color = cs.primary)
                }
            }
        }
        Column(modifier = Modifier.fillMaxWidth().clip(DetailGroupShape).background(MochiDefaults.groupedContainer()).selectableGroup()) {
            when {
                !canFetch -> MochiListRow(
                    title = "默认预设：$currentModel", subtitle = "填入 API Key 后自动拉取真实可用列表",
                    leading = { MochiLucideIcon("cpu", size = 18.dp, tint = cs.onSurfaceVariant) },
                )
                isFetching && models.isEmpty() -> Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MochiActivityIndicator(size = 16.dp, color = cs.primary)
                    Text("正在自动获取可用模型…", style = styles.subhead, color = cs.onSurfaceVariant)
                }
                errorMessage != null && models.isEmpty() -> {
                    MochiListRow(title = currentModel, subtitle = errorMessage)
                    MochiListButton(text = "重新获取模型列表", centered = true, onClick = onRefresh)
                }
                models.isEmpty() -> MochiListRow(
                    title = currentModel, subtitle = "点击上方「刷新」获取模型列表",
                    leading = { MochiLucideIcon("cpu", size = 18.dp, tint = cs.primary) },
                )
                else -> {
                    previewModels.forEachIndexed { idx, id ->
                        if (idx > 0) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(cs.onSurface.copy(alpha = 0.07f)))
                        val selected = id == currentModel
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .selectable(selected = selected, role = Role.RadioButton) { onSelectModel(id) }
                                .heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = id, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                style = if (selected) styles.subhead.emphasized().copy(fontSize = 15.sp) else styles.subhead.copy(fontSize = 15.sp),
                                color = if (selected) cs.primary else cs.onSurface,
                            )
                            if (selected) MochiLucideIcon("check", size = 18.dp, tint = cs.primary)
                        }
                    }
                    if (models.size > 6) {
                        Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(cs.onSurface.copy(alpha = 0.07f)))
                        MochiListRow(
                            title = "查看全部 ${models.size} 个模型", chevron = true, onClick = onOpenAllModels,
                            modifier = Modifier.testTag("ai_detail_open_all_models"),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().clip(MochiRoundedRectangle(12.dp))
                .mochiPressDeform(scale = 0.985f, follow = 0.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggleManual)
                .heightIn(min = 40.dp).padding(horizontal = 16.dp).testTag("ai_detail_manual_toggle"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MochiLucideIcon("pencil", size = 14.dp, tint = cs.onSurfaceVariant)
            Text("自定义或手动指定模型", style = styles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            MochiLucideIcon(if (showManual) "chevron-up" else "chevron-down", size = 15.dp, tint = cs.onSurfaceVariant)
        }
        AnimatedVisibility(visible = showManual) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(DetailGroupShape).background(MochiDefaults.groupedContainer())
                    .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BasicTextField(
                    value = manualModel, onValueChange = onManualChange, singleLine = true,
                    textStyle = styles.body.copy(color = cs.onSurface), cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        val clean = manualModel.trim()
                        if (clean.isNotEmpty()) { focus.clearFocus(); onSelectModel(clean) }
                    }),
                    modifier = Modifier.weight(1f).testTag("ai_detail_manual_input"),
                    decorationBox = { field ->
                        Box(Modifier.heightIn(min = 38.dp), contentAlignment = Alignment.CenterStart) {
                            if (manualModel.isEmpty()) Text(profile.provider.modelHint, style = styles.footnote, color = cs.onSurfaceVariant)
                            field()
                        }
                    },
                )
                MochiButton(enabled = manualModel.trim().isNotEmpty(), onClick = { focus.clearFocus(); onSelectModel(manualModel.trim()) }) {
                    Text("使用")
                }
            }
        }
    }
}
