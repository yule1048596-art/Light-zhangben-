package com.example.ui.components

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BackupRestoreMode
import com.example.data.BillImportPreview
import com.example.data.LedgerBackupPreview
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionType
import com.example.ui.DataTransferUiState
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import ui.feice.mochi.theme.prominent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val RouteHub = "transfer.hub"
private const val RouteBackupPreview = "transfer.json_preview"
private const val RouteBillPreview = "transfer.bill_preview"

@Composable
fun DataTransferSheet(
    state: MochiSheetState,
    transferState: DataTransferUiState,
    totalRecordCount: Int,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    onDismiss: () -> Unit,
    onExportBackup: (ContentResolver, Uri) -> Unit,
    onExportCsv: (ContentResolver, Uri) -> Unit,
    onInspectBackup: (ContentResolver, Uri, String, () -> Unit) -> Unit,
    onConfirmRestoreBackup: (BackupRestoreMode, () -> Unit) -> Unit,
    onInspectBillCsv: (ContentResolver, Uri, String, () -> Unit) -> Unit,
    onConfirmImportBillCsv: (String, () -> Unit) -> Unit,
    onClearPending: () -> Unit,
) {
    val context = LocalContext.current
    val sheetNav = rememberMochiNavigator(RouteHub)

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) onExportBackup(context.contentResolver, uri) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) onExportCsv(context.contentResolver, uri) }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = queryFileName(context.contentResolver, uri) ?: "轻账本备份"
            onInspectBackup(context.contentResolver, uri, name) { sheetNav.push(RouteBackupPreview) }
        }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = queryFileName(context.contentResolver, uri) ?: "bills.csv"
            onInspectBillCsv(context.contentResolver, uri, name) { sheetNav.push(RouteBillPreview) }
        }
    }

    // Clean up pending preview only after returning to Hub (handles both back button and system predictive back cleanly).
    LaunchedEffect(sheetNav.current) {
        if (sheetNav.current == RouteHub && (transferState.pendingBackup != null || transferState.pendingBillImport != null)) {
            delay(320)
            if (sheetNav.current == RouteHub) onClearPending()
        }
    }

    MochiSheet(state = state, navigator = sheetNav, onDismiss = onDismiss) {
        MochiNavHost(
            navigator = sheetNav,
            spec = MochiNavDefaults.spec(pushBackdrop = MochiDefaults.sheetBackground()),
            modifier = Modifier.fillMaxSize(),
        ) { route ->
            when (route) {
                RouteHub -> DataTransferHubRoute(
                    totalRecordCount = totalRecordCount,
                    isBusy = transferState.isBusy,
                    onClose = { state.hide() },
                    onExportBackup = {
                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                        exportBackupLauncher.launch("qingledger_backup_$stamp.zip")
                    },
                    onImportBackup = { openBackupLauncher.launch(arrayOf("application/zip", "application/json", "text/plain", "*/*")) },
                    onExportCsv = {
                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                        exportCsvLauncher.launch("qingledger_bills_$stamp.csv")
                    },
                    onImportBillCsv = {
                        openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                    },
                )
                RouteBackupPreview -> {
                    val preview = transferState.pendingBackup
                    if (preview != null) {
                        LedgerBackupPreviewRoute(
                            preview = preview,
                            isBusy = transferState.isBusy,
                            onBack = { sheetNav.pop() },
                            onConfirm = { mode -> onConfirmRestoreBackup(mode) { sheetNav.pop() } },
                        )
                    } else {
                        MochiSheetScaffold(
                            header = { MochiSheetHeader(title = "备份文件预览", navigationIcon = { MochiBackButton(onClick = { sheetNav.pop() }) }) },
                        ) {}
                    }
                }
                RouteBillPreview -> {
                    val preview = transferState.pendingBillImport
                    if (preview != null) {
                        BillImportPreviewRoute(
                            preview = preview,
                            customCategories = customCategories,
                            accountNames = accountNames,
                            isBusy = transferState.isBusy,
                            onBack = { sheetNav.pop() },
                            onConfirm = { fallbackAccount -> onConfirmImportBillCsv(fallbackAccount) { sheetNav.pop() } },
                        )
                    } else {
                        MochiSheetScaffold(
                            header = { MochiSheetHeader(title = "账单导入预览", navigationIcon = { MochiBackButton(onClick = { sheetNav.pop() }) }) },
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun DataTransferHubRoute(
    totalRecordCount: Int,
    isBusy: Boolean,
    onClose: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCsv: () -> Unit,
    onImportBillCsv: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = "备份与账单导入",
                navigationIcon = {
                    MochiBarIconButton(onClick = onClose, navId = "transfer.leading", contentKey = "close") {
                        MochiLucideIcon("x", tint = cs.onSurface, optical = false, contentDescription = "关闭")
                    }
                },
            )
        },
    ) {
        MochiListSection(
            header = "本地备份与导出",
            footer = "当前本机共有 $totalRecordCount 笔账单。备份文件仅保存至你选择的目录，不经由任何服务器。",
        ) {
            MochiListRow(
                title = "导出完整备份（ZIP）",
                subtitle = "包含账本、手记和照片，未加密，请妥善保管",
                leading = { MochiLucideIcon("database-backup", tint = cs.primary, size = 20.dp) },
                chevron = true,
                enabled = !isBusy,
                onClick = onExportBackup,
                modifier = Modifier.testTag("transfer_export_json"),
            )
            MochiListRow(
                title = "从 ZIP 或旧版 JSON 恢复",
                subtitle = "支持合并或覆盖，旧版 JSON 不含照片文件",
                leading = { MochiLucideIcon("hard-drive-upload", tint = cs.primary, size = 20.dp) },
                chevron = true,
                enabled = !isBusy,
                onClick = onImportBackup,
                modifier = Modifier.testTag("transfer_import_json"),
            )
            MochiListRow(
                title = "导出账单表格（CSV）",
                subtitle = "兼容 Excel 与 WPS，无中文乱码",
                leading = { MochiLucideIcon("download", tint = cs.primary, size = 20.dp) },
                chevron = true,
                enabled = !isBusy,
                onClick = onExportCsv,
                modifier = Modifier.testTag("transfer_export_csv"),
            )
        }
        MochiListSection(
            header = "第三方账单导入",
            footer = "微信：服务 → 钱包 → 账单 → 常见问题 → 下载账单\n支付宝：我的 → 账单 → 右上角 → 开具交易流水证明",
        ) {
            MochiListRow(
                title = "导入微信 / 支付宝账单 CSV",
                subtitle = "自动识别编码、匹配分类并按订单号去重",
                leading = { MochiLucideIcon("file-up", tint = cs.primary, size = 20.dp) },
                chevron = true,
                enabled = !isBusy,
                onClick = onImportBillCsv,
                modifier = Modifier.testTag("transfer_import_csv"),
            )
        }
    }
}

@Composable
private fun LedgerBackupPreviewRoute(
    preview: LedgerBackupPreview,
    isBusy: Boolean,
    onBack: () -> Unit,
    onConfirm: (BackupRestoreMode) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    var selectedMode by remember { mutableStateOf(BackupRestoreMode.MERGE) }
    var showReplaceConfirm by remember { mutableStateOf(false) }
    val snap = preview.snapshot
    val exportedText = remember(snap.exportedAtMillis) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(snap.exportedAtMillis))
    }

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = "备份文件预览",
                navigationIcon = { MochiBackButton(onClick = onBack) },
                actions = {
                    MochiBarButton(
                        text = if (selectedMode == BackupRestoreMode.REPLACE) "覆盖恢复" else "合并导入",
                        enabled = !isBusy,
                        onClick = {
                            if (selectedMode == BackupRestoreMode.REPLACE) {
                                showReplaceConfirm = true
                            } else {
                                onConfirm(BackupRestoreMode.MERGE)
                            }
                        },
                        modifier = Modifier.testTag("json_restore_confirm_button"),
                    )
                },
            )
        },
    ) {
        MochiSegmentedControl(
            items = persistentListOf(BackupRestoreMode.MERGE.label, BackupRestoreMode.REPLACE.label),
            selectedIndex = if (selectedMode == BackupRestoreMode.MERGE) 0 else 1,
            onSelect = { idx ->
                selectedMode = if (idx == 0) BackupRestoreMode.MERGE else BackupRestoreMode.REPLACE
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = if (selectedMode == BackupRestoreMode.MERGE) {
                "合并导入会保留本机已有账单、预算与账户，仅补充新增记录并自动跳过重复项。"
            } else {
                "覆盖恢复会替换本机账本，同时清理不再被引用的旧照片。"
            },
            style = MochiTheme.textStyles.footnote,
            color = if (selectedMode == BackupRestoreMode.REPLACE) cs.error else cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        MochiListSection(header = "备份内容（${preview.fileName}）") {
            MochiListRow(title = "备份时间", value = exportedText)
            MochiListRow(
                title = "记忆照片",
                value = if (preview.archive != null) "${preview.photoCount} 张" else "旧版 JSON，仅引用本机照片",
            )
            if (preview.missingPhotos > 0) {
                Text("有 ${preview.missingPhotos} 张照片在本机找不到，恢复时将移除这些失效引用。", color = cs.error)
            }
            MochiListRow(
                title = "账单记录",
                value = if (selectedMode == BackupRestoreMode.MERGE) {
                    "${snap.transactions.size} 笔（新增 ${preview.newTransactionCount} 笔）"
                } else {
                    "${snap.transactions.size} 笔"
                },
            )
            if (selectedMode == BackupRestoreMode.MERGE && preview.duplicateTransactionCount > 0) {
                MochiListRow(title = "重复自动跳过", value = "${preview.duplicateTransactionCount} 笔")
            }
            MochiListRow(title = "账户与预算", value = "${snap.accounts.size} 账户 / ${snap.monthlyBudgets.size + snap.categoryBudgets.size} 预算")
            MochiListRow(title = "分类与周期", value = "${snap.customCategories.size} 分类 / ${snap.recurringRules.size} 周期")
        }
    }

    LedgerConfirmDialog(
        visible = showReplaceConfirm,
        title = "确认覆盖本机全部数据？",
        body = "本机现有账单、预算、账户、分类及不再引用的照片将被清空，并替换为「${preview.fileName}」中的 ${snap.transactions.size} 笔记录。",
        confirmLabel = "覆盖恢复",
        destructive = true,
        iconName = "triangle-exclamation-point",
        onConfirm = {
            showReplaceConfirm = false
            onConfirm(BackupRestoreMode.REPLACE)
        },
        onDismiss = { showReplaceConfirm = false },
    )
}

@Composable
private fun BillImportPreviewRoute(
    preview: BillImportPreview,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val sem = LocalLedgerColors.current
    val fallbackOptions = remember(accountNames, preview.defaultAccountName) {
        (listOf(preview.defaultAccountName) + accountNames).distinct()
    }
    var selectedFallback by remember(preview) { mutableStateOf(preview.defaultAccountName) }
    val newItems = remember(preview) { preview.newItems }
    val sampleItems = remember(newItems) { newItems.take(10) }

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = preview.source.label,
                navigationIcon = { MochiBackButton(onClick = onBack) },
                actions = {
                    MochiBarButton(
                        text = if (newItems.isEmpty()) "无新增" else "导入 ${newItems.size} 笔",
                        enabled = !isBusy && newItems.isNotEmpty(),
                        onClick = { onConfirm(selectedFallback) },
                        modifier = Modifier.testTag("bill_import_confirm_button"),
                    )
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(
                text = "待导入 ${newItems.size} 笔新账单",
                style = MochiTheme.textStyles.titleLarge.prominent(),
                color = cs.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(
                    text = "支出 ${LedgerFormatters.formatYuan(preview.newExpenseCents)}",
                    style = MochiTheme.textStyles.subhead.tabular(),
                    color = sem.expense,
                )
                Text(
                    text = "收入 ${LedgerFormatters.formatYuan(preview.newIncomeCents)}",
                    style = MochiTheme.textStyles.subhead.tabular(),
                    color = sem.income,
                )
            }
            if (preview.duplicateCount > 0 || preview.totalSkippedNonDuplicate > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "已去重跳过 ${preview.duplicateCount} 笔，自动忽略中性/失败记录 ${preview.totalSkippedNonDuplicate} 笔",
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "默认入账账户（未识别支付方式时使用）",
                style = MochiTheme.textStyles.footnote.emphasized(),
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
                fallbackOptions.forEach { acc ->
                    MochiChip(
                        selected = acc == selectedFallback,
                        onClick = { selectedFallback = acc },
                        label = acc,
                    )
                }
            }
        }

        if (sampleItems.isNotEmpty()) {
            MochiListSection(
                header = "账单预览（前 ${sampleItems.size} 笔）",
                footer = if (newItems.size > sampleItems.size) {
                    "其余 ${newItems.size - sampleItems.size} 笔将按相同规则自动匹配分类并导入。"
                } else null,
            ) {
                sampleItems.forEach { item ->
                    val cat = LedgerCatalog.findCategory(item.categoryId, item.type, customCategories)
                    val accountLabel = item.detectedAccountName ?: selectedFallback
                    val dateLabel = "${LedgerDateUtils.dayKey(item.occurredAtMillis)} $accountLabel"
                    val amountColor = when (item.type) {
                        TransactionType.EXPENSE -> sem.expense
                        TransactionType.INCOME -> sem.income
                        TransactionType.TRANSFER -> sem.transfer
                    }
                    val amountText = when (item.type) {
                        TransactionType.EXPENSE -> "-${LedgerFormatters.formatYuan(item.amountCents)}"
                        TransactionType.INCOME -> "+${LedgerFormatters.formatYuan(item.amountCents)}"
                        TransactionType.TRANSFER -> LedgerFormatters.formatYuan(item.amountCents)
                    }
                    MochiListRow(
                        title = item.note.ifBlank { cat.name },
                        subtitle = "${cat.name} $dateLabel",
                        leading = { LedgerIconBadge(iconName = cat.iconName, size = 34.dp, iconSize = 18.dp) },
                        trailing = {
                            Text(
                                text = amountText,
                                style = MochiTheme.textStyles.body.emphasized().tabular(),
                                color = amountColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun queryFileName(resolver: ContentResolver, uri: Uri): String? =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
