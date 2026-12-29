package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerFormatters
import com.example.data.TransactionType
import com.example.ui.CategoryBudgetProgress
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private const val RouteList = "category.list"
private const val RouteEditor = "category.editor"
private const val PrimaryActionNavId = "category.primary"

@Composable
fun CategoryManagerSheet(
    state: MochiSheetState,
    customCategories: List<LedgerCategory>,
    onDismiss: () -> Unit,
    onSaveCategory: (String?, String, TransactionType, String, String, () -> Unit) -> Unit,
    onDeleteCategory: (String) -> Unit,
) {
    val sheetNav = rememberMochiNavigator(RouteList)
    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var editingCategory by remember { mutableStateOf<LedgerCategory?>(null) }
    var pendingDelete by remember { mutableStateOf<LedgerCategory?>(null) }

    MochiSheet(state = state, navigator = sheetNav, onDismiss = onDismiss) {
        MochiNavHost(
            navigator = sheetNav,
            spec = MochiNavDefaults.spec(pushBackdrop = MochiDefaults.sheetBackground()),
            modifier = Modifier.fillMaxSize(),
        ) { route ->
            when (route) {
                RouteList -> CategoryListRoute(
                    selectedType = selectedType,
                    onTypeChange = { selectedType = it },
                    customCategories = customCategories.filter { it.type == selectedType },
                    onClose = { state.hide() },
                    onAdd = {
                        editingCategory = null
                        sheetNav.push(RouteEditor)
                    },
                    onEdit = { cat ->
                        editingCategory = cat
                        sheetNav.push(RouteEditor)
                    },
                    onRequestDelete = { pendingDelete = it },
                )

                RouteEditor -> CategoryEditorRoute(
                    editing = editingCategory,
                    type = editingCategory?.type ?: selectedType,
                    onBack = { sheetNav.pop() },
                    onSave = { existingId, name, type, iconKey, colorHex ->
                        onSaveCategory(existingId, name, type, iconKey, colorHex) { sheetNav.pop() }
                    },
                )
            }
        }
    }

    LedgerConfirmDialog(
        visible = pendingDelete != null,
        title = "删除分类「${pendingDelete?.name.orEmpty()}」？",
        body = "已使用该分类的账单会归入「其他${pendingDelete?.type?.label.orEmpty()}」，金额不受影响。",
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            val target = pendingDelete
            pendingDelete = null
            if (target != null) onDeleteCategory(target.id)
        },
        onDismiss = { pendingDelete = null },
    )
}

