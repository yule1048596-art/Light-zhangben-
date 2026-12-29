package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.LedgerFormatters
import com.example.ui.AccountSummary
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader

@Composable
fun AccountEditorDialog(
    state: MochiSheetState,
    editingAccount: AccountSummary?,
    onDismiss: () -> Unit,
    onSave: (String?, String, AccountType, Long, String, () -> Unit) -> Unit,
    onDelete: ((String, () -> Unit) -> Unit)? = null,
) {
    var name by remember(editingAccount) { mutableStateOf(editingAccount?.name ?: "") }
    var accountType by remember(editingAccount) { mutableStateOf(editingAccount?.accountType ?: AccountType.EWALLET) }
    var balanceInput by remember(editingAccount) {
        mutableStateOf(
            if (editingAccount != null && editingAccount.currentBalanceCents != 0L) {
                LedgerFormatters.formatCompactYuan(editingAccount.currentBalanceCents).replace(",", "")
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
                    onSave(editingAccount?.docId, trimmed, accountType, cents, colorHex) { state.hide() }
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
                label = "当前余额",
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
            editingAccount?.let { acc -> onDelete?.invoke(acc.docId) { state.hide() } }
        },
        onDismiss = { showDeleteConfirm = false },
    )
}
