package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.RefundKind
import com.example.data.TransactionRecord
import com.example.data.TransactionRefundRecord
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.picker.MochiDate
import ui.feice.mochi.picker.MochiDateField
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import java.util.Calendar

private data class QuickRefundOption(val label: String, val cents: Long)

private fun buildQuickRefundOptions(
    kind: RefundKind,
    parentAmountCents: Long,
    remainingCents: Long,
): List<QuickRefundOption> {
    if (remainingCents <= 0L) return emptyList()
    val candidates = when (kind) {
        RefundKind.AA_SPLIT -> listOf(
            QuickRefundOption("全额", remainingCents),
            QuickRefundOption("平分 1/2", (parentAmountCents + 1L) / 2L),
            QuickRefundOption("3人收2份", (parentAmountCents * 2L + 1L) / 3L),
            QuickRefundOption("4人收3份", (parentAmountCents * 3L + 2L) / 4L),
            QuickRefundOption("3人收1份", (parentAmountCents + 1L) / 3L),
            QuickRefundOption("4人收1份", (parentAmountCents + 2L) / 4L),
        )
        RefundKind.REFUND, RefundKind.REIMBURSEMENT -> listOf(
            QuickRefundOption("全额", remainingCents),
            QuickRefundOption("一半", (remainingCents + 1L) / 2L),
        )
    }
    return candidates
        .filter { it.cents in 1L..remainingCents }
        .distinctBy { it.cents }
}

