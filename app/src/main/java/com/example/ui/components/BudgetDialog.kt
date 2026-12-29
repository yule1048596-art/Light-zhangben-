package com.example.ui.components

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
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.list.MochiListSection

@Composable
fun BudgetDialog(
    state: MochiSheetState,
    yearMonth: String,
    currentLimitCents: Long?,
    onDismiss: () -> Unit,
    onSave: (Long, () -> Unit) -> Unit,
    onClear: (() -> Unit) -> Unit,
) {
    var inputText by remember(currentLimitCents) {
        mutableStateOf(
            if (currentLimitCents != null && currentLimitCents > 0L) {
                LedgerFormatters.formatCompactYuan(currentLimitCents).replace(",", "")
            } else ""
        )
    }
    var showError by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val presets = remember { listOf(2000L, 3000L, 5000L, 8000L) }
    val hasBudget = currentLimitCents != null && currentLimitCents > 0L

    LedgerFormSheet(
        state = state,
        title = stringResource(R.string.budget_dialog_title, LedgerDateUtils.formatChineseYearMonth(yearMonth)),
        onDismiss = onDismiss,
        primaryLabel = stringResource(R.string.action_save),
        primaryTestTag = "budget_save_button",
        errorMessage = if (showError) stringResource(R.string.error_invalid_amount) else null,
        deleteLabel = if (hasBudget) stringResource(R.string.budget_clear) else null,
        onDelete = if (hasBudget) ({ showClearConfirm = true }) else null,
        deleteTestTag = "budget_clear_button",
        onPrimary = {
            val cents = LedgerFormatters.parseYuanToCents(inputText)
            if (cents != null) {
                onSave(cents) { state.hide() }
            } else {
                showError = true
            }
        },
    ) {
        MochiListSection(header = stringResource(R.string.budget_input_label)) {
            MochiListTextFieldRow(
                value = inputText,
                onValueChange = { raw ->
                    if (raw.length <= 12 && raw.all { it.isDigit() || it == '.' }) {
                        inputText = raw
                        showError = false
                    }
                },
                label = "金额",
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("budget_amount_input"),
            )
        }
        MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
            presets.forEach { yuan ->
                MochiChip(
                    label = "¥$yuan",
                    selected = inputText == yuan.toString(),
                    onClick = { inputText = yuan.toString(); showError = false },
                )
            }
        }
    }

    LedgerConfirmDialog(
        visible = showClearConfirm,
        title = "清除本月预算？",
        body = "清除后本月不再显示预算进度，已记录的账单不受影响。",
        confirmLabel = stringResource(R.string.budget_clear),
        onConfirm = {
            showClearConfirm = false
            onClear { state.hide() }
        },
        onDismiss = { showClearConfirm = false },
    )
}
