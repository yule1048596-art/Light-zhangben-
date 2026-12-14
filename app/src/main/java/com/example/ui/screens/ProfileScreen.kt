package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.ui.LedgerDashboardState
import com.example.ui.components.EditorialHeroCard
import com.example.ui.components.PaperCard
import com.example.ui.components.SplitAmountText
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.LedgerAmountMedium
import com.example.ui.theme.LedgerEyebrowStyle
import com.example.ui.theme.LocalLedgerColors
import com.google.firebase.auth.FirebaseUser

@Composable
fun ProfileScreen(
    user: FirebaseUser,
    state: LedgerDashboardState,
    onOpenBudgetDialog: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenCategoryBudgetDialog: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalLedgerColors.current
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val displayName = user.displayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.profile_default_user)
    val initialChar = displayName.firstOrNull()?.uppercase() ?: "轻"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Editorial Masthead
        item(key = "profile_masthead") {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "PRIVATE ACCOUNT",
                    style = LedgerEyebrowStyle,
                    color = semanticColors.goldAccent,
                )
                Text(
                    text = stringResource(R.string.nav_profile),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Signature Membership Identity Card
        item(key = "user_card") {
            EditorialHeroCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Gold-rimmed Monogram Seal
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.5.dp, semanticColors.heroGoldLine, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initialChar,
                            style = MaterialTheme.typography.headlineSmall,
                            color = semanticColors.heroGoldLine,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = semanticColors.onHero,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!user.email.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = user.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = semanticColors.onHeroMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(9.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(0.75.dp, semanticColors.heroGoldLine.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = semanticColors.heroGoldLine,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.profile_cloud_synced),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semanticColors.onHero,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Lifetime Ledger Metrics 2x2 Bento Grid
        item(key = "lifetime_stats") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        icon = Icons.Rounded.ReceiptLong,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = stringResource(R.string.profile_total_count),
                        value = "${state.totalRecordCount} 笔",
                        isCurrency = false,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        icon = Icons.Rounded.CalendarMonth,
                        iconTint = semanticColors.goldAccent,
                        label = stringResource(R.string.profile_active_days),
                        value = "${state.totalActiveDays} 天",
                        isCurrency = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        icon = Icons.Rounded.NorthEast,
                        iconTint = semanticColors.expense,
                        label = stringResource(R.string.profile_total_expense),
                        value = LedgerFormatters.formatYuan(state.lifetimeExpenseCents),
                        valueColor = semanticColors.expense,
                        isCurrency = true,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        icon = Icons.Rounded.SouthWest,
                        iconTint = semanticColors.income,
                        label = stringResource(R.string.profile_total_income),
                        value = LedgerFormatters.formatYuan(state.lifetimeIncomeCents),
                        valueColor = semanticColors.income,
                        isCurrency = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Cohesive Precision-Ruled Preferences & Tools Card
        item(key = "settings_group") {
            val limit = state.monthlyBudgetLimitCents
            PaperCard(
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ProfileShortcutRow(
                    icon = Icons.Rounded.Category,
                    tint = semanticColors.goldAccent,
                    title = stringResource(R.string.custom_cat_manage_title),
                    subtitle = if (state.customCategories.isEmpty()) {
                        stringResource(R.string.custom_cat_manage_subtitle)
                    } else {
                        "已创建 ${state.customCategories.size} 个自定义分类"
                    },
                    testTag = "profile_custom_categories_button",
                    onClick = onOpenCategoryManager,
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 74.dp, end = 18.dp),
                    color = semanticColors.cardBorder.copy(alpha = 0.65f),
                )

                ProfileShortcutRow(
                    icon = Icons.Rounded.PieChart,
                    tint = semanticColors.transfer,
                    title = stringResource(R.string.cat_budget_title),
                    subtitle = if (state.categoryBudgets.isEmpty()) {
                        stringResource(R.string.cat_budget_empty)
                    } else {
                        "${LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)} · 已设 ${state.categoryBudgets.size} 项分类预算"
                    },
                    testTag = "profile_category_budget_button",
                    onClick = onOpenCategoryBudgetDialog,
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 74.dp, end = 18.dp),
                    color = semanticColors.cardBorder.copy(alpha = 0.65f),
                )

                ProfileShortcutRow(
                    icon = Icons.Rounded.Tune,
                    tint = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.profile_manage_budget),
                    subtitle = if (limit != null && limit > 0L) {
                        "${LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)} · ${LedgerFormatters.formatYuan(limit)}"
                    } else {
                        "${LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)} · 暂未设定"
                    },
                    testTag = "profile_budget_button",
                    onClick = onOpenBudgetDialog,
                )
            }
        }

        // Refined Sign Out CTA
        item(key = "sign_out") {
            OutlinedButton(
                onClick = { showSignOutConfirm = true },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.profile_sign_out),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.profile_sign_out_title)) },
            text = { Text(stringResource(R.string.profile_sign_out_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text(stringResource(R.string.profile_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ProfileShortcutRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SquircleIconBadge(
            icon = icon,
            tint = tint,
            contentDescription = null,
            size = 42.dp,
            iconSize = 20.dp,
            cornerRadius = 14.dp,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun MetricCard(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    isCurrency: Boolean,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    PaperCard(
        shape = RoundedCornerShape(22.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SquircleIconBadge(
                    icon = icon,
                    tint = iconTint,
                    contentDescription = null,
                    size = 28.dp,
                    iconSize = 15.dp,
                    cornerRadius = 9.dp,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (isCurrency) {
                SplitAmountText(
                    formattedAmount = value,
                    style = LedgerAmountMedium,
                    color = valueColor,
                    fractionalAlpha = 0.62f,
                )
            } else {
                Text(
                    text = value,
                    style = LedgerAmountMedium,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