private fun refundMillisToMochiDate(millis: Long): MochiDate {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return MochiDate(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

private fun mergeRefundDateIntoMillis(date: MochiDate, baseMillis: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = baseMillis }
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.YEAR, date.year)
    cal.set(Calendar.MONTH, date.month - 1)
    cal.set(Calendar.DAY_OF_MONTH, date.day.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
    return cal.timeInMillis
}

@Composable
fun TransactionRefundSheet(
    state: MochiSheetState,
    parent: TransactionRecord?,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onAddRefund: (
        parentTransactionId: String,
        kind: RefundKind,
        amountCents: Long,
        accountName: String,
        note: String,
        occurredAtMillis: Long,
        onDone: () -> Unit,
    ) -> Unit,
    onDeleteRefund: (TransactionRefundRecord, () -> Unit) -> Unit,
) {
    LaunchedEffect(parent == null) {
        if (parent == null) state.hide()
    }
    MochiSheet(state = state, onDismiss = onDismiss) {
        if (parent != null) {
            TransactionRefundContent(
                parent = parent,
                customCategories = customCategories,
                accountNames = accountNames,
                isSaving = isSaving,
                onClose = { state.hide() },
                onAddRefund = onAddRefund,
                onDeleteRefund = onDeleteRefund,
            )
        }
    }
}

@Composable
private fun TransactionRefundContent(
    parent: TransactionRecord,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    isSaving: Boolean,
    onClose: () -> Unit,
    onAddRefund: (String, RefundKind, Long, String, String, Long, () -> Unit) -> Unit,
    onDeleteRefund: (TransactionRefundRecord, () -> Unit) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val category = remember(parent.categoryId, customCategories) {
        LedgerCatalog.findCategory(parent.categoryId, parent.resolvedType(), customCategories)
    }
    val resolvedAccounts = remember(accountNames) { accountNames.ifEmpty { LedgerCatalog.accounts } }
    val accountOptions = remember(resolvedAccounts) { resolvedAccounts.toImmutableList() }
    val kindLabels = remember { RefundKind.entries.map { it.label }.toImmutableList() }

    var kind by remember(parent.id) { mutableStateOf(RefundKind.REFUND) }
    var amountText by remember(parent.id) { mutableStateOf("") }
    var accountName by remember(parent.id) {
        mutableStateOf(parent.accountName.takeIf { it in resolvedAccounts } ?: resolvedAccounts.first())
    }
    var occurredAtMillis by remember(parent.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var noteText by remember(parent.id) { mutableStateOf("") }
    var errorMsg by remember(parent.id) { mutableStateOf<String?>(null) }

    val remaining = parent.remainingRefundableCents
    val quickOptions = remember(kind, parent.amountCents, remaining) {
        buildQuickRefundOptions(kind, parent.amountCents, remaining)
    }
    val quickRowState = rememberLazyListState()
    val currentDate = remember(occurredAtMillis) { refundMillisToMochiDate(occurredAtMillis) }
    val selectedAccountIdx = resolvedAccounts.indexOf(accountName).coerceAtLeast(0)

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = "退款与报销",
                navigationIcon = {
                    MochiBarIconButton(onClick = onClose, navId = "refund.leading", contentKey = "close") {
                        MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    if (remaining > 0L) {
                        MochiBarButton(
                            text = stringResource(R.string.action_save),
                            enabled = !isSaving,
                            navId = "refund.save",
                            onClick = {
                                val cents = LedgerFormatters.parseYuanToCents(amountText)
                                when {
                                    cents == null -> errorMsg = "请输入大于 0 的有效金额"
                                    cents > remaining -> errorMsg = "最多还可冲抵 ${LedgerFormatters.formatYuan(remaining)}"
                                    else -> {
                                        val closesFull = cents == remaining
                                        onAddRefund(parent.id, kind, cents, accountName, noteText, occurredAtMillis) {
                                            amountText = ""
                                            noteText = ""
                                            errorMsg = null
                                            if (closesFull) onClose()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("refund_save_button"),
                        )
                    }
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            val eyebrow = buildString {
                append(category.name)
                append("  ")
                append(parent.accountName)
                append("  ")
                append(LedgerDateUtils.formatChipDate(parent.occurredAtMillis))
                if (parent.note.isNotBlank()) {
                    append("，")
                    append(parent.note)
                }
            }
            Text(text = eyebrow, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant, maxLines = 1)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "实付净额", style = MochiTheme.textStyles.subhead, color = cs.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            LedgerAmountCounter(cents = parent.netAmountCents, style = MochiTheme.textStyles.displaySmall, color = cs.onSurface)
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column {
                    Text(text = "原支出", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    LedgerAmountCounter(parent.amountCents, style = MochiTheme.textStyles.titleMedium, color = cs.onSurface)
                }
                Column {
                    Text(text = "已冲抵", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    LedgerAmountCounter(parent.refundedCents, style = MochiTheme.textStyles.titleMedium, color = semantic.income)
                }
                if (parent.refundedCents > 0L && remaining > 0L) {
                    Column {
                        Text(text = "还可冲抵", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))
                        LedgerAmountCounter(remaining, style = MochiTheme.textStyles.titleMedium, color = cs.onSurface)
                    }
                }
            }
        }

        if (remaining > 0L) {
            MochiSegmentedControl(
                selectedIndex = RefundKind.entries.indexOf(kind).coerceAtLeast(0),
                onSelect = { idx ->
                    val next = RefundKind.entries[idx]
                    if (kind != next) {
                        kind = next
                        errorMsg = null
                    }
                },
                items = kindLabels,
                modifier = Modifier.fillMaxWidth(),
            )
            if (quickOptions.isNotEmpty()) {
                LazyRow(
                    state = quickRowState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(quickRowState, extent = 16.dp, vertical = false),
                ) {
                    items(quickOptions, key = { "${kind.name}_${it.label}" }) { opt ->
                        val formatted = LedgerFormatters.formatCompactYuan(opt.cents).replace(",", "")
                        MochiChip(
                            label = opt.label,
                            selected = amountText == formatted,
                            onClick = {
                                amountText = formatted
                                errorMsg = null
                            },
                        )
                    }
                }
            }
            errorMsg?.let { msg ->
                Text(text = msg, style = MochiTheme.textStyles.footnote, color = cs.error)
            }
            MochiListSection(header = "冲抵信息") {
                MochiListTextFieldRow(
                    value = amountText,
                    onValueChange = {
                        if (it.length <= 12 && it.all { c -> c.isDigit() || c == '.' }) {
                            amountText = it
                            errorMsg = null
                        }
                    },
                    label = "金额",
                    placeholder = "最多 ${LedgerFormatters.formatCompactYuan(remaining)}",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("refund_amount_input"),
                )
                MochiListPickerRow(
                    title = if (kind == RefundKind.REFUND) "退回账户" else "入账账户",
                    options = accountOptions,
                    selectedIndex = selectedAccountIdx,
                    onSelect = { accountName = resolvedAccounts[it] },
                )
                MochiListRow(
                    title = "到账日期",
                    trailing = {
                        MochiDateField(
                            date = currentDate,
                            onDateChange = { picked -> occurredAtMillis = mergeRefundDateIntoMillis(picked, occurredAtMillis) },
                        )
                    },
                )
                MochiListTextFieldRow(
                    value = noteText,
                    onValueChange = { if (it.length <= 120) noteText = it },
                    label = "备注",
                    placeholder = when (kind) {
                        RefundKind.REFUND -> "如：退货退款"
                        RefundKind.REIMBURSEMENT -> "如：差旅报销"
                        RefundKind.AA_SPLIT -> "如：小明 AA"
                    },
                )
            }
        }

        if (parent.refunds.isNotEmpty()) {
            MochiListSection(header = "冲抵记录（${parent.refunds.size}）") {
                parent.refunds.forEach { refund ->
                    key(refund.id) {
                        val refKind = refund.resolvedKind()
                        val subtitle = buildString {
                            if (refund.note.isNotBlank()) {
                                append(refund.note)
                                append("，")
                            }
                            append(refund.accountName)
                            append(" ")
                            append(LedgerDateUtils.formatChipDate(refund.occurredAtMillis))
                        }
                        MochiSwipeRow(
                            actions = listOf(
                                MochiSwipeAction(
                                    label = stringResource(R.string.action_delete),
                                    color = cs.error,
                                    onClick = { onDeleteRefund(refund) {} },
                                    removesRow = true,
                                ),
                            ),
                        ) {
                            MochiListRow(
                                title = refKind.label,
                                subtitle = subtitle,
                                leading = { MochiLucideIcon(refKind.iconName) },
                                trailing = {
                                    Text(
                                        text = "+${LedgerFormatters.formatYuan(refund.amountCents)}",
                                        style = MochiTheme.textStyles.body.emphasized().tabular(),
                                        color = semantic.income,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
