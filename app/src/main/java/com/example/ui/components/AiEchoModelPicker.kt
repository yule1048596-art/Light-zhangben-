package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AiEchoConfig
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private val PickerGroupShape = MochiRoundedRectangle(22.dp)
private const val MAX_VISIBLE_MODELS = 120

@Composable
internal fun ModelPickerPage(
    draft: AiEchoConfig,
    models: List<String>,
    isFetching: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onSelectModel: (String) -> Unit,
    onBack: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val focus = LocalFocusManager.current
    val canFetch = draft.apiKey.isNotBlank() && draft.hasSecureEndpoint && !draft.keyUnavailable
    var searchQuery by remember { mutableStateOf("") }
    var showManual by remember { mutableStateOf(false) }
    var manualModel by remember(draft.model) { mutableStateOf(draft.model) }
    val filteredModels = remember(models, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) models else models.filter { it.lowercase().contains(q) }
    }
    val visibleModels = remember(filteredModels) { filteredModels.take(MAX_VISIBLE_MODELS) }
    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = "选择模型",
                navigationIcon = { MochiBackButton(onClick = { focus.clearFocus(); onBack() }) },
                actions = {
                    MochiBarIconButton(
                        enabled = canFetch && !isFetching,
                        onClick = { focus.clearFocus(); onRefresh() },
                        modifier = Modifier.testTag("ai_models_refresh"),
                    ) {
                        if (isFetching) MochiActivityIndicator(size = 18.dp, color = cs.primary)
                        else MochiLucideIcon("refresh-cw", size = 18.dp, contentDescription = "刷新模型列表")
                    }
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (models.size > 6) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp).clip(MochiCapsule)
                        .background(MochiDefaults.groupedContainer()).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiLucideIcon("search", size = 16.dp, tint = cs.onSurfaceVariant)
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = styles.body.copy(color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.weight(1f).testTag("ai_models_search"),
                        decorationBox = { field ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) Text("搜索模型名称…", style = styles.subhead, color = cs.onSurfaceVariant)
                                field()
                            }
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        MochiLucideIcon(
                            name = "x", optical = false, size = 16.dp, tint = cs.onSurfaceVariant,
                            contentDescription = "清除搜索",
                            modifier = Modifier.mochiPressDeform(scale = 0.9f, follow = 0.dp)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { searchQuery = "" },
                        )
                    }
                }
            }
            when {
                !canFetch -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(PickerGroupShape)
                            .background(MochiDefaults.groupedContainer()).padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MochiLucideIcon("cpu", size = 28.dp, tint = cs.onSurfaceVariant)
                        Text(
                            text = if (!draft.hasSecureEndpoint) "请先返回「模型服务」填写有效的 HTTPS 地址"
                            else "请先返回填写 API Key，系统会自动获取可用模型列表",
                            style = styles.subhead.copy(lineHeight = 22.sp),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                isFetching && models.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(PickerGroupShape)
                            .background(MochiDefaults.groupedContainer()).padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MochiActivityIndicator(size = 24.dp, color = cs.primary)
                        Text("正在获取可用模型…", style = styles.subhead, color = cs.onSurfaceVariant)
                    }
                }
                errorMessage != null && models.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(PickerGroupShape)
                            .background(MochiDefaults.groupedContainer()).padding(horizontal = 20.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(errorMessage, style = styles.subhead.copy(lineHeight = 22.sp), color = cs.error)
                        MochiButton(onClick = onRefresh, modifier = Modifier.testTag("ai_models_retry")) { Text("刷新重试") }
                    }
                }
                visibleModels.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(PickerGroupShape)
                            .background(MochiDefaults.groupedContainer()).padding(horizontal = 20.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) { Text("没有匹配的模型", style = styles.subhead, color = cs.onSurfaceVariant) }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(PickerGroupShape)
                            .background(MochiDefaults.groupedContainer()).selectableGroup(),
                    ) {
                        visibleModels.forEachIndexed { index, modelId ->
                            val selected = draft.resolvedModel() == modelId
                            if (index > 0) PickerRule()
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .selectable(selected = selected, role = Role.RadioButton) { focus.clearFocus(); onSelectModel(modelId) }
                                    .heightIn(min = 54.dp).padding(horizontal = 17.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = modelId,
                                    style = if (selected) styles.subhead.emphasized().copy(fontSize = 15.sp) else styles.subhead.copy(fontSize = 15.sp),
                                    color = if (selected) cs.primary else cs.onSurface,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                )
                                if (selected) MochiLucideIcon("check", size = 20.dp, tint = cs.primary)
                            }
                        }
                    }
                    if (filteredModels.size > MAX_VISIBLE_MODELS) {
                        Text(
                            text = "已显示前 $MAX_VISIBLE_MODELS 项（共 ${filteredModels.size} 项），可输入关键词筛选",
                            style = styles.footnote, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(MochiRoundedRectangle(14.dp))
                        .mochiPressDeform(scale = 0.985f, follow = 0.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showManual = !showManual }
                        .heightIn(min = 44.dp).padding(horizontal = 6.dp).testTag("ai_models_manual_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiLucideIcon("pencil", size = 15.dp, tint = cs.onSurfaceVariant)
                    Text("自定义或手动指定模型", style = styles.footnote.copy(fontSize = 14.sp), color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    MochiLucideIcon(
                        name = if (showManual) "chevron-up" else "chevron-down",
                        size = 16.dp, tint = cs.onSurfaceVariant,
                        contentDescription = if (showManual) "收起手动输入" else "展开手动输入",
                    )
                }
                AnimatedVisibility(visible = showManual) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(PickerGroupShape).background(MochiDefaults.groupedContainer())
                            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicTextField(
                            value = manualModel,
                            onValueChange = { manualModel = it.replace("\n", "").replace("\r", "") },
                            singleLine = true,
                            textStyle = styles.body.copy(color = cs.onSurface),
                            cursorBrush = SolidColor(cs.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                val clean = manualModel.trim()
                                if (clean.isNotEmpty()) { focus.clearFocus(); onSelectModel(clean) }
                            }),
                            modifier = Modifier.weight(1f).testTag("ai_models_manual_input"),
                            decorationBox = { field ->
                                Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
                                    if (manualModel.isEmpty()) Text(draft.provider.modelHint, style = styles.footnote, color = cs.onSurfaceVariant)
                                    field()
                                }
                            },
                        )
                        MochiButton(
                            enabled = manualModel.trim().isNotEmpty(),
                            onClick = { focus.clearFocus(); onSelectModel(manualModel.trim()) },
                            modifier = Modifier.testTag("ai_models_manual_apply"),
                        ) { Text("使用") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRule() {
    Box(
        Modifier.padding(start = 17.dp).fillMaxWidth().height(1.dp)
            .background(MochiTheme.colorScheme.onSurface.copy(alpha = .07f)),
    )
}
