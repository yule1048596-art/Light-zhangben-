package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerFormatters
import com.example.data.local.AiEchoConfig
import com.example.data.local.LocalUserProfile
import com.example.data.local.ThemeMode
import com.example.ui.LedgerDashboardState
import com.example.ui.components.LedgerConfirmDialog
import com.example.ui.components.LedgerFormSheet
import com.example.ui.components.SpendingHeatmapContent
import com.example.ui.theme.LocalLedgerThemeModeSync
import com.example.ui.theme.LocalLedgerThemeReveal
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.revealIfShadeChanges
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.prominent

@Composable
fun ProfileScreen(
    userProfile: LocalUserProfile,
    aiEchoConfig: AiEchoConfig,
    state: LedgerDashboardState,
    onOpenEditProfile: () -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdatePureBlackDark: (Boolean) -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onOpenRecurringManager: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenCategoryBudgetDialog: () -> Unit,
    onOpenDataTransfer: () -> Unit,
    onOpenWidgetGallery: () -> Unit,
    onOpenMemoryGallery: () -> Unit,
    onOpenAiEchoSettings: () -> Unit,
    onClearAllData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val revealState = LocalLedgerThemeReveal.current
    val syncThemeMode = LocalLedgerThemeModeSync.current
    val systemDark = isSystemInDarkTheme()
    var showClearConfirm by remember { mutableStateOf(false) }

    val displayName = userProfile.displayName.takeIf { it.isNotBlank() } ?: stringResource(R.string.profile_default_user)
    val subtitle = userProfile.subtitle.takeIf { it.isNotBlank() } ?: LocalUserProfile.DEFAULT_SUBTITLE
    val initialChar = displayName.firstOrNull()?.uppercase() ?: "轻"
    val themeLabels = remember { ThemeMode.entries.map { it.label }.toImmutableList() }
    val selectedThemeIndex = ThemeMode.entries.indexOf(userProfile.themeMode).coerceAtLeast(0)

    MochiLazyCompactTitleScaffold(title = stringResource(R.string.nav_profile), modifier = modifier) {
        item(key = "user_identity") {
            val shape = MochiTheme.shapes.large
            val glow = rememberMochiGlowState()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .mochiPressDeform()
                    .mochiPressGlow(glow, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenEditProfile,
                    )
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("edit_profile_button"),
            ) {
                Box(Modifier.size(56.dp).background(cs.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Text(initialChar, style = MochiTheme.textStyles.titleLarge.prominent(), color = cs.onPrimaryContainer)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayName, style = MochiTheme.textStyles.titleLarge.prominent(), color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(subtitle, style = MochiTheme.textStyles.subhead, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                MochiLucideIcon("pencil", tint = cs.onSurfaceVariant, size = 18.dp, contentDescription = stringResource(R.string.profile_edit_cd))
            }
        }
        item(key = "overview") {
            MochiListSection(header = "账本概览") {
                state.profileExpenseHeatmap?.let { heatmap ->
                    SpendingHeatmapContent(
                        data = heatmap,
                        scrollToEndInitially = true,
                    )
                }
                MochiListRow(title = stringResource(R.string.profile_total_count), value = "${state.totalRecordCount} 笔")
                MochiListRow(title = stringResource(R.string.profile_active_days), value = "${state.totalActiveDays} 天")
                MochiListRow(title = stringResource(R.string.profile_total_expense), value = LedgerFormatters.formatYuan(state.lifetimeExpenseCents))
                MochiListRow(title = stringResource(R.string.profile_total_income), value = LedgerFormatters.formatYuan(state.lifetimeIncomeCents))
                MochiListRow(
                    title = stringResource(R.string.memory_gallery_title),
                    value = if (state.allMemories.isNotEmpty()) "${state.allMemories.size} 段" else "去留存",
                    chevron = true,
                    onClick = onOpenMemoryGallery,
                    modifier = Modifier.testTag("profile_memories_row"),
                )
                MochiListRow(
                    title = stringResource(R.string.ai_echo_settings_title),
                    value = when {
                        aiEchoConfig.isConfigured -> aiEchoConfig.provider.label
                        !aiEchoConfig.enabled && aiEchoConfig.apiKey.isNotBlank() -> "已暂停"
                        else -> "去配置"
                    },
                    chevron = true,
                    onClick = onOpenAiEchoSettings,
                    modifier = Modifier.testTag("profile_ai_echo_row"),
                )
            }
        }
        item(key = "appearance") {
            MochiListSection(header = "外观") {
                MochiListPickerRow(
                    title = "外观模式",
                    options = themeLabels,
                    selectedIndex = selectedThemeIndex,
                    onSelect = { idx ->
                        val next = ThemeMode.entries[idx]
                        val nextDark = when (next) {
                            ThemeMode.SYSTEM -> systemDark
                            ThemeMode.LIGHT -> false
                            ThemeMode.DARK -> true
                        }
                        revealState.revealIfShadeChanges(fromDark = cs.isDark, toDark = nextDark) {
                            syncThemeMode(next)
                            onUpdateThemeMode(next)
                        }
                    },
                )
                MochiListRow(
                    title = "深色纯黑画布",
                    trailing = { MochiSwitch(checked = userProfile.pureBlackDark, onCheckedChange = onUpdatePureBlackDark) },
                )
            }
        }
        item(key = "ledger_manage") {
            MochiListSection(header = "账本管理") {
                val fixedSummary = if (state.activeRecurringCount > 0) {
                    "${state.activeRecurringCount} 项，¥${LedgerFormatters.formatCompactYuan(state.monthlyFixedExpenseCents)}/月"
                } else "未设置"
                MochiListRow(
                    title = stringResource(R.string.recurring_section_title),
                    value = fixedSummary,
                    chevron = true,
                    onClick = onOpenRecurringManager,
                    modifier = Modifier.testTag("profile_recurring_row"),
                )
                MochiListRow(
                    title = stringResource(R.string.custom_cat_manage_title),
                    value = "${state.customCategories.size} 个",
                    chevron = true,
                    onClick = onOpenCategoryManager,
                    modifier = Modifier.testTag("profile_category_manager_row"),
                )
                MochiListRow(
                    title = stringResource(R.string.cat_budget_title),
                    value = "${state.categoryBudgets.size} 项",
                    chevron = true,
                    onClick = onOpenCategoryBudgetDialog,
                    modifier = Modifier.testTag("profile_cat_budget_row"),
                )
                MochiListRow(
                    title = stringResource(R.string.profile_manage_budget),
                    value = state.monthlyBudgetLimitCents?.let { LedgerFormatters.formatYuan(it) } ?: "未设置",
                    chevron = true,
                    onClick = onOpenBudgetDialog,
                    modifier = Modifier.testTag("profile_budget_row"),
                )
                MochiListRow(
                    title = "备份、导出与账单导入",
                    value = "ZIP / JSON / CSV",
                    chevron = true,
                    onClick = onOpenDataTransfer,
                    modifier = Modifier.testTag("profile_data_transfer_row"),
                )
                MochiListRow(
                    title = "桌面小组件",
                    value = "2×2 / 4×2",
                    chevron = true,
                    onClick = onOpenWidgetGallery,
                    modifier = Modifier.testTag("profile_widget_gallery_row"),
                )
            }
        }
        item(key = "clear_data") {
            MochiListSection {
                MochiListButton(
                    text = stringResource(R.string.profile_clear_data),
                    onClick = { showClearConfirm = true },
                    destructive = true,
                    centered = true,
                    modifier = Modifier.testTag("clear_local_data_button"),
                )
            }
        }
    }

    LedgerConfirmDialog(
        visible = showClearConfirm,
        title = stringResource(R.string.profile_clear_data_title),
        body = stringResource(R.string.profile_clear_data_body),
        confirmLabel = stringResource(R.string.profile_clear_data),
        destructive = true,
        iconName = "triangle-exclamation-point",
        onConfirm = { showClearConfirm = false; onClearAllData() },
        onDismiss = { showClearConfirm = false },
    )
}

@Composable
fun ProfileEditSheet(
    state: MochiSheetState,
    userProfile: LocalUserProfile,
    onDismiss: () -> Unit,
    onSave: (displayName: String, subtitle: String, onComplete: () -> Unit) -> Unit,
) {
    val initialName = userProfile.displayName.takeIf { it.isNotBlank() } ?: stringResource(R.string.profile_default_user)
    val initialSubtitle = userProfile.subtitle.takeIf { it.isNotBlank() } ?: LocalUserProfile.DEFAULT_SUBTITLE
    var nameInput by remember(userProfile.displayName) { mutableStateOf(initialName) }
    var subtitleInput by remember(userProfile.subtitle) { mutableStateOf(initialSubtitle) }

    LedgerFormSheet(
        state = state,
        title = stringResource(R.string.profile_edit_title),
        onDismiss = onDismiss,
        primaryLabel = stringResource(R.string.action_save),
        primaryTestTag = "profile_save_button",
        onPrimary = { onSave(nameInput, subtitleInput) { state.hide() } },
    ) {
        MochiListSection(header = "账本资料") {
            MochiListTextFieldRow(
                value = nameInput,
                onValueChange = { if (it.length <= 24) nameInput = it },
                label = "名称",
                placeholder = LocalUserProfile.DEFAULT_DISPLAY_NAME,
                modifier = Modifier.testTag("profile_name_input"),
            )
            MochiListTextFieldRow(
                value = subtitleInput,
                onValueChange = { if (it.length <= 48) subtitleInput = it },
                label = "签名",
                placeholder = LocalUserProfile.DEFAULT_SUBTITLE,
            )
        }
    }
}
