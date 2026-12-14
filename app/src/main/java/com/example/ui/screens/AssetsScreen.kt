package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionType
import com.example.ui.AccountSummary
import com.example.ui.LedgerDashboardState
import com.example.ui.components.EditorialHeroCard
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.LuxuryProgressBar
import com.example.ui.components.PaperCard
import com.example.ui.components.SplitAmountText
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.LedgerAmountDisplay
import com.example.ui.theme.LedgerAmountMedium
import com.example.ui.theme.LedgerAmountRow
import com.example.ui.theme.LedgerEyebrowStyle
import com.example.ui.theme.LocalLedgerColors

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
    val semanticColors = LocalLedgerColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Editorial Masthead
        item(key = "assets_masthead") {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "WEALTH & BILLS",
                    style = LedgerEyebrowStyle,
                    color = semanticColors.goldAccent,
                )
                Text(
                    text = stringResource(R.string.nav_assets),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Signature Net Worth Hero Card
        item(key = "net_worth_hero") {
            val totalGross = (state.totalAssetsCents + state.totalDebtCents).coerceAtLeast(1L)
            val assetRatio = (state.totalAssetsCents.toFloat() / totalGross.toFloat()).coerceIn(0f, 1f)

            EditorialHeroCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.assets_net_worth),
                            style = MaterialTheme.typography.labelMedium,
                            color = semanticColors.onHeroMuted,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(0.75.dp, semanticColors.heroGoldLine.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = "${state.accountSummaries.size} 个账户",
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.heroGoldLine,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    SplitAmountText(
                        formattedAmount = LedgerFormatters.formatYuan(state.netWorthCents),
                        style = LedgerAmountDisplay,
                        color = semanticColors.onHero,
                        fractionalAlpha = 0.65f,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Frosted Asset | Debt dock + proportion gauge
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.assets_total_assets),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticColors.onHeroMuted,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    SplitAmountText(
                                        formattedAmount = LedgerFormatters.formatYuan(state.totalAssetsCents),
                                        style = LedgerAmountMedium,
                                        color = semanticColors.onHero,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp)
                                        .width(1.dp)
                                        .height(28.dp)
                                        .background(Color.White.copy(alpha = 0.16f)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.assets_total_debt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticColors.onHeroMuted,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    SplitAmountText(
                                        formattedAmount = LedgerFormatters.formatYuan(state.totalDebtCents),
                                        style = LedgerAmountMedium,
                                        color = if (state.totalDebtCents > 0L) Color(0xFFFFB4A2) else semanticColors.onHero,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LuxuryProgressBar(
                                progress = if (state.totalAssetsCents == 0L && state.totalDebtCents == 0L) 1f else assetRatio,
                                color = Color(0xFF7BE6C4),
                                secondaryColor = semanticColors.heroGoldLine,
                                trackColor = Color(0xFFFF8F7A).copy(alpha = 0.45f),
                                height = 5.dp,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            onClick = onTransferClick,
                            shape = RoundedCornerShape(15.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assets_transfer_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = semanticColors.heroGoldLine,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.accounts_transfer),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = semanticColors.onHero,
                                )
                            }
                        }

                        Surface(
                            onClick = onAddAccount,
                            shape = RoundedCornerShape(15.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assets_add_account_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = semanticColors.heroGoldLine,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.accounts_add),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = semanticColors.onHero,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Accounts Section Header
        item(key = "accounts_header") {
            EditorialSectionHeader(
                eyebrow = "ACCOUNTS",
                title = stringResource(R.string.accounts_section_title),
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
            )
        }

        items(state.accountSummaries, key = { "acc_${it.docId}" }) { account ->
            AccountRowCard(
                account = account,
                onClick = { onEditAccount(account) },
            )
        }

        // Recurring Bills Section Header
        item(key = "recurring_header") {
            EditorialSectionHeader(
                eyebrow = "SCHEDULED BILLS",
                title = stringResource(R.string.recurring_section_title),
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.dueRecurringRules.isNotEmpty()) {
                            TextButton(
                                onClick = onPostAllDueRecurring,
                                modifier = Modifier.testTag("assets_post_all_due"),
                            ) {
                                Text(
                                    text = "${stringResource(R.string.recurring_post_all)} (${state.dueRecurringRules.size})",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        TextButton(
                            onClick = onAddRecurring,
                            modifier = Modifier.testTag("assets_add_recurring_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_add), fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
            )
        }

        if (state.recurringRules.isEmpty()) {
            item(key = "recurring_empty") {
                PaperCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SquircleIconBadge(
                            icon = Icons.Rounded.EventRepeat,
                            tint = semanticColors.goldAccent,
                            contentDescription = null,
                            size = 50.dp,
                            iconSize = 24.dp,
                            cornerRadius = 16.dp,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.recurring_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onAddRecurring,
                            shape = RoundedCornerShape(15.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.recurring_add))
                        }
                    }
                }
            }
        } else {
            items(state.recurringRules, key = { "rule_${it.id}" }) { rule ->
                RecurringRuleCard(
                    rule = rule,
                    state = state,
                    onEdit = { onEditRecurring(rule) },
                    onToggleActive = { active -> onToggleRecurringActive(rule.id, active) },
                    onPostNow = { onPostRecurringNow(rule) },
                )
            }
        }
    }
}

@Composable
private fun AccountRowCard(
    account: AccountSummary,
    onClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    PaperCard(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("account_card_${account.docId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Subtle bespoke bank-card color spine
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(account.color),
            )
            Spacer(modifier = Modifier.width(12.dp))
            SquircleIconBadge(
                icon = account.accountType.icon,
                tint = account.color,
                contentDescription = account.accountType.label,
                size = 44.dp,
                iconSize = 21.dp,
                cornerRadius = 15.dp,
            )
            Spacer(modifier = Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = account.color.copy(alpha = 0.11f),
                    ) {
                        Text(
                            text = account.accountType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = account.color,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "初始 ${LedgerFormatters.formatYuan(account.initialBalanceCents)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SplitAmountText(
                formattedAmount = LedgerFormatters.formatYuan(account.currentBalanceCents),
                style = LedgerAmountRow,
                color = if (account.currentBalanceCents < 0L) semanticColors.expense else MaterialTheme.colorScheme.onSurface,
                fractionalAlpha = 0.6f,
                symbolScale = 0.78f,
                fractionalScale = 0.78f,
            )
        }
    }
}

@Composable
private fun RecurringRuleCard(
    rule: RecurringRuleRecord,
    state: LedgerDashboardState,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onPostNow: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val type = rule.resolvedType()
    val category = LedgerCatalog.findCategory(rule.categoryId, type, state.customCategories)
    val isDue = LedgerDateUtils.isRuleDueInCurrentPeriod(rule)
    val scheduleText = LedgerDateUtils.formatRecurringSchedule(rule.resolvedFrequency(), rule.dayOfPeriod.toInt())

    PaperCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("recurring_card_${rule.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SquircleIconBadge(
                    icon = category.icon,
                    tint = category.color,
                    contentDescription = category.name,
                    size = 42.dp,
                    iconSize = 20.dp,
                    cornerRadius = 14.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = rule.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = semanticColors.goldContainer,
                        ) {
                            Text(
                                text = scheduleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.goldAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${category.name} · ${rule.accountName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = rule.active,
                    onCheckedChange = onToggleActive,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val amountPrefix = if (type == TransactionType.EXPENSE) "-" else "+"
                SplitAmountText(
                    formattedAmount = "$amountPrefix${LedgerFormatters.formatYuan(rule.amountCents)}",
                    style = LedgerAmountMedium,
                    color = if (type == TransactionType.EXPENSE) semanticColors.expense else semanticColors.income,
                )

                if (rule.active) {
                    if (isDue) {
                        Button(
                            onClick = onPostNow,
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("recurring_post_btn_${rule.id}"),
                        ) {
                            Text(stringResource(R.string.recurring_post_now), style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        Surface(
                            color = semanticColors.incomeContainer,
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircleOutline,
                                    contentDescription = null,
                                    tint = semanticColors.income,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.recurring_posted_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = semanticColors.income,
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = "已暂停",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}
