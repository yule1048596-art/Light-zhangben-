package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountEditorDialog(
    editingAccount: AccountSummary?,
    onDismiss: () -> Unit,
    onSave: (
        existingDocId: String?,
        name: String,
        accountType: AccountType,
        initialBalanceCents: Long,
        colorHex: String,
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    var name by remember(editingAccount) { mutableStateOf(editingAccount?.name ?: "") }
    var accountType by remember(editingAccount) {
        mutableStateOf(editingAccount?.accountType ?: AccountType.EWALLET)
    }
    var balanceInput by remember(editingAccount) {
        mutableStateOf(
            if (editingAccount != null) {
                LedgerFormatters.formatCompactYuan(editingAccount.initialBalanceCents).replace(",", "")
            } else {
                "0"
            }
        )
    }
    var colorHex by remember(editingAccount) {
        mutableStateOf(editingAccount?.colorHex ?: LedgerCatalog.customColorHexPalette.first())
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val isDefaultBuiltIn = editingAccount?.docId?.startsWith("default_") == true

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (editingAccount == null) stringResource(R.string.accounts_dialog_add)
                else stringResource(R.string.accounts_dialog_edit),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 30) { name = it; errorMsg = null } },
                    label = { Text(stringResource(R.string.accounts_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input"),
                )

                OutlinedTextField(
                    value = balanceInput,
                    onValueChange = { raw ->
                        if (raw.length <= 12 && raw.all { it.isDigit() || it == '.' || it == '-' }) {
                            balanceInput = raw
                            errorMsg = null
                        }
                    },
                    label = { Text(stringResource(R.string.accounts_initial_balance_label)) },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_balance_input"),
                )

                Text(
                    text = stringResource(R.string.accounts_type_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = accountType == t,
                            onClick = { accountType = t },
                            label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.custom_cat_pick_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LedgerCatalog.customColorHexPalette.forEach { hex ->
                        val color = LedgerCatalog.parseColorHex(hex)
                        val selected = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val cents = LedgerFormatters.parseYuanToCents(
                        balanceInput.ifBlank { "0" },
                        allowNegative = true,
                        allowZero = true,
                    )
                    when {
                        trimmed.isEmpty() -> errorMsg = "请输入账户名称"
                        cents == null -> errorMsg = "请输入有效的余额数字"
                        else -> onSave(editingAccount?.docId, trimmed, accountType, cents, colorHex)
                    }
                },
                modifier = Modifier.testTag("account_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            if (editingAccount != null && editingAccount.persisted && !isDefaultBuiltIn && onDelete != null) {
                TextButton(
                    onClick = { onDelete(editingAccount.docId) },
                    modifier = Modifier.testTag("account_delete_button"),
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringRuleDialog(
    editingRule: RecurringRuleRecord?,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        accountName: String,
        note: String,
        frequency: RecurringFrequency,
        dayOfPeriod: Int,
        active: Boolean,
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    var title by remember(editingRule) { mutableStateOf(editingRule?.title ?: "") }
    var type by remember(editingRule) {
        mutableStateOf(
            editingRule?.resolvedType()?.takeIf { it != TransactionType.TRANSFER } ?: TransactionType.EXPENSE
        )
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
        mutableStateOf(
            editingRule?.takeIf { it.resolvedType() == type }?.categoryId
                ?: categories.first().id
        )
    }
    var accountName by remember(editingRule) {
        mutableStateOf(editingRule?.accountName ?: accountNames.firstOrNull() ?: "银行卡")
    }
    var frequency by remember(editingRule) {
        mutableStateOf(editingRule?.resolvedFrequency() ?: RecurringFrequency.MONTHLY)
    }
    var dayOfPeriod by remember(editingRule) {
        mutableIntStateOf(editingRule?.dayOfPeriod?.toInt() ?: 1)
    }
    var note by remember(editingRule) { mutableStateOf(editingRule?.note ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (editingRule == null) stringResource(R.string.recurring_dialog_add)
                else stringResource(R.string.recurring_dialog_edit),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                if (type != t) {
                                    type = t
                                    categoryId = LedgerCatalog.categoriesFor(t, customCategories).first().id
                                }
                            },
                            label = { Text(t.label) },
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 40) { title = it; errorMsg = null } },
                    label = { Text(stringResource(R.string.recurring_title_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_title_input"),
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        if (raw.length <= 10 && raw.all { it.isDigit() || it == '.' }) {
                            amountText = raw
                            errorMsg = null
                        }
                    },
                    label = { Text(stringResource(R.string.recurring_amount_label)) },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurring_amount_input"),
                )

                // Frequency & Day
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecurringFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = {
                                frequency = freq
                                dayOfPeriod = if (freq == RecurringFrequency.WEEKLY) dayOfPeriod.coerceIn(1, 7)
                                else dayOfPeriod.coerceIn(1, 31)
                            },
                            label = { Text(freq.label) },
                        )
                    }
                }

                if (frequency == RecurringFrequency.WEEKLY) {
                    val weekLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items((1..7).toList()) { d ->
                            FilterChip(
                                selected = dayOfPeriod == d,
                                onClick = { dayOfPeriod = d },
                                label = { Text(weekLabels[d - 1], style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                } else {
                    val commonDays = listOf(1, 5, 10, 15, 20, 25, 28)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(commonDays) { d ->
                            FilterChip(
                                selected = dayOfPeriod == d,
                                onClick = { dayOfPeriod = d },
                                label = { Text("${d}日", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.sheet_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id },
                            label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.sheet_account_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(accountNames) { acc ->
                        FilterChip(
                            selected = accountName == acc,
                            onClick = { accountName = acc },
                            label = { Text(acc, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 120) note = it },
                    label = { Text("备注（选填）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = title.trim()
                    val cents = LedgerFormatters.parseYuanToCents(amountText)
                    when {
                        trimmed.isEmpty() -> errorMsg = "请输入账单名称"
                        cents == null -> errorMsg = "请输入大于 0 的有效金额"
                        else -> onSave(
                            editingRule?.id,
                            trimmed,
                            type,
                            cents,
                            categoryId,
                            accountName,
                            note,
                            frequency,
                            dayOfPeriod,
                            editingRule?.active ?: true,
                        )
                    }
                },
                modifier = Modifier.testTag("recurring_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            if (editingRule != null && onDelete != null) {
                TextButton(
                    onClick = { onDelete(editingRule.id) },
                    modifier = Modifier.testTag("recurring_delete_button"),
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
