package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.AccountSummary
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiRoomAxis
import ui.feice.mochi.effect.content.MochiRoomVisibility
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.picker.MochiDate
import ui.feice.mochi.picker.MochiDateField
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import ui.feice.mochi.theme.prominent
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

private val KeypadKeyShape = MochiRoundedRectangle(14.dp)
private val TransferSlotShape = MochiRoundedRectangle(18.dp)

private enum class TransferSlot { FROM, TO }

@Composable
fun AddTransactionSheet(
    visible: Boolean,
    openSessionId: Int,
    sheetProgress: Animatable<Float, AnimationVector1D> = remember { Animatable(0f, visibilityThreshold = 0.002f) },
    reuseWarmSnapshot: Boolean = false,
    onClosed: () -> Unit = {},
    editingRecord: TransactionRecord?,
    initialType: TransactionType = TransactionType.EXPENSE,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    accountSummaries: List<AccountSummary> = emptyList(),
    defaultAccountName: String? = null,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, TransactionType, Long, String, String, String, Long, String?, () -> Unit) -> Unit,
    onDelete: ((String, () -> Unit) -> Unit)? = null,
    onOpenRefund: (() -> Unit)? = null,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val resolvedAccounts = remember(accountNames) { accountNames.ifEmpty { LedgerCatalog.accounts } }

    var selectedType by remember(openSessionId) {
        mutableStateOf(editingRecord?.resolvedType() ?: initialType)
    }
    val categoryByType = remember(openSessionId) {
        val startType = editingRecord?.resolvedType() ?: initialType
        mutableStateMapOf<TransactionType, String>().apply {
            val expCats = LedgerCatalog.categoriesFor(TransactionType.EXPENSE, customCategories)
            val incCats = LedgerCatalog.categoriesFor(TransactionType.INCOME, customCategories)
            val editCat = editingRecord?.categoryId
            put(
                TransactionType.EXPENSE,
                if (startType == TransactionType.EXPENSE && editCat != null && expCats.any { it.id == editCat }) editCat
                else expCats.first().id,
            )
            put(
                TransactionType.INCOME,
                if (startType == TransactionType.INCOME && editCat != null && incCats.any { it.id == editCat }) editCat
                else incCats.first().id,
            )
        }
    }
    val categories = remember(selectedType, customCategories) {
        LedgerCatalog.categoriesFor(selectedType, customCategories)
    }
    val selectedCategoryId = if (selectedType == TransactionType.TRANSFER) {
        "transfer"
    } else {
        categoryByType[selectedType]?.takeIf { id -> categories.any { it.id == id } } ?: categories.first().id
    }
    val categoryScrollState = rememberScrollState()
    LaunchedEffect(selectedType, openSessionId) { categoryScrollState.scrollTo(0) }

    var selectedAccount by remember(openSessionId) {
        val preferred = defaultAccountName?.takeIf { it in resolvedAccounts }
        val existing = editingRecord?.accountName?.takeIf { it in resolvedAccounts }
        mutableStateOf(existing ?: preferred ?: resolvedAccounts.first())
    }
    var selectedToAccount by remember(openSessionId) {
        val existingTo = editingRecord?.toAccountName?.takeIf { it in resolvedAccounts && it != selectedAccount }
        mutableStateOf(
            existingTo
                ?: resolvedAccounts.firstOrNull { it != selectedAccount }
                ?: resolvedAccounts.last()
        )
    }
    var activeTransferSlot by remember(openSessionId) { mutableStateOf(TransferSlot.FROM) }
    val accountIconByName = remember(accountSummaries) {
        accountSummaries.associate { it.name to it.accountType.iconName }
    }
    val accountBalanceByName = remember(accountSummaries) {
        accountSummaries.associate { it.name to it.currentBalanceCents }
    }
    var noteText by remember(openSessionId) { mutableStateOf(editingRecord?.note ?: "") }
    var occurredAtMillis by remember(openSessionId) { mutableLongStateOf(editingRecord?.occurredAtMillis ?: System.currentTimeMillis()) }
    var expression by remember(openSessionId) {
        mutableStateOf(
            if (editingRecord != null && editingRecord.amountCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingRecord.amountCents).replace(",", "")
            } else ""
        )
    }
    var errorMessage by remember(openSessionId) { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember(openSessionId) { mutableStateOf(false) }

    val typeLabels = remember { persistentListOf("支出", "收入", "转账") }
    val accentColor by key(openSessionId) {
        animateColorAsState(
            targetValue = when (selectedType) {
                TransactionType.EXPENSE -> semantic.expense
                TransactionType.INCOME -> semantic.income
                TransactionType.TRANSFER -> semantic.transfer
            },
            label = "add_sheet_accent",
        )
    }
    val currentDate = remember(occurredAtMillis) { millisToMochiDate(occurredAtMillis) }

    FastLedgerSheet(
        visible = visible,
        title = if (editingRecord == null) stringResource(R.string.sheet_title_add) else stringResource(R.string.sheet_title_edit),
        onDismissRequest = onDismiss,
        progress = sheetProgress,
        reuseWarmSnapshot = reuseWarmSnapshot,
        warmSnapshotKey = listOf(openSessionId, customCategories, defaultAccountName, accountSummaries),
        onClosed = onClosed,
        navigationIcon = {
            MochiBarIconButton(
                onClick = onDismiss,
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .padding(top = 6.dp),
        ) {
            key(openSessionId) {
                MochiSegmentedControl(
                    selectedIndex = TransactionType.entries.indexOf(selectedType).coerceAtLeast(0),
                    onSelect = { idx ->
                        val next = TransactionType.entries[idx]
                        if (selectedType != next) {
                            selectedType = next
                            errorMessage = null
                        }
                    },
                    items = typeLabels,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }

            val activeCategory = remember(selectedCategoryId, selectedType, customCategories) {
                LedgerCatalog.findCategory(selectedCategoryId, selectedType, customCategories)
            }
            val eyebrowText = errorMessage ?: if (selectedType == TransactionType.TRANSFER) {
                "$selectedAccount → $selectedToAccount"
            } else if (editingRecord != null && editingRecord.refundedCents > 0L) {
                "${activeCategory.name}  $selectedAccount，实付 ¥${LedgerFormatters.formatCompactYuan(editingRecord.netAmountCents)}"
            } else {
                "${activeCategory.name}  $selectedAccount"
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    key(openSessionId) {
                        MochiBlurText(
                            text = eyebrowText,
                            style = MochiTheme.textStyles.footnote.emphasized(),
                            color = if (errorMessage != null) cs.error else cs.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "¥${expression.ifEmpty { "0.00" }}",
                        style = MochiTheme.textStyles.displayMedium.prominent().tabular(),
                        color = accentColor,
                        maxLines = 1,
                        minFontScale = 0.58f,
                        modifier = Modifier.testTag("sheet_amount_display"),
                    )
                }
                if (editingRecord != null && editingRecord.resolvedType() == TransactionType.EXPENSE && onOpenRefund != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MochiChip(
                            label = if (editingRecord.refundedCents > 0L) {
                                "已冲抵 ¥${LedgerFormatters.formatCompactYuan(editingRecord.refundedCents)}"
                            } else {
                                "退款 / 报销"
                            },
                            selected = editingRecord.refundedCents > 0L,
                            onClick = onOpenRefund,
                            modifier = Modifier.testTag("sheet_refund_button"),
                        )
                        MochiDateField(
                            date = currentDate,
                            onDateChange = { picked -> occurredAtMillis = mergeDateIntoMillis(picked, occurredAtMillis) },
                            modifier = Modifier.testTag("sheet_date_button"),
                        )
                    }
                } else {
                    MochiDateField(
                        date = currentDate,
                        onDateChange = { picked -> occurredAtMillis = mergeDateIntoMillis(picked, occurredAtMillis) },
                        modifier = Modifier.testTag("sheet_date_button"),
                    )
                }
            }

            if (selectedType == TransactionType.TRANSFER) {
                TransferAccountCard(
                    openSessionId = openSessionId,
                    accounts = resolvedAccounts,
                    fromAccount = selectedAccount,
                    toAccount = selectedToAccount,
                    activeSlot = activeTransferSlot,
                    iconByName = accountIconByName,
                    balanceByName = accountBalanceByName,
                    onSelectSlot = { activeTransferSlot = it },
                    onSwap = {
                        val tmp = selectedAccount
                        selectedAccount = selectedToAccount
                        selectedToAccount = tmp
                        errorMessage = null
                    },
                    onPickAccount = { acc ->
                        if (activeTransferSlot == TransferSlot.FROM) {
                            if (acc == selectedToAccount) {
                                selectedToAccount = selectedAccount
                            }
                            selectedAccount = acc
                        } else {
                            if (acc == selectedAccount) {
                                selectedAccount = selectedToAccount
                            }
                            selectedToAccount = acc
                        }
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp).graphicsLayer { },
                )
            } else {
                val categoryRows = remember(categories) { categories.chunked(4) }
                MochiListCard(
                    animateHeight = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(categoryScrollState)
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        verticalArrangement = if (categories.size <= 8) {
                            Arrangement.spacedBy(18.dp, Alignment.CenterVertically)
                        } else {
                            Arrangement.spacedBy(12.dp)
                        },
                    ) {
                        categoryRows.forEach { rowCats ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rowCats.forEach { cat ->
                                    LedgerIconTile(
                                        iconName = cat.iconName,
                                        label = cat.name,
                                        selected = selectedCategoryId == cat.id,
                                        onClick = { categoryByType[selectedType] = cat.id },
                                        badgeSize = 50.dp,
                                        iconSize = 23.dp,
                                        testTag = "category_${cat.id}",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(4 - rowCats.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            key(openSessionId) {
                MochiListCard(
                    animateHeight = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { },
                ) {
                    if (selectedType != TransactionType.TRANSFER) {
                        MochiChipGroup(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                            resolvedAccounts.forEach { acc ->
                                MochiChip(label = acc, selected = selectedAccount == acc, onClick = { selectedAccount = acc })
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(0.5.dp)
                                .background(cs.outlineVariant),
                        )
                    }
                    MochiListTextFieldRow(
                        value = noteText,
                        onValueChange = { if (it.length <= 120) noteText = it },
                        label = "备注",
                        placeholder = if (selectedType == TransactionType.TRANSFER) "如还信用卡、账户互转" else "如午餐、打车、咖啡",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); keyboardController?.hide() }),
                        modifier = Modifier.testTag("sheet_note_input"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val hasOperator = expression.contains("+") || expression.drop(1).contains("-")
            AddSheetKeypadSection(
                hasOperator = hasOperator,
                isSaving = isSaving,
                onDigit = { errorMessage = null; expression = appendExpressionKey(expression, it) },
                onBackspace = { errorMessage = null; if (expression.isNotEmpty()) expression = expression.dropLast(1) },
                onOperator = { op -> errorMessage = null; expression = appendOperator(expression, op) },
                onDecimal = { errorMessage = null; expression = appendDecimal(expression) },
                onClear = { errorMessage = null; expression = "" },
                onSubmit = {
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
                            editingRecord != null && editingRecord.refundedCents > 0L && selectedType != TransactionType.EXPENSE -> {
                                errorMessage = "该支出已有冲抵记录，请先移除后再切换类型"
                            }
                            editingRecord != null && editingRecord.refundedCents > 0L && evaluated < editingRecord.refundedCents -> {
                                errorMessage = "金额不能小于已冲抵的 ${LedgerFormatters.formatYuan(editingRecord.refundedCents)}"
                            }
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
                                ) { onDismiss() }
                            }
                        }
                    }
                },
            )
        }
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingRecord != null && onDelete != null,
        title = stringResource(R.string.sheet_delete_confirm_title),
        body = stringResource(R.string.sheet_delete_confirm_body),
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            showDeleteConfirm = false
            editingRecord?.let { rec -> onDelete?.invoke(rec.id) { onDismiss() } }
        },
        onDismiss = { showDeleteConfirm = false },
    )
}

@Composable
private fun AddSheetKeypadSection(
    hasOperator: Boolean,
    isSaving: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onOperator: (Char) -> Unit,
    onDecimal: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
) {
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    MochiRoomVisibility(visible = !imeVisible, axis = MochiRoomAxis.Vertical) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { }
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            KeypadRow(keys = listOf("7", "8", "9"), actionLabel = "退格", isBackspace = true, onKey = onDigit, onAction = onBackspace)
            KeypadRow(keys = listOf("4", "5", "6"), actionLabel = "+", onKey = onDigit, onAction = { onOperator('+') })
            KeypadRow(keys = listOf("1", "2", "3"), actionLabel = "-", onKey = onDigit, onAction = { onOperator('-') })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeypadKey(label = ".", modifier = Modifier.weight(1f), onClick = onDecimal)
                KeypadKey(label = "0", modifier = Modifier.weight(1f)) { onDigit("0") }
                KeypadKey(label = "清零", isUtility = true, modifier = Modifier.weight(1f), onClick = onClear)
                KeypadSaveKey(
                    hasOperator = hasOperator,
                    isSaving = isSaving,
                    modifier = Modifier.weight(1f).testTag("sheet_save_button"),
                    onClick = onSubmit,
                )
            }
        }
    }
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
    val container = if (isUtility) MochiDefaults.fill() else MochiDefaults.groupedContainer()

    Box(
        modifier = modifier
            .height(54.dp)
            .mochiPressDeform(scale = 0.94f, follow = 0.dp)
            .background(container, KeypadKeyShape)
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
    Box(
        modifier = modifier
            .height(54.dp)
            .mochiPressDeform(scale = 0.94f, follow = 0.dp)
            .background(cs.primary, KeypadKeyShape)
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
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.YEAR, date.year)
    cal.set(Calendar.MONTH, date.month - 1)
    cal.set(Calendar.DAY_OF_MONTH, date.day.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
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
    if (expr.length >= 15) return expr
    val lastTerm = expr.split('+', '-').lastOrNull().orEmpty()
    if (lastTerm.contains('.')) return expr
    return if (lastTerm.isEmpty()) "${expr}0." else "$expr."
}

private fun appendOperator(expr: String, op: Char): String {
    if (expr.isEmpty() || expr.length >= 16) return expr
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

@Composable
private fun TransferAccountCard(
    openSessionId: Int,
    accounts: List<String>,
    fromAccount: String,
    toAccount: String,
    activeSlot: TransferSlot,
    iconByName: Map<String, String>,
    balanceByName: Map<String, Long>,
    onSelectSlot: (TransferSlot) -> Unit,
    onSwap: () -> Unit,
    onPickAccount: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    fun iconFor(name: String): String =
        iconByName[name]
            ?: LedgerCatalog.defaultAccounts.firstOrNull { it.name == name }?.type?.iconName
            ?: "wallet"

    val activeAccount = if (activeSlot == TransferSlot.FROM) fromAccount else toAccount
    val pickerRowState = rememberLazyListState()

    MochiListCard(animateHeight = false, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TransferSlotTile(
                    openSessionId = openSessionId,
                    role = stringResource(R.string.sheet_from_account),
                    accountName = fromAccount,
                    iconName = iconFor(fromAccount),
                    balanceCents = balanceByName[fromAccount],
                    active = activeSlot == TransferSlot.FROM,
                    onClick = { onSelectSlot(TransferSlot.FROM) },
                    modifier = Modifier.weight(1f).testTag("transfer_from_slot"),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .mochiPressDeform(scale = 0.90f, follow = 0.dp)
                        .background(MochiDefaults.fill(), MochiCapsule)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onSwap)
                        .testTag("transfer_swap_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    MochiLucideIcon(name = "arrow-left-right", tint = cs.onSurface, size = 17.dp, contentDescription = "对调转出与转入账户")
                }
                TransferSlotTile(
                    openSessionId = openSessionId,
                    role = stringResource(R.string.sheet_to_account),
                    accountName = toAccount,
                    iconName = iconFor(toAccount),
                    balanceCents = balanceByName[toAccount],
                    active = activeSlot == TransferSlot.TO,
                    onClick = { onSelectSlot(TransferSlot.TO) },
                    modifier = Modifier.weight(1f).testTag("transfer_to_slot"),
                )
            }
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(0.5.dp).background(cs.outlineVariant))
            Column(modifier = Modifier.fillMaxWidth()) {
                key(openSessionId) {
                    MochiBlurText(
                        text = if (activeSlot == TransferSlot.FROM) "选择转出账户" else "选择转入账户",
                        style = MochiTheme.textStyles.footnote.emphasized(),
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (accounts.size <= 5) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        accounts.forEach { acc ->
                            LedgerIconTile(
                                iconName = iconFor(acc),
                                label = acc,
                                selected = activeAccount == acc,
                                onClick = { onPickAccount(acc) },
                                badgeSize = 44.dp,
                                iconSize = 20.dp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    LazyRow(
                        state = pickerRowState,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(pickerRowState, extent = 16.dp, vertical = false),
                    ) {
                        items(accounts, key = { it }) { acc ->
                            LedgerIconTile(
                                iconName = iconFor(acc),
                                label = acc,
                                selected = activeAccount == acc,
                                onClick = { onPickAccount(acc) },
                                badgeSize = 44.dp,
                                iconSize = 20.dp,
                                modifier = Modifier.width(68.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferSlotTile(
    openSessionId: Int,
    role: String,
    accountName: String,
    iconName: String,
    balanceCents: Long?,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val bgColor by key(openSessionId) {
        animateColorAsState(
            targetValue = if (active) cs.primary.copy(alpha = 0.08f) else MochiDefaults.groupedBackground(),
            label = "transfer_slot_bg",
        )
    }
    val borderColor by key(openSessionId) {
        animateColorAsState(
            targetValue = if (active) cs.primary else Color.Transparent,
            label = "transfer_slot_border",
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .mochiPressDeform(scale = 0.96f, follow = 0.dp)
            .background(bgColor, TransferSlotShape)
            .border(1.5.dp, borderColor, TransferSlotShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Text(
            text = role,
            style = MochiTheme.textStyles.footnote,
            color = if (active) cs.primary else cs.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LedgerIconBadge(
            iconName = iconName,
            selected = active,
            size = 40.dp,
            iconSize = 19.dp,
            cornerRadius = 12.dp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = accountName,
            style = MochiTheme.textStyles.body.emphasized(),
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (balanceCents != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = LedgerFormatters.formatYuan(balanceCents),
                style = MochiTheme.textStyles.footnote.tabular(),
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
