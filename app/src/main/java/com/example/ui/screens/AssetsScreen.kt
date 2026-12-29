package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionType
import com.example.ui.AccountSummary
import com.example.ui.LedgerDashboardState
import com.example.ui.components.LedgerAmountCounter
import com.example.ui.theme.LocalLedgerColors
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun AssetsScreen(
    state: LedgerDashboardState,
    onAddAccount: () -> Unit,
    onEditAccount: (AccountSummary) -> Unit,
    onTransferClick: () -> Unit,
    onAddRecurring: () -> Unit,
    onEditRecurring: (RecurringRuleRecord) -> Unit,
    onToggleRecurringActive: (String, Boolean) -> Unit,
    onPostRecurringNow: (RecurringRuleRecord) -> Unit,
    onPostAllDueRecurring: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalLedgerColors.current
    val recurringTitle = stringResource(R.string.recurring_section_title)

    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.nav_assets),
        modifier = modifier,
        actions = {
            MochiBarGroup(navId = "assets.actions") {
                MochiBarGroupItem(
                    onClick = onTransferClick,
                    navId = "assets.transfer",
                    contentKey = "arrow-left-right",
                    modifier = Modifier.testTag("assets_transfer_button"),
                ) {
                    MochiLucideIcon("arrow-left-right", contentDescription = stringResource(R.string.accounts_transfer))
                }
                MochiBarGroupItem(
                    onClick = onAddAccount,
                    navId = "assets.add",
                    contentKey = "plus",
                    modifier = Modifier.testTag("assets_add_account_button"),
                ) {
                    MochiLucideIcon("plus", optical = false, contentDescription = stringResource(R.string.accounts_add))
                }
            }
        },
    ) {
        item(key = "net_worth_stage") { NetWorthReadoutStage(state = state) }

        mochiListSection("accounts", header = "我的账户") {
            rows(state.accountSummaries, key = { it.docId }) { account ->
                MochiListRow(
                    title = account.name,
                    subtitle = account.accountType.label,
                    value = LedgerFormatters.formatYuan(account.currentBalanceCents),
                    chevron = true,
                    leading = { MochiLucideIcon(account.accountType.iconName) },
                    onClick = { onEditAccount(account) },
                    modifier = Modifier.testTag("account_row_${account.docId}"),
                )
            }
            row(key = "add_account") {
                MochiListButton(text = stringResource(R.string.accounts_add), onClick = onAddAccount)
            }
        }
        if (state.recurringRules.isEmpty()) {
            item(key = "recurring_empty") {
                MochiListSection(
                    header = stringResource(R.string.recurring_section_title),
                ) {
                    MochiListButton(
                        text = stringResource(R.string.recurring_add),
                        onClick = onAddRecurring,
                        modifier = Modifier.testTag("assets_add_recurring_button"),
                    )
                }
            }
        } else {
            mochiListSection(
                "recurring",
                header = recurringTitle,
                footer = if (state.activeRecurringCount > 0) {
                    "当前每月固定支出合计 ¥${LedgerFormatters.formatCompactYuan(state.monthlyFixedExpenseCents)}"
                } else null,
            ) {
                if (state.dueRecurringRules.isNotEmpty()) {
                    row(key = "post_all_due") {
                        MochiListButton(
                            text = "一键入账（${state.dueRecurringRules.size} 笔待确认）",
                            onClick = onPostAllDueRecurring,
                            modifier = Modifier.testTag("assets_post_all_due"),
                        )
                    }
                }
                rows(state.recurringRules, key = { it.id }) { rule ->
                    val type = rule.resolvedType()
                    val cat = LedgerCatalog.findCategory(rule.categoryId, type, state.customCategories)
                    val isPosted = rule.lastPostedPeriod == LedgerDateUtils.currentPeriodKey(rule.resolvedFrequency())
                    val isDue = !isPosted && LedgerDateUtils.isRuleDueInCurrentPeriod(rule)
                    val daysLeft = LedgerDateUtils.daysUntilNextBilling(rule)
                    val schedule = LedgerDateUtils.formatRecurringSchedule(rule.resolvedFrequency(), rule.dayOfPeriod.toInt())
                    val modeLabel = if (rule.autoPost) "自动记账" else "手动确认"
                    val amountText = (if (type == TransactionType.INCOME) "+" else "-") + LedgerFormatters.formatYuan(rule.amountCents)
                    val statusLabel = when {
                        !rule.active -> "已暂停"
                        isPosted -> stringResource(R.string.recurring_posted_badge)
                        isDue -> if (rule.autoPost) "今日待扣" else stringResource(R.string.recurring_due_badge)
                        else -> "${daysLeft}天后"
                    }
                    val rowContent: @Composable () -> Unit = {
                        MochiListRow(
                            title = rule.title,
                            subtitle = "$schedule，${rule.accountName}，$modeLabel",
                            value = amountText,
                            leading = { MochiLucideIcon(cat.iconName) },
                            status = { MochiListStatusChip(text = statusLabel) },
                            trailing = {
                                MochiSwitch(
                                    checked = rule.active,
                                    onCheckedChange = { onToggleRecurringActive(rule.id, it) },
                                )
                            },
                            onClick = { onEditRecurring(rule) },
                        )
                    }
                    // Keep MochiSwipeRow mounted across isPosted changes so MochiSwitch and swipe-close springs never snap.
                    MochiSwipeRow(
                        actions = if (rule.active && !isPosted) {
                            listOf(
                                MochiSwipeAction(
                                    label = stringResource(R.string.recurring_post_now),
                                    color = semantic.income,
                                    onClick = { onPostRecurringNow(rule) },
                                ),
                            )
                        } else {
                            emptyList()
                        },
                    ) { rowContent() }
                }
                row(key = "add_recurring") {
                    MochiListButton(
                        text = "管理与新增",
                        onClick = onAddRecurring,
                        modifier = Modifier.testTag("assets_add_recurring_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun NetWorthReadoutStage(state: LedgerDashboardState) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val totalGross = (state.totalAssetsCents + state.totalDebtCents).coerceAtLeast(1L)
    val assetRatio = (state.totalAssetsCents.toFloat() / totalGross.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Text(stringResource(R.string.assets_net_worth), style = MochiTheme.textStyles.subhead, color = cs.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(
            cents = state.netWorthCents,
            style = MochiTheme.textStyles.displaySmall,
            color = if (state.netWorthCents < 0L) semantic.expense else cs.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text(stringResource(R.string.assets_total_assets), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(state.totalAssetsCents, style = MochiTheme.textStyles.titleMedium, color = cs.onSurface)
            }
            Column {
                Text(stringResource(R.string.assets_total_debt), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    state.totalDebtCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (state.totalDebtCents > 0L) semantic.expense else cs.onSurface,
                )
            }
        }
        if (state.totalAssetsCents > 0L || state.totalDebtCents > 0L) {
            Spacer(modifier = Modifier.height(12.dp))
            MochiProgressBar(
                progress = assetRatio,
                color = semantic.income,
                trackColor = if (state.totalDebtCents > 0L) semantic.expense.copy(alpha = 0.35f) else cs.outlineVariant.copy(alpha = 0.35f),
            )
        }
    }
}
