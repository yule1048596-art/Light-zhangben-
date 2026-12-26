package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountType
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerFormatters
import com.example.data.RecurringFrequency
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionType
import com.example.ui.AccountSummary
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader

@Composable
fun AccountEditorDialog(
    state: MochiSheetState,
    editingAccount: AccountSummary?,
    onDismiss: () -> Unit,
    onSave: (String?, String, AccountType, Long, String) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    var name by remember(editingAccount) { mutableStateOf(editingAccount?.name ?: "") }
    var accountType by remember(editingAccount) { mutableStateOf(editingAccount?.accountType ?: AccountType.EWALLET) }
    var balanceInput by remember(editingAccount) {
        mutableStateOf(
            if (editingAccount != null && editingAccount.initialBalanceCents != 0L) {
                LedgerFormatters.formatCompactYuan(editingAccount.initialBalanceCents).replace(",", "")
            } else ""
        )
    }
    val colorHex = editingAccount?.colorHex ?: LedgerCatalog.customColorHexPalette.first()
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val isDefaultBuiltIn = editingAccount?.docId?.startsWith("default_") == true
    val canDelete = editingAccount != null && editingAccount.persisted && !isDefaultBuiltIn && onDelete != null

    LedgerFormSheet(
        state = state,
        title = if (editingAccount == null) stringResource(R.string.accounts_dialog_add) else stringResource(R.string.accounts_dialog_edit),
        onDismiss = onDismiss,
        primaryLabel = stringResource(R.string.action_save),
        primaryTestTag = "account_save_button",
        errorMessage = errorMsg,
        deleteLabel = if (canDelete) "删除账户" else null,
        onDelete = if (canDelete) ({ showDeleteConfirm = true }) else null,
        deleteTestTag = "account_delete_button",
        onPrimary = {
            val trimmed = name.trim()
            val cents = LedgerFormatters.parseYuanToCents(balanceInput.ifBlank { "0" }, allowNegative = true, allowZero = true)
            when {
                trimmed.isEmpty() -> errorMsg = "请输入账户名称"
                cents == null -> errorMsg = "请输入有效的余额数字"
                else -> {
                    onSave(editingAccount?.docId, trimmed, accountType, cents, colorHex)
                    state.hide()
                }
            }
        },
    ) {
        MochiListSection(header = "账户信息") {
            MochiListTextFieldRow(
                value = name,
                onValueChange = { if (it.length <= 30) { name = it; errorMsg = null } },
                label = "名称",
                placeholder = "如：招商银行储蓄卡",
                modifier = Modifier.testTag("account_name_input"),
            )
            MochiListTextFieldRow(
                value = balanceInput,
                onValueChange = { raw ->
                    if (raw.length <= 12 && raw.all { it.isDigit() || it == '.' || it == '-' }) {
                        balanceInput = raw
                        errorMsg = null
                    }
                },
                label = "初始余额",
                placeholder = "0.00（负债可填负数）",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("account_balance_input"),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MochiListSectionHeader(text = stringResource(R.string.accounts_type_label))
            MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
                AccountType.entries.forEach { t ->
                    MochiChip(label = t.label, selected = accountType == t, onClick = { accountType = t })
                }
            }
        }
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingAccount != null && onDelete != null,
        title = "删除「${editingAccount?.name.orEmpty()}」？",
        body = "账户删除后，历史账单仍会保留原账户名称，但不再计入资产统计。",
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            showDeleteConfirm = false
            editingAccount?.let { onDelete?.invoke(it.docId) }
            state.hide()
        },
        onDismiss = { showDeleteConfirm = false },
    )
}

