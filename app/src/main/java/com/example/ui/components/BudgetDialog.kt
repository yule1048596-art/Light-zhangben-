package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetDialog(
    yearMonth: String,
    currentLimitCents: Long?,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
    onClear: () -> Unit,
) {
    var inputText by remember(currentLimitCents) {
        mutableStateOf(
            if (currentLimitCents != null && currentLimitCents > 0L) {
                LedgerFormatters.formatCompactYuan(currentLimitCents).replace(",", "")
            } else {
                ""
            }
        )
    }
    var showError by remember { mutableStateOf(false) }

    val presets = listOf(2000L, 3000L, 5000L, 8000L)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    R.string.budget_dialog_title,
                    LedgerDateUtils.formatChineseYearMonth(yearMonth)
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        if (raw.length <= 10 && raw.all { it.isDigit() || it == '.' }) {
                            inputText = raw
                            showError = false
                        }
                    },
                    label = { Text(stringResource(R.string.budget_input_label)) },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.error_invalid_amount)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budget_amount_input"),
                )

                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { yuan ->
                        val selected = inputText == yuan.toString()
                        FilterChip(
                            selected = selected,
                            onClick = {
                                inputText = yuan.toString()
                                showError = false
                            },
                            label = { Text("¥$yuan") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = LedgerFormatters.parseYuanToCents(inputText)
                    if (cents != null) {
                        onSave(cents)
                    } else {
                        showError = true
                    }
                },
                modifier = Modifier.testTag("budget_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            if (currentLimitCents != null) {
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("budget_clear_button"),
                ) {
                    Text(
                        text = stringResource(R.string.budget_clear),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
