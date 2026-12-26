package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.content.MochiRoomAxis
import ui.feice.mochi.effect.content.MochiRoomVisibility
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.picker.MochiDate
import ui.feice.mochi.picker.MochiDateField
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

@Composable
fun AddTransactionSheet(
    state: MochiSheetState,
    editingRecord: TransactionRecord?,
    initialType: TransactionType = TransactionType.EXPENSE,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    defaultAccountName: String? = null,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, TransactionType, Long, String, String, String, Long, String?) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val resolvedAccounts = accountNames.ifEmpty { LedgerCatalog.accounts }

    var selectedType by remember(editingRecord, initialType) {
        mutableStateOf(editingRecord?.resolvedType() ?: initialType)
    }
    var selectedCategoryId by remember(editingRecord, initialType) {
        val startType = editingRecord?.resolvedType() ?: initialType
        mutableStateOf(editingRecord?.categoryId ?: LedgerCatalog.categoriesFor(startType, customCategories).first().id)
    }
    var selectedAccount by remember(editingRecord, defaultAccountName) {
        val preferred = defaultAccountName?.takeIf { it in resolvedAccounts }
        mutableStateOf(editingRecord?.accountName ?: preferred ?: resolvedAccounts.first())
    }
    var selectedToAccount by remember(editingRecord) {
        mutableStateOf(
            editingRecord?.toAccountName
                ?: resolvedAccounts.firstOrNull { it != selectedAccount }
                ?: resolvedAccounts.last()
        )
    }
    var noteText by remember(editingRecord) { mutableStateOf(editingRecord?.note ?: "") }
    var occurredAtMillis by remember(editingRecord) { mutableLongStateOf(editingRecord?.occurredAtMillis ?: System.currentTimeMillis()) }
    var expression by remember(editingRecord) {
        mutableStateOf(
            if (editingRecord != null && editingRecord.amountCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingRecord.amountCents).replace(",", "")
            } else ""
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val categories = LedgerCatalog.categoriesFor(selectedType, customCategories)
    val typeLabels = remember { persistentListOf("支出", "收入", "转账") }
    val accentColor by animateColorAsState(
        targetValue = when (selectedType) {
            TransactionType.EXPENSE -> semantic.expense
            TransactionType.INCOME -> semantic.income
            TransactionType.TRANSFER -> semantic.transfer
        },
        label = "add_sheet_accent",
    )
    val currentDate = remember(occurredAtMillis) { millisToMochiDate(occurredAtMillis) }

    MochiSheet(state = state, onDismiss = onDismiss) {
        MochiSheetHeader(
            title = if (editingRecord == null) stringResource(R.string.sheet_title_add) else stringResource(R.string.sheet_title_edit),
            navigationIcon = {
                MochiBarIconButton(
                    onClick = { state.hide() },
                    modifier = Modifier.testTag("sheet_close_button"),
                ) {
                    MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                }
            },
            actions = if (editingRecord != null && onDelete != null) {
                {
                    MochiBarIconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("sheet_delete_button"),
                    ) {
                        MochiLucideIcon("trash", tint = cs.error, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            } else null,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 6.dp),
        ) {
            MochiSegmentedControl(
                selectedIndex = TransactionType.entries.indexOf(selectedType).coerceAtLeast(0),
                onSelect = { idx ->
                    val next = TransactionType.entries[idx]
                    if (selectedType != next) {
                        selectedType = next
                        selectedCategoryId = LedgerCatalog.categoriesFor(next, customCategories).first().id
                        errorMessage = null
                    }
                },
                items = typeLabels,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    MochiBlurVisibility(visible = errorMessage != null) {
                        if (errorMessage != null) {
                            Text(errorMessage!!, style = MochiTheme.textStyles.footnote, color = cs.error)
                        }
                    }
                    Text(
                        text = "¥${expression.ifEmpty { "0.00" }}",
                        style = MochiTheme.textStyles.displaySmall.tabular(),
                        color = accentColor,
                        maxLines = 1,
                        minFontScale = 0.65f,
                        modifier = Modifier.testTag("sheet_amount_display"),
                    )
                }
                MochiDateField(
                    date = currentDate,
                    onDateChange = { picked -> occurredAtMillis = mergeDateIntoMillis(picked, occurredAtMillis) },
                    modifier = Modifier.testTag("sheet_date_button"),
                )
            }

            if (selectedType == TransactionType.TRANSFER) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiListSectionHeader(text = stringResource(R.string.sheet_from_account), modifier = Modifier.padding(horizontal = 16.dp))
                    MochiChipGroup {
                        resolvedAccounts.forEach { acc ->
                            MochiChip(label = acc, selected = selectedAccount == acc, onClick = { selectedAccount = acc; errorMessage = null })
                        }
                    }
                    MochiListSectionHeader(text = stringResource(R.string.sheet_to_account), modifier = Modifier.padding(horizontal = 16.dp))
                    MochiChipGroup {
                        resolvedAccounts.forEach { acc ->
                            MochiChip(label = acc, selected = selectedToAccount == acc, onClick = { selectedToAccount = acc; errorMessage = null })
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().height(168.dp),
                ) {
                    items(categories, key = { it.id }) { cat ->
                        LedgerIconTile(
                            iconName = cat.iconName,
                            label = cat.name,
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            testTag = "category_${cat.id}",
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                MochiChipGroup {
                    resolvedAccounts.forEach { acc ->
                        MochiChip(label = acc, selected = selectedAccount == acc, onClick = { selectedAccount = acc })
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            MochiTextField(
                value = noteText,
                onValueChange = { if (it.length <= 120) noteText = it },
                placeholder = stringResource(R.string.sheet_note_placeholder),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); keyboardController?.hide() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("sheet_note_input"),
            )
            Spacer(modifier = Modifier.height(12.dp))
            val hasOperator = expression.contains("+") || expression.drop(1).contains("-")
            MochiRoomVisibility(visible = !imeVisible, axis = MochiRoomAxis.Vertical) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KeypadRow(
                        keys = listOf("7", "8", "9"),
                        actionLabel = "退格",
                        isBackspace = true,
                        onKey = { errorMessage = null; expression = appendExpressionKey(expression, it) },
                        onAction = { errorMessage = null; if (expression.isNotEmpty()) expression = expression.dropLast(1) },
                    )
                    KeypadRow(
                        keys = listOf("4", "5", "6"),
                        actionLabel = "+",
                        onKey = { errorMessage = null; expression = appendExpressionKey(expression, it) },
                        onAction = { errorMessage = null; expression = appendOperator(expression, '+') },
                    )
                    KeypadRow(
                        keys = listOf("1", "2", "3"),
                        actionLabel = "-",
                        onKey = { errorMessage = null; expression = appendExpressionKey(expression, it) },
                        onAction = { errorMessage = null; expression = appendOperator(expression, '-') },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KeypadKey(label = ".", modifier = Modifier.weight(1f)) {
                            errorMessage = null; expression = appendDecimal(expression)
                        }
                        KeypadKey(label = "0", modifier = Modifier.weight(1f)) {
                            errorMessage = null; expression = appendExpressionKey(expression, "0")
                        }
                        KeypadKey(label = "清零", isUtility = true, modifier = Modifier.weight(1f)) {
                            errorMessage = null; expression = ""
                        }
                        KeypadSaveKey(
                            hasOperator = hasOperator,
                            isSaving = isSaving,
                            modifier = Modifier.weight(1f).testTag("sheet_save_button"),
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
                                        else -> {
                                            onSave(
                                                editingRecord?.id,
                                                selectedType,
                                                evaluated,
                                                if (selectedType == TransactionType.TRANSFER) "transfer" else selectedCategoryId,
                                                noteText,
                                                selectedAccount,
                                                occurredAtMillis,
                                                if (selectedType == TransactionType.TRANSFER) selectedToAccount else null,
                                            )
                                            state.hide()
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingRecord != null && onDelete != null,
        title = stringResource(R.string.sheet_delete_confirm_title),
        body = stringResource(R.string.sheet_delete_confirm_body),
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            showDeleteConfirm = false
            editingRecord?.let { onDelete?.invoke(it.id) }
            state.hide()
        },
        onDismiss = { showDeleteConfirm = false },
    )
}

@Composable
private fun KeypadRow(
    keys: List<String>,
    actionLabel: String,
    isBackspace: Boolean = false,
    onKey: (String) -> Unit,
    onAction: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { key -> KeypadKey(label = key, modifier = Modifier.weight(1f)) { onKey(key) } }
        KeypadKey(label = actionLabel, isUtility = true, isBackspace = isBackspace, modifier = Modifier.weight(1f), onClick = onAction)
    }
}

@Composable
private fun KeypadKey(
    label: String,
    modifier: Modifier = Modifier,
    isUtility: Boolean = false,
    isBackspace: Boolean = false,
    onClick: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val shape = MochiRoundedRectangle(14.dp)
    val glow = rememberMochiGlowState()
    val container = if (isUtility) MochiDefaults.fill() else MochiDefaults.groupedContainer()

    Box(
        modifier = modifier
            .height(50.dp)
            .mochiPressDeform()
            .background(container, shape)
            .mochiPressGlow(glow, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isBackspace) {
            MochiLucideIcon("delete", tint = cs.onSurface, size = 20.dp, contentDescription = label)
        } else {
            Text(
                text = label,
                style = if (isUtility) MochiTheme.textStyles.body.emphasized() else MochiTheme.textStyles.titleMedium.tabular(),
                color = cs.onSurface,
            )
        }
    }
}

@Composable
private fun KeypadSaveKey(
    hasOperator: Boolean,
    isSaving: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val shape = MochiRoundedRectangle(14.dp)
    val glow = rememberMochiGlowState()
    Box(
        modifier = modifier
            .height(50.dp)
            .mochiPressDeform()
            .background(cs.primary, shape)
            .mochiPressGlow(glow, shape)
            .clickable(
                enabled = !isSaving,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSaving) {
            MochiActivityIndicator(size = 20.dp, color = cs.onPrimary)
        } else {
            MochiBlurText(
                text = if (hasOperator) "=" else stringResource(R.string.action_save),
                style = MochiTheme.textStyles.body.emphasized(),
                color = cs.onPrimary,
            )
        }
    }
}

private fun millisToMochiDate(millis: Long): MochiDate {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return MochiDate(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

private fun mergeDateIntoMillis(date: MochiDate, baseMillis: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = baseMillis }
    cal.set(Calendar.YEAR, date.year)
    cal.set(Calendar.MONTH, date.month - 1)
    cal.set(Calendar.DAY_OF_MONTH, date.day)
    return cal.timeInMillis
}

private fun appendExpressionKey(expr: String, digit: String): String {
    if (expr.length >= 16) return expr
    val lastTerm = expr.split('+', '-').lastOrNull().orEmpty()
    val dotIndex = lastTerm.indexOf('.')
    if (dotIndex >= 0 && lastTerm.length - dotIndex - 1 >= 2) return expr
    if (lastTerm == "0") return expr.dropLast(1) + digit
    return expr + digit
}

private fun appendDecimal(expr: String): String {
    val lastTerm = expr.split('+', '-').lastOrNull().orEmpty()
    if (lastTerm.contains('.')) return expr
    return if (lastTerm.isEmpty()) "${expr}0." else "$expr."
}

private fun appendOperator(expr: String, op: Char): String {
    if (expr.isEmpty()) return expr
    if (expr.last() == '+' || expr.last() == '-' || expr.last() == '.') return expr.dropLast(1) + op
    return expr + op
}

private fun evaluateExpressionToCents(expr: String): Long? {
    val cleaned = expr.trim().trimEnd('+', '-', '.')
    if (cleaned.isEmpty()) return null
    return try {
        var total = BigDecimal.ZERO
        var sign = 1
        val token = StringBuilder()
        fun flush() {
            if (token.isNotEmpty()) {
                val value = BigDecimal(token.toString())
                total = if (sign > 0) total.add(value) else total.subtract(value)
                token.clear()
            }
        }
        cleaned.forEachIndexed { idx, ch ->
            if ((ch == '+' || ch == '-') && idx > 0) {
                flush()
                sign = if (ch == '+') 1 else -1
            } else {
                token.append(ch)
            }
        }
        flush()
        val cents = total.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        if (cents in 1L..100_000_000_000L) cents else null
    } catch (_: Exception) {
        null
    }
}