@Composable
fun RecurringRuleDialog(
    state: MochiSheetState,
    editingRule: RecurringRuleRecord?,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (String?, String, TransactionType, Long, String, String, String, RecurringFrequency, Int, Boolean) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    var title by remember(editingRule) { mutableStateOf(editingRule?.title ?: "") }
    var type by remember(editingRule) {
        mutableStateOf(editingRule?.resolvedType()?.takeIf { it != TransactionType.TRANSFER } ?: TransactionType.EXPENSE)
    }
    var amountText by remember(editingRule) {
        mutableStateOf(
            if (editingRule != null && editingRule.amountCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingRule.amountCents).replace(",", "")
            } else ""
        )
    }
    val categories = LedgerCatalog.categoriesFor(type, customCategories)
    var categoryId by remember(editingRule, type) {
        mutableStateOf(editingRule?.takeIf { it.resolvedType() == type }?.categoryId ?: categories.first().id)
    }
    var accountName by remember(editingRule) { mutableStateOf(editingRule?.accountName ?: accountNames.firstOrNull() ?: "银行卡") }
    var frequency by remember(editingRule) { mutableStateOf(editingRule?.resolvedFrequency() ?: RecurringFrequency.MONTHLY) }
    var dayOfPeriod by remember(editingRule) { mutableIntStateOf(editingRule?.dayOfPeriod?.toInt() ?: 1) }
    var note by remember(editingRule) { mutableStateOf(editingRule?.note ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LedgerFormSheet(
        state = state,
        title = if (editingRule == null) stringResource(R.string.recurring_dialog_add) else stringResource(R.string.recurring_dialog_edit),
        onDismiss = onDismiss,
        primaryLabel = stringResource(R.string.action_save),
        primaryTestTag = "recurring_save_button",
        errorMessage = errorMsg,
        deleteLabel = if (editingRule != null && onDelete != null) "删除周期账单" else null,
        onDelete = if (editingRule != null && onDelete != null) ({ showDeleteConfirm = true }) else null,
        deleteTestTag = "recurring_delete_button",
        onPrimary = {
            val trimmed = title.trim()
            val cents = LedgerFormatters.parseYuanToCents(amountText)
            when {
                trimmed.isEmpty() -> errorMsg = "请输入账单名称"
                cents == null -> errorMsg = "请输入大于 0 的有效金额"
                else -> {
                    onSave(editingRule?.id, trimmed, type, cents, categoryId, accountName, note, frequency, dayOfPeriod, editingRule?.active ?: true)
                    state.hide()
                }
            }
        },
    ) {
        RecurringRuleFields(
            type = type,
            onTypeChange = { next ->
                if (type != next) {
                    type = next
                    categoryId = LedgerCatalog.categoriesFor(next, customCategories).first().id
                }
            },
            title = title, onTitleChange = { if (it.length <= 40) { title = it; errorMsg = null } },
            amountText = amountText, onAmountChange = { if (it.length <= 12 && it.all { c -> c.isDigit() || c == '.' }) { amountText = it; errorMsg = null } },
            note = note, onNoteChange = { if (it.length <= 120) note = it },
            frequency = frequency,
            onFrequencyChange = { next ->
                frequency = next
                dayOfPeriod = if (next == RecurringFrequency.WEEKLY) dayOfPeriod.coerceIn(1, 7) else dayOfPeriod.coerceIn(1, 31)
            },
            dayOfPeriod = dayOfPeriod, onDayChange = { dayOfPeriod = it },
            categories = categories, categoryId = categoryId, onCategoryChange = { categoryId = it },
            accountNames = accountNames, accountName = accountName, onAccountChange = { accountName = it },
        )
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingRule != null && onDelete != null,
        title = "删除「${editingRule?.title.orEmpty()}」？",
        body = "删除后不再提醒入账，已入账的历史账单会保留。",
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            showDeleteConfirm = false
            editingRule?.let { onDelete?.invoke(it.id) }
            state.hide()
        },
        onDismiss = { showDeleteConfirm = false },
    )
}

@Composable
private fun RecurringRuleFields(
    type: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
    title: String,
    onTitleChange: (String) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    note: String,
    onNoteChange: (String) -> Unit,
    frequency: RecurringFrequency,
    onFrequencyChange: (RecurringFrequency) -> Unit,
    dayOfPeriod: Int,
    onDayChange: (Int) -> Unit,
    categories: List<LedgerCategory>,
    categoryId: String,
    onCategoryChange: (String) -> Unit,
    accountNames: List<String>,
    accountName: String,
    onAccountChange: (String) -> Unit,
) {
    val typeLabels = remember { persistentListOf("支出", "收入") }
    val freqLabels = remember { RecurringFrequency.entries.map { it.label }.toImmutableList() }
    val catRowState = rememberLazyListState()

    MochiSegmentedControl(
        selectedIndex = if (type == TransactionType.EXPENSE) 0 else 1,
        onSelect = { onTypeChange(if (it == 0) TransactionType.EXPENSE else TransactionType.INCOME) },
        items = typeLabels,
        modifier = Modifier.fillMaxWidth(),
    )
    MochiListSection(header = "账单内容") {
        MochiListTextFieldRow(
            value = title,
            onValueChange = onTitleChange,
            label = "名称",
            placeholder = "如：房租、会员、工资",
            modifier = Modifier.testTag("recurring_title_input"),
        )
        MochiListTextFieldRow(
            value = amountText,
            onValueChange = onAmountChange,
            label = "固定金额",
            placeholder = "0.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("recurring_amount_input"),
        )
        MochiListTextFieldRow(
            value = note,
            onValueChange = onNoteChange,
            label = "备注",
            placeholder = "选填，入账时写入账单",
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MochiListSectionHeader(text = "入账周期")
        MochiSegmentedControl(
            selectedIndex = RecurringFrequency.entries.indexOf(frequency).coerceAtLeast(0),
            onSelect = { onFrequencyChange(RecurringFrequency.entries[it]) },
            items = freqLabels,
            modifier = Modifier.fillMaxWidth(),
        )
        MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
            if (frequency == RecurringFrequency.WEEKLY) {
                listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日").forEachIndexed { idx, lbl ->
                    MochiChip(label = lbl, selected = dayOfPeriod == idx + 1, onClick = { onDayChange(idx + 1) })
                }
            } else {
                (listOf(1, 5, 10, 15, 20, 25, 28) + dayOfPeriod).distinct().sorted().forEach { d ->
                    MochiChip(label = "$d 日", selected = dayOfPeriod == d, onClick = { onDayChange(d) })
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MochiListSectionHeader(text = stringResource(R.string.sheet_category_label))
        LazyRow(
            state = catRowState,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(catRowState, extent = 16.dp, vertical = false),
        ) {
            items(categories, key = { it.id }) { cat ->
                LedgerIconTile(
                    iconName = cat.iconName,
                    label = cat.name,
                    selected = categoryId == cat.id,
                    onClick = { onCategoryChange(cat.id) },
                    modifier = Modifier.width(72.dp),
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MochiListSectionHeader(text = stringResource(R.string.sheet_account_label))
        MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
            accountNames.forEach { acc ->
                MochiChip(label = acc, selected = accountName == acc, onClick = { onAccountChange(acc) })
            }
        }
    }
}