@Composable
private fun CategoryListRoute(
    selectedType: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
    customCategories: List<LedgerCategory>,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (LedgerCategory) -> Unit,
    onRequestDelete: (LedgerCategory) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val typeLabels = remember { persistentListOf("支出", "收入") }
    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = stringResource(R.string.custom_cat_manage_title),
                navigationIcon = {
                    MochiBarIconButton(onClick = onClose, navId = "category.leading", contentKey = "close") {
                        MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    MochiBarIconButton(
                        onClick = onAdd,
                        navId = PrimaryActionNavId,
                        contentKey = "plus",
                        modifier = Modifier.testTag("add_custom_category_top_button"),
                    ) {
                        MochiLucideIcon("plus", optical = false, contentDescription = stringResource(R.string.custom_cat_add))
                    }
                },
            )
        },
    ) {
        MochiSegmentedControl(
            selectedIndex = if (selectedType == TransactionType.EXPENSE) 0 else 1,
            onSelect = { onTypeChange(if (it == 0) TransactionType.EXPENSE else TransactionType.INCOME) },
            items = typeLabels,
            modifier = Modifier.fillMaxWidth(),
        )
        MochiListSection(header = "我的分类") {
            customCategories.forEach { cat ->
                key(cat.id) {
                    MochiSwipeRow(
                        actions = listOf(
                            MochiSwipeAction(
                                label = stringResource(R.string.action_delete),
                                color = cs.error,
                                onClick = { onRequestDelete(cat) },
                            ),
                        ),
                    ) {
                        MochiListRow(
                            title = cat.name,
                            chevron = true,
                            leading = { MochiLucideIcon(cat.iconName) },
                            onClick = { onEdit(cat) },
                            modifier = Modifier.testTag("custom_category_row_${cat.id}"),
                        )
                    }
                }
            }
            MochiListButton(
                text = "新建${selectedType.label}分类",
                onClick = onAdd,
                modifier = Modifier.testTag("add_custom_category_button"),
            )
        }
        MochiListSection(header = "内置分类", footer = "内置分类不可编辑或删除。") {
            val builtIn = LedgerCatalog.categoriesFor(selectedType)
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
                builtIn.chunked(4).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { cat ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            ) {
                                LedgerIconBadge(iconName = cat.iconName, size = 38.dp, iconSize = 18.dp, cornerRadius = 11.dp)
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(cat.name, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryEditorRoute(
    editing: LedgerCategory?,
    type: TransactionType,
    onBack: () -> Unit,
    onSave: (String?, String, TransactionType, String, String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    var name by remember(editing) { mutableStateOf(editing?.name ?: "") }
    var iconKey by remember(editing) { mutableStateOf(editing?.iconKey ?: LedgerCatalog.customIconOptions.first().key) }
    var showError by remember { mutableStateOf(false) }
    val colorHex = editing?.colorHex ?: LedgerCatalog.customColorHexPalette.first()
    val previewIconName = LedgerCatalog.iconNameForKey(iconKey)

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = if (editing == null) "新建${type.label}分类" else "编辑分类",
                navigationIcon = { MochiBackButton(onClick = onBack) },
                actions = {
                    MochiBarButton(
                        text = stringResource(R.string.action_save),
                        navId = PrimaryActionNavId,
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isEmpty()) showError = true else onSave(editing?.id, trimmed, type, iconKey, colorHex)
                        },
                        modifier = Modifier.testTag("custom_category_save_button"),
                    )
                },
            )
        },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) {
            LedgerIconBadge(
                iconName = previewIconName,
                selected = true,
                size = 64.dp,
                iconSize = 30.dp,
                cornerRadius = 18.dp,
            )
            Spacer(modifier = Modifier.height(10.dp))
            MochiBlurText(
                text = name.trim().ifEmpty { "分类名称" },
                style = MochiTheme.textStyles.titleMedium.emphasized(),
                color = if (name.isBlank()) cs.onSurfaceVariant else cs.onSurface,
            )
        }
        MochiListSection(header = stringResource(R.string.custom_cat_name_label)) {
            MochiListTextFieldRow(
                value = name,
                onValueChange = { if (it.length <= 20) { name = it; showError = false } },
                label = "名称",
                placeholder = "如：咖啡、宠物、健身",
                modifier = Modifier.testTag("custom_category_name_input"),
            )
        }
        MochiBlurVisibility(visible = showError) {
            Text(
                text = "请输入分类名称",
                style = MochiTheme.textStyles.footnote,
                color = cs.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        MochiListSection(header = stringResource(R.string.custom_cat_pick_icon)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
                LedgerCatalog.customIconOptions.chunked(4).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { opt ->
                            LedgerIconTile(
                                iconName = opt.iconName,
                                label = opt.label,
                                selected = iconKey == opt.key,
                                onClick = { iconKey = opt.key },
                                modifier = Modifier.weight(1f),
                                testTag = "custom_icon_${opt.key}",
                            )
                        }
                        repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryBudgetDialog(
    state: MochiSheetState,
    expenseCategories: List<LedgerCategory>,
    editingBudget: CategoryBudgetProgress?,
    onDismiss: () -> Unit,
    onSave: (String, Long, () -> Unit) -> Unit,
    onDelete: ((String, () -> Unit) -> Unit)? = null,
) {
    var selectedCategoryId by remember(editingBudget) {
        mutableStateOf(editingBudget?.category?.id ?: expenseCategories.first().id)
    }
    var amountText by remember(editingBudget) {
        mutableStateOf(
            if (editingBudget != null && editingBudget.limitCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingBudget.limitCents).replace(",", "")
            } else ""
        )
    }
    var showError by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val presets = remember { listOf(500L, 1000L, 2000L, 3000L) }
    val rowState = rememberLazyListState()

    LedgerFormSheet(
        state = state,
        title = if (editingBudget == null) stringResource(R.string.cat_budget_dialog_title) else "${editingBudget.category.name}预算",
        onDismiss = onDismiss,
        primaryLabel = stringResource(R.string.action_save),
        primaryTestTag = "cat_budget_save_button",
        errorMessage = if (showError) stringResource(R.string.error_invalid_amount) else null,
        deleteLabel = if (editingBudget != null && onDelete != null) "移除分类预算" else null,
        onDelete = if (editingBudget != null && onDelete != null) ({ showDeleteConfirm = true }) else null,
        deleteTestTag = "cat_budget_delete_button",
        onPrimary = {
            val cents = LedgerFormatters.parseYuanToCents(amountText)
            if (cents != null) {
                onSave(selectedCategoryId, cents) { state.hide() }
            } else {
                showError = true
            }
        },
    ) {
        if (editingBudget == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MochiListSectionHeader(text = stringResource(R.string.sheet_category_label))
                LazyRow(
                    state = rowState,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(rowState, extent = 16.dp, vertical = false),
                ) {
                    items(expenseCategories, key = { it.id }) { cat ->
                        LedgerIconTile(
                            iconName = cat.iconName,
                            label = cat.name,
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            modifier = Modifier.width(72.dp),
                        )
                    }
                }
            }
        }
        MochiListSection(
            header = stringResource(R.string.cat_budget_limit_label),
            footer = editingBudget?.let { "本月已用 ${LedgerFormatters.formatYuan(it.spentCents)}" },
        ) {
            MochiListTextFieldRow(
                value = amountText,
                onValueChange = { raw ->
                    if (raw.length <= 12 && raw.all { it.isDigit() || it == '.' }) {
                        amountText = raw
                        showError = false
                    }
                },
                label = "限额",
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("cat_budget_amount_input"),
            )
        }
        MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
            presets.forEach { yuan ->
                MochiChip(
                    label = "¥$yuan",
                    selected = amountText == yuan.toString(),
                    onClick = { amountText = yuan.toString(); showError = false },
                )
            }
        }
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingBudget != null && onDelete != null,
        title = "移除「${editingBudget?.category?.name.orEmpty()}」预算？",
        body = "移除后不再追踪该分类的月度上限，已记录的账单不受影响。",
        confirmLabel = "移除",
        onConfirm = {
            showDeleteConfirm = false
            editingBudget?.let { item -> onDelete?.invoke(item.docId) { state.hide() } }
        },
        onDismiss = { showDeleteConfirm = false },
    )
}
