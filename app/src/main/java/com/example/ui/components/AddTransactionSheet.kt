package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedgerAmountDisplay
import com.example.ui.theme.LocalLedgerColors
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionSheet(
    editingRecord: TransactionRecord?,
    initialType: TransactionType = TransactionType.EXPENSE,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String?,
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semanticColors = LocalLedgerColors.current
    val resolvedAccounts = accountNames.ifEmpty { LedgerCatalog.accounts }

    var selectedType by remember(editingRecord, initialType) {
        mutableStateOf(editingRecord?.resolvedType() ?: initialType)
    }
    var selectedCategoryId by remember(editingRecord, initialType) {
        val startType = editingRecord?.resolvedType() ?: initialType
        mutableStateOf(
            editingRecord?.categoryId
                ?: LedgerCatalog.categoriesFor(startType, customCategories).first().id
        )
    }
    var selectedAccount by remember(editingRecord) {
        mutableStateOf(editingRecord?.accountName ?: resolvedAccounts.first())
    }
    var selectedToAccount by remember(editingRecord) {
        mutableStateOf(
            editingRecord?.toAccountName
                ?: resolvedAccounts.firstOrNull { it != selectedAccount }
                ?: resolvedAccounts.last()
        )
    }
    var noteText by remember(editingRecord) {
        mutableStateOf(editingRecord?.note ?: "")
    }
    var occurredAtMillis by remember(editingRecord) {
        mutableLongStateOf(editingRecord?.occurredAtMillis ?: System.currentTimeMillis())
    }
    var expression by remember(editingRecord) {
        mutableStateOf(
            if (editingRecord != null && editingRecord.amountCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingRecord.amountCents).replace(",", "")
            } else {
                ""
            }
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(onBack = onDismiss)

    val categories = LedgerCatalog.categoriesFor(selectedType, customCategories)
    val accentColor by animateColorAsState(
        targetValue = when (selectedType) {
            TransactionType.EXPENSE -> semanticColors.expense
            TransactionType.INCOME -> semanticColors.income
            TransactionType.TRANSFER -> semanticColors.transfer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sheet_accent",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 2.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(semanticColors.cardBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 6.dp),
        ) {
            // Top bar: Close, Expense/Income/Transfer Toggle, Delete
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sheet_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, semanticColors.cardBorder),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        TransactionType.entries.forEach { type ->
                            val isSelected = selectedType == type
                            val pillBg by animateColorAsState(
                                targetValue = when {
                                    !isSelected -> Color.Transparent
                                    type == TransactionType.EXPENSE -> semanticColors.expense
                                    type == TransactionType.INCOME -> semanticColors.income
                                    else -> semanticColors.transfer
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "type_pill_bg",
                            )
                            val pillFg = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(pillBg)
                                    .clickable {
                                        if (selectedType != type) {
                                            selectedType = type
                                            selectedCategoryId = LedgerCatalog.categoriesFor(type, customCategories).first().id
                                            errorMessage = null
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                                    .testTag("type_toggle_${type.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = pillFg,
                                )
                            }
                        }
                    }
                }

                if (editingRecord != null && onDelete != null) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("sheet_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            // Sculptural Amount Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = errorMessage
                            ?: if (editingRecord == null) stringResource(R.string.sheet_title_add)
                            else stringResource(R.string.sheet_title_edit),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    SplitAmountText(
                        formattedAmount = "¥${expression.ifEmpty { "0.00" }}",
                        style = LedgerAmountDisplay,
                        color = accentColor,
                        modifier = Modifier.testTag("sheet_amount_display"),
                    )
                }

                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, semanticColors.cardBorder),
                    modifier = Modifier.testTag("sheet_date_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = LedgerDateUtils.formatChipDate(occurredAtMillis),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = semanticColors.cardBorder,
            )

            if (selectedType == TransactionType.TRANSFER) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sheet_from_account),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(resolvedAccounts) { account ->
                            FilterChip(
                                selected = selectedAccount == account,
                                onClick = {
                                    selectedAccount = account
                                    errorMessage = null
                                },
                                label = { Text(account, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.sheet_to_account),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(resolvedAccounts) { account ->
                            FilterChip(
                                selected = selectedToAccount == account,
                                onClick = {
                                    selectedToAccount = account
                                    errorMessage = null
                                },
                                label = { Text(account, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                }
            } else {
                // Squircle Category 4-column grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(166.dp),
                ) {
                    items(categories, key = { it.id }) { category ->
                        val isSelected = selectedCategoryId == category.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedCategoryId = category.id }
                                .padding(vertical = 4.dp)
                                .testTag("category_${category.id}"),
                        ) {
                            SquircleIconBadge(
                                icon = category.icon,
                                tint = category.color,
                                contentDescription = category.name,
                                size = 44.dp,
                                iconSize = 21.dp,
                                cornerRadius = 15.dp,
                                filled = isSelected,
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Payment Account horizontal chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(resolvedAccounts) { account ->
                        val selected = selectedAccount == account
                        Surface(
                            onClick = { selectedAccount = account },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else semanticColors.cardBorder,
                            ),
                        ) {
                            Text(
                                text = account,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 120) noteText = it },
                placeholder = {
                    Text(
                        stringResource(R.string.sheet_note_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = semanticColors.cardBorder,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .testTag("sheet_note_input"),
            )

            Spacer(modifier = Modifier.height(12.dp))

            val hasOperator = expression.contains("+") || expression.drop(1).contains("-")

            // Tactile Warm Linen Keypad Tray
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .border(
                        width = 1.dp,
                        color = semanticColors.cardBorder.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                KeypadRow(
                    keys = listOf("7", "8", "9"),
                    actionLabel = "⌫",
                    isActionIcon = true,
                    onKey = { key ->
                        errorMessage = null
                        expression = appendExpressionKey(expression, key)
                    },
                    onAction = {
                        errorMessage = null
                        if (expression.isNotEmpty()) expression = expression.dropLast(1)
                    },
                )
                KeypadRow(
                    keys = listOf("4", "5", "6"),
                    actionLabel = "+",
                    onKey = { key ->
                        errorMessage = null
                        expression = appendExpressionKey(expression, key)
                    },
                    onAction = {
                        errorMessage = null
                        expression = appendOperator(expression, '+')
                    },
                )
                KeypadRow(
                    keys = listOf("1", "2", "3"),
                    actionLabel = "-",
                    onKey = { key ->
                        errorMessage = null
                        expression = appendExpressionKey(expression, key)
                    },
                    onAction = {
                        errorMessage = null
                        expression = appendOperator(expression, '-')
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    KeypadButton(
                        label = ".",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            errorMessage = null
                            expression = appendDecimal(expression)
                        },
                    )
                    KeypadButton(
                        label = "0",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            errorMessage = null
                            expression = appendExpressionKey(expression, "0")
                        },
                    )
                    KeypadButton(
                        label = "清零",
                        isUtility = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            errorMessage = null
                            expression = ""
                        },
                    )
                    Button(
                        onClick = {
                            val evaluated = evaluateExpressionToCents(expression)
                            if (hasOperator) {
                                if (evaluated != null) {
                                    expression = LedgerFormatters.formatCompactYuan(evaluated).replace(",", "")
                                    errorMessage = null
                                } else {
                                    errorMessage = "请输入大于 0 的有效金额"
                                }
                            } else {
                                when {
                                    evaluated == null -> errorMessage = "请输入大于 0 的有效金额"
                                    selectedType == TransactionType.TRANSFER && selectedAccount == selectedToAccount -> {
                                        errorMessage = "转出与转入账户不能相同"
                                    }
                                    else -> onSave(
                                        editingRecord?.id,
                                        selectedType,
                                        evaluated,
                                        if (selectedType == TransactionType.TRANSFER) "transfer" else selectedCategoryId,
                                        noteText,
                                        selectedAccount,
                                        occurredAtMillis,
                                        if (selectedType == TransactionType.TRANSFER) selectedToAccount else null,
                                    )
                                }
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("sheet_save_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else if (hasOperator) {
                            Text(
                                text = "=",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFamily,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.action_save),
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_save),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = occurredAtMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            val pickedCal = Calendar.getInstance().apply { timeInMillis = pickedUtc }
                            val currentCal = Calendar.getInstance().apply { timeInMillis = occurredAtMillis }
                            currentCal.set(
                                pickedCal.get(Calendar.YEAR),
                                pickedCal.get(Calendar.MONTH),
                                pickedCal.get(Calendar.DAY_OF_MONTH),
                            )
                            occurredAtMillis = currentCal.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && editingRecord != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.sheet_delete_confirm_title)) },
            text = { Text(stringResource(R.string.sheet_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingRecord.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun KeypadRow(
    keys: List<String>,
    actionLabel: String,
    isActionIcon: Boolean = false,
    onKey: (String) -> Unit,
    onAction: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        keys.forEach { key ->
            KeypadButton(
                label = key,
                modifier = Modifier.weight(1f),
                onClick = { onKey(key) },
            )
        }
        Surface(
            onClick = onAction,
            shape = RoundedCornerShape(15.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, semanticColors.cardBorder),
            modifier = Modifier
                .weight(1f)
                .height(50.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isActionIcon) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = actionLabel,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    isUtility: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(15.dp),
        color = if (isUtility) MaterialTheme.colorScheme.surfaceContainerLow
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.cardBorder),
        shadowElevation = if (semanticColors.isDark) 0.dp else 1.dp,
        modifier = modifier
            .height(50.dp)
            .testTag("keypad_$label"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = if (isUtility) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                fontFamily = if (isUtility) null else JetBrainsMonoFamily,
                fontWeight = if (isUtility) FontWeight.SemiBold else FontWeight.Bold,
                color = if (isUtility) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun appendExpressionKey(current: String, digit: String): String {
    if (current.length >= 16) return current
    val lastTerm = current.substringAfterLast('+').substringAfterLast('-')
    if (lastTerm.contains('.')) {
        val decimals = lastTerm.substringAfter('.')
        if (decimals.length >= 2) return current
    }
    if (lastTerm == "0" && digit == "0") return current
    return current + digit
}

private fun appendDecimal(current: String): String {
    if (current.length >= 15) return current
    val lastTerm = current.substringAfterLast('+').substringAfterLast('-')
    if (lastTerm.contains('.')) return current
    return if (lastTerm.isEmpty()) "${current}0." else "$current."
}

private fun appendOperator(current: String, op: Char): String {
    if (current.isEmpty()) return current
    val last = current.last()
    if (last == '+' || last == '-' || last == '.') {
        return current.dropLast(1) + op
    }
    val evaluated = evaluateExpressionToCents(current)
    return if (evaluated != null) {
        LedgerFormatters.formatCompactYuan(evaluated).replace(",", "") + op
    } else {
        current + op
    }
}

private fun evaluateExpressionToCents(expr: String): Long? {
    val cleaned = expr.trim().trimEnd('+', '-', '.')
    if (cleaned.isEmpty()) return null
    return try {
        var total = BigDecimal.ZERO
        var sign = 1
        var token = StringBuilder()

        fun flushToken() {
            if (token.isNotEmpty()) {
                val value = BigDecimal(token.toString())
                total = if (sign >= 0) total.add(value) else total.subtract(value)
                token = StringBuilder()
            }
        }

        for (i in cleaned.indices) {
            val ch = cleaned[i]
            if (ch == '+' || (ch == '-' && i > 0)) {
                flushToken()
                sign = if (ch == '+') 1 else -1
            } else {
                token.append(ch)
            }
        }
        flushToken()

        val cents = total.multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        if (cents in 1L..100_000_000_000L) cents else null
    } catch (_: Exception) {
        null
    }
}
