package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private val RowMemoryThumbShape = MochiRoundedRectangle(8.dp)
private val RowMemoryBadgeShape = MochiRoundedRectangle(7.dp)

@Composable
fun TransactionListRow(
    record: TransactionRecord,
    customCategories: List<LedgerCategory>,
    onClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenRefund: (() -> Unit)? = null,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val type = record.resolvedType()
    val category = LedgerCatalog.findCategory(record.categoryId, type, customCategories)

    val title = if (type == TransactionType.TRANSFER) {
        val toAcc = record.toAccountName.orEmpty().ifBlank { "目标账户" }
        "${record.accountName} 转至 $toAcc"
    } else {
        category.name
    }
    val subtitle = buildString {
        val storyPreview = if (record.note.isBlank() && record.memoryNote.isNotBlank()) {
            record.memoryNote.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(22)
        } else null
        val leadingNote = record.note.ifBlank { storyPreview.orEmpty() }
        if (leadingNote.isNotBlank()) {
            append(leadingNote)
            append("，")
        }
        append(record.accountName)
        append(" ")
        append(LedgerDateUtils.formatTime(record.occurredAtMillis))
    }
    val hasRefund = type == TransactionType.EXPENSE && record.refundedCents > 0L
    val amountText = when {
        hasRefund && record.netAmountCents == 0L -> "¥0.00"
        type == TransactionType.EXPENSE -> "-${LedgerFormatters.formatYuan(record.netAmountCents)}"
        type == TransactionType.INCOME -> "+${LedgerFormatters.formatYuan(record.amountCents)}"
        else -> LedgerFormatters.formatYuan(record.amountCents)
    }
    val amountColor = when {
        hasRefund && record.netAmountCents == 0L -> cs.onSurfaceVariant
        type == TransactionType.EXPENSE -> semantic.expense
        type == TransactionType.INCOME -> semantic.income
        else -> semantic.transfer
    }
    val swipeActions = buildList {
        if (type == TransactionType.EXPENSE && onOpenRefund != null) {
            add(
                MochiSwipeAction(
                    label = if (hasRefund) "冲抵" else "退款",
                    color = semantic.income,
                    onClick = onOpenRefund,
                    removesRow = false,
                ),
            )
        }
        add(
            MochiSwipeAction(
                label = stringResource(R.string.action_delete),
                color = cs.error,
                onClick = onSwipeDelete,
                removesRow = true,
            ),
        )
    }

    MochiSwipeRow(
        actions = swipeActions,
        modifier = modifier,
    ) {
        MochiListRow(
            title = title,
            subtitle = subtitle,
            leading = { MochiLucideIcon(category.iconName) },
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (record.photoFileNames.isNotEmpty()) {
                        MemoryPhotoThumbnail(
                            fileName = record.photoFileNames.first(),
                            maxDimPx = 120,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RowMemoryThumbShape),
                        )
                    } else if (record.memoryNote.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RowMemoryBadgeShape)
                                .background(cs.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            MochiLucideIcon("book-open", tint = cs.primary, size = 13.dp)
                        }
                    }
                    if (hasRefund) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = amountText,
                                style = MochiTheme.textStyles.body.emphasized().tabular(),
                                color = amountColor,
                                maxLines = 1,
                            )
                            Text(
                                text = record.refundSummaryBadge().orEmpty(),
                                style = MochiTheme.textStyles.footnote,
                                color = semantic.income,
                                maxLines = 1,
                            )
                        }
                    } else {
                        Text(
                            text = amountText,
                            style = MochiTheme.textStyles.body.emphasized().tabular(),
                            color = amountColor,
                        )
                    }
                }
            },
            onClick = onClick,
            modifier = Modifier.testTag("tx_row_${record.id}"),
        )
    }
}
