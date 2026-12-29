package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.data.RecurringFrequency
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionType
import com.example.ui.theme.LocalLedgerColors
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

private const val RouteList = "recurring.list"
private const val RouteEditor = "recurring.editor"
private const val PrimaryNavId = "recurring.primary"

private data class FixedExpenseTemplate(
    val title: String,
    val iconName: String,
    val type: TransactionType,
    val categoryId: String,
)

private val FixedTemplates: List<FixedExpenseTemplate> = listOf(
    FixedExpenseTemplate("房租", "house", TransactionType.EXPENSE, "housing"),
    FixedExpenseTemplate("AI 订阅", "sparkles", TransactionType.EXPENSE, "education"),
    FixedExpenseTemplate("手机话费", "smartphone", TransactionType.EXPENSE, "other_expense"),
    FixedExpenseTemplate("宽带网费", "wifi", TransactionType.EXPENSE, "housing"),
    FixedExpenseTemplate("水电燃气", "zap", TransactionType.EXPENSE, "housing"),
    FixedExpenseTemplate("影音会员", "clapperboard", TransactionType.EXPENSE, "entertainment"),
    FixedExpenseTemplate("通勤月卡", "bus", TransactionType.EXPENSE, "transport"),
    FixedExpenseTemplate("月薪工资", "wallet", TransactionType.INCOME, "salary"),
)

@Composable
private fun FixedTemplateGrid(
    onSelect: (FixedExpenseTemplate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 14.dp),
    ) {
        FixedTemplates.chunked(4).forEach { rowTemplates ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowTemplates.forEach { tpl ->
                    LedgerIconTile(
                        iconName = tpl.iconName,
                        label = tpl.title,
                        selected = false,
                        onClick = { onSelect(tpl) },
                        badgeSize = 44.dp,
                        iconSize = 20.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(4 - rowTemplates.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun RecurringManagerSheet(
    state: MochiSheetState,
    initialEditingRule: RecurringRuleRecord?,
    rules: List<RecurringRuleRecord>,
    dueManualRules: List<RecurringRuleRecord>,
    monthlyFixedExpenseCents: Long,
    monthlyFixedIncomeCents: Long,
    postedFixedExpenseThisMonthCents: Long,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    onDismiss: () -> Unit,
    onSaveRule: (
        existingId: String?,
        title: String,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        accountName: String,
        note: String,
        frequency: RecurringFrequency,
        dayOfPeriod: Int,
        active: Boolean,
        autoPost: Boolean,
        postCurrentPeriodNow: Boolean,
        onDone: () -> Unit,
    ) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onPostNow: (RecurringRuleRecord) -> Unit,
    onPostAllDue: () -> Unit,
    onDeleteRule: (String, () -> Unit) -> Unit,
) {
    val sheetNav = rememberMochiNavigator(if (initialEditingRule != null) RouteEditor else RouteList)
    var editingRule by remember(initialEditingRule) { mutableStateOf(initialEditingRule) }
    var selectedTemplate by remember(initialEditingRule) { mutableStateOf<FixedExpenseTemplate?>(null) }
    var pushedFromList by remember(initialEditingRule) { mutableStateOf(false) }

    MochiSheet(state = state, navigator = sheetNav, onDismiss = onDismiss) {
        MochiNavHost(
            navigator = sheetNav,
            spec = MochiNavDefaults.spec(pushBackdrop = MochiDefaults.sheetBackground()),
            modifier = Modifier.fillMaxSize(),
        ) { route ->
            when (route) {
                RouteList -> RecurringListRoute(
                    rules = rules,
                    dueManualRules = dueManualRules,
                    monthlyFixedExpenseCents = monthlyFixedExpenseCents,
                    monthlyFixedIncomeCents = monthlyFixedIncomeCents,
                    postedFixedExpenseThisMonthCents = postedFixedExpenseThisMonthCents,
                    customCategories = customCategories,
                    onClose = { state.hide() },
                    onAdd = { template ->
                        editingRule = null
                        selectedTemplate = template
                        pushedFromList = true
                        sheetNav.push(RouteEditor)
                    },
                    onEdit = { rule ->
                        editingRule = rule
                        selectedTemplate = null
                        pushedFromList = true
                        sheetNav.push(RouteEditor)
                    },
                    onToggleActive = onToggleActive,
                    onPostNow = onPostNow,
                    onPostAllDue = onPostAllDue,
                )

                RouteEditor -> RecurringEditorRoute(
                    editingRule = editingRule,
                    initialTemplate = selectedTemplate,
                    customCategories = customCategories,
                    accountNames = accountNames,
                    onBack = {
                        if (pushedFromList) sheetNav.pop() else state.hide()
                    },
                    onSave = { id, title, type, cents, catId, acc, note, freq, day, active, autoPost, postNow ->
                        onSaveRule(id, title, type, cents, catId, acc, note, freq, day, active, autoPost, postNow) {
                            if (pushedFromList) sheetNav.pop() else state.hide()
                        }
                    },
                    onDelete = { id ->
                        onDeleteRule(id) {
                            if (pushedFromList) sheetNav.pop() else state.hide()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RecurringListRoute(
    rules: List<RecurringRuleRecord>,
    dueManualRules: List<RecurringRuleRecord>,
    monthlyFixedExpenseCents: Long,
    monthlyFixedIncomeCents: Long,
    postedFixedExpenseThisMonthCents: Long,
    customCategories: List<LedgerCategory>,
    onClose: () -> Unit,
    onAdd: (FixedExpenseTemplate?) -> Unit,
    onEdit: (RecurringRuleRecord) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onPostNow: (RecurringRuleRecord) -> Unit,
    onPostAllDue: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val activeCount = rules.count { it.active }
    val remainingExpenseCents = (monthlyFixedExpenseCents - postedFixedExpenseThisMonthCents).coerceAtLeast(0L)
    val nowMillis = System.currentTimeMillis()

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = stringResource(R.string.recurring_section_title),
                navigationIcon = {
                    MochiBarIconButton(onClick = onClose, navId = "recurring.leading", contentKey = "close") {
                        MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    MochiBarIconButton(
                        onClick = { onAdd(null) },
                        navId = PrimaryNavId,
                        contentKey = "plus",
                        modifier = Modifier.testTag("recurring_top_add_button"),
                    ) {
                        MochiLucideIcon("plus", optical = false, contentDescription = stringResource(R.string.recurring_dialog_add))
                    }
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("每月固定支出", style = MochiTheme.textStyles.subhead, color = cs.onSurfaceVariant)
                Text("${activeCount} 项启用", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(4.dp))
            LedgerAmountCounter(cents = monthlyFixedExpenseCents, style = MochiTheme.textStyles.displaySmall, color = cs.onSurface)
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column {
                    Text("本月已入账", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    LedgerAmountCounter(postedFixedExpenseThisMonthCents, style = MochiTheme.textStyles.titleMedium, color = cs.onSurface)
                }
                Column {
                    Text("本月剩余待扣", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    LedgerAmountCounter(
                        remainingExpenseCents,
                        style = MochiTheme.textStyles.titleMedium,
                        color = if (remainingExpenseCents > 0L) semantic.expense else cs.onSurface,
                    )
                }
                if (monthlyFixedIncomeCents > 0L) {
                    Column {
                        Text("每月固定收入", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))
                        LedgerAmountCounter(monthlyFixedIncomeCents, style = MochiTheme.textStyles.titleMedium, color = semantic.income)
                    }
                }
            }
        }

        if (dueManualRules.isNotEmpty()) {
            MochiListSection {
                MochiListButton(
                    text = "一键入账（${dueManualRules.size} 笔待确认）",
                    onClick = onPostAllDue,
                    modifier = Modifier.testTag("recurring_sheet_post_all_due"),
                )
            }
        }

        if (rules.isEmpty()) {
            MochiListSection(
                header = "常用固定费用",
            ) {
                FixedTemplateGrid(
                    onSelect = onAdd,
                    modifier = Modifier.mochiListDivider(16.dp),
                )
                MochiListButton(
                    text = stringResource(R.string.recurring_dialog_add),
                    onClick = { onAdd(null) },
                    centered = true,
                    modifier = Modifier.testTag("recurring_empty_add_button"),
                )
            }
        } else {
            MochiListSection(header = "全部固定费用（${rules.size}）") {
                rules.forEach { rule ->
                    key(rule.id) {
                        val type = rule.resolvedType()
                        val cat = LedgerCatalog.findCategory(rule.categoryId, type, customCategories)
                        val isPosted = rule.lastPostedPeriod == LedgerDateUtils.currentPeriodKey(rule.resolvedFrequency(), nowMillis)
                        val isDue = !isPosted && LedgerDateUtils.isRuleDueInCurrentPeriod(rule, nowMillis)
                        val daysLeft = LedgerDateUtils.daysUntilNextBilling(rule, nowMillis)
                        val schedule = LedgerDateUtils.formatRecurringSchedule(rule.resolvedFrequency(), rule.dayOfPeriod.toInt())
                        val modeLabel = if (rule.autoPost) "自动记账" else "手动确认"
                        val amountText = (if (type == TransactionType.INCOME) "+" else "-") + LedgerFormatters.formatYuan(rule.amountCents)
                        val statusLabel = when {
                            !rule.active -> "已暂停"
                            isPosted -> stringResource(R.string.recurring_posted_badge)
                            isDue -> if (rule.autoPost) "今日待扣" else stringResource(R.string.recurring_due_badge)
                            else -> "${daysLeft}天后"
                        }
                        MochiSwipeRow(
                            actions = if (rule.active && !isPosted) {
                                listOf(
                                    MochiSwipeAction(
                                        label = stringResource(R.string.recurring_post_now),
                                        color = semantic.income,
                                        onClick = { onPostNow(rule) },
                                    ),
                                )
                            } else emptyList(),
                        ) {
                            MochiListRow(
                                title = rule.title,
                                subtitle = "$schedule，${rule.accountName}，$modeLabel",
                                value = amountText,
                                leading = { MochiLucideIcon(cat.iconName) },
                                status = { MochiListStatusChip(text = statusLabel) },
                                trailing = {
                                    MochiSwitch(
                                        checked = rule.active,
                                        onCheckedChange = { onToggleActive(rule.id, it) },
                                    )
                                },
                                onClick = { onEdit(rule) },
                            )
                        }
                    }
                }
                MochiListButton(
                    text = stringResource(R.string.recurring_dialog_add),
                    onClick = { onAdd(null) },
                    centered = true,
                    modifier = Modifier.testTag("recurring_list_add_button"),
                )
            }
            MochiListSection(header = "常用固定费用") {
                FixedTemplateGrid(onSelect = onAdd)
            }
        }
    }
}

@Composable
private fun RecurringEditorRoute(
    editingRule: RecurringRuleRecord?,
    initialTemplate: FixedExpenseTemplate?,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    onBack: () -> Unit,
    onSave: (String?, String, TransactionType, Long, String, String, String, RecurringFrequency, Int, Boolean, Boolean, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val isNew = editingRule == null
    var title by remember(editingRule, initialTemplate) { mutableStateOf(editingRule?.title ?: initialTemplate?.title ?: "") }
    var type by remember(editingRule, initialTemplate) {
        val seed = editingRule?.resolvedType()?.takeIf { it != TransactionType.TRANSFER } ?: initialTemplate?.type ?: TransactionType.EXPENSE
        mutableStateOf(seed)
    }
    var amountText by remember(editingRule) {
        mutableStateOf(
            if (editingRule != null && editingRule.amountCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingRule.amountCents).replace(",", "")
            } else ""
        )
    }
    val categoryByType = remember(editingRule, initialTemplate) {
        val expCats = LedgerCatalog.categoriesFor(TransactionType.EXPENSE, customCategories)
        val incCats = LedgerCatalog.categoriesFor(TransactionType.INCOME, customCategories)
        val editCat = editingRule?.categoryId ?: initialTemplate?.categoryId
        val editType = editingRule?.resolvedType() ?: initialTemplate?.type
        mutableStateMapOf<TransactionType, String>().apply {
            put(
                TransactionType.EXPENSE,
                if (editType == TransactionType.EXPENSE && editCat != null && expCats.any { it.id == editCat }) editCat
                else expCats.first().id,
            )
            put(
                TransactionType.INCOME,
                if (editType == TransactionType.INCOME && editCat != null && incCats.any { it.id == editCat }) editCat
                else incCats.first().id,
            )
        }
    }
    val categories = LedgerCatalog.categoriesFor(type, customCategories)
    val categoryId = categoryByType[type]?.takeIf { id -> categories.any { it.id == id } } ?: categories.first().id
    val resolvedAccounts = accountNames.ifEmpty { LedgerCatalog.accounts }
    var accountName by remember(editingRule) {
        val valid = editingRule?.accountName?.takeIf { it in resolvedAccounts }
        mutableStateOf(valid ?: resolvedAccounts.first())
    }
    var frequency by remember(editingRule) { mutableStateOf(editingRule?.resolvedFrequency() ?: RecurringFrequency.MONTHLY) }
    var dayOfPeriod by remember(editingRule) { mutableIntStateOf(editingRule?.dayOfPeriod?.toInt() ?: 1) }
    var autoPost by remember(editingRule) { mutableStateOf(editingRule?.autoPost ?: true) }
    var note by remember(editingRule) { mutableStateOf(editingRule?.note ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val dayReached = isNew && LedgerDateUtils.isDayReachedInCurrentPeriod(frequency, dayOfPeriod)
    val isToday = LedgerDateUtils.isTodayBillingDay(frequency, dayOfPeriod)
    var postCurrentPeriodNow by remember(frequency, dayOfPeriod, isNew) { mutableStateOf(isNew && isToday) }

    val typeLabels = remember { persistentListOf("支出", "收入") }
    val freqLabels = remember { RecurringFrequency.entries.map { it.label }.toImmutableList() }
    val monthDayLabels = remember { (1..31).map { "${it}日" }.toImmutableList() }
    val catRowState = rememberLazyListState()
    LaunchedEffect(type) { catRowState.scrollToItem(0) }

    MochiSheetScaffold(
        header = {
            MochiSheetHeader(
                title = if (isNew) stringResource(R.string.recurring_dialog_add) else stringResource(R.string.recurring_dialog_edit),
                navigationIcon = { MochiBackButton(onClick = onBack) },
                actions = {
                    MochiBarButton(
                        text = stringResource(R.string.action_save),
                        navId = PrimaryNavId,
                        onClick = {
                            val trimmed = title.trim()
                            val cents = LedgerFormatters.parseYuanToCents(amountText)
                            when {
                                trimmed.isEmpty() -> errorMsg = "请输入费用名称"
                                cents == null -> errorMsg = "请输入大于 0 的有效金额"
                                else -> onSave(
                                    editingRule?.id, trimmed, type, cents, categoryId, accountName, note,
                                    frequency, dayOfPeriod, editingRule?.active ?: true, autoPost, postCurrentPeriodNow,
                                )
                            }
                        },
                        modifier = Modifier.testTag("recurring_save_button"),
                    )
                },
            )
        },
    ) {
        if (isNew) {
            val tplRowState = rememberLazyListState()
            LazyRow(
                state = tplRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .mochiScrollFadeMask(tplRowState, extent = 16.dp, vertical = false),
            ) {
                items(FixedTemplates, key = { it.title }) { tpl ->
                    MochiChip(
                        label = tpl.title,
                        selected = title == tpl.title && type == tpl.type,
                        onClick = {
                            title = tpl.title
                            type = tpl.type
                            categoryByType[tpl.type] = tpl.categoryId
                            errorMsg = null
                        },
                    )
                }
            }
        }
        MochiSegmentedControl(
            selectedIndex = if (type == TransactionType.EXPENSE) 0 else 1,
            onSelect = { val next = if (it == 0) TransactionType.EXPENSE else TransactionType.INCOME; if (type != next) type = next },
            items = typeLabels,
            modifier = Modifier.fillMaxWidth(),
        )
        errorMsg?.let { msg ->
            Text(text = msg, style = MochiTheme.textStyles.footnote, color = cs.error)
        }
        MochiListSection(header = "费用信息") {
            MochiListTextFieldRow(value = title, onValueChange = { if (it.length <= 40) { title = it; errorMsg = null } }, label = "名称", placeholder = "如：房租、AI 订阅、话费", modifier = Modifier.testTag("recurring_title_input"))
            MochiListTextFieldRow(value = amountText, onValueChange = { if (it.length <= 12 && it.all { c -> c.isDigit() || c == '.' }) { amountText = it; errorMsg = null } }, label = "固定金额", placeholder = "0.00", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.testTag("recurring_amount_input"))
            MochiListTextFieldRow(value = note, onValueChange = { if (it.length <= 120) note = it }, label = "备注", placeholder = "选填，记账时写入备注")
        }
        MochiListSection(header = "周期与自动记账") {
            MochiListRow(
                title = "扣款周期",
                trailing = {
                    MochiSegmentedControl(
                        selectedIndex = RecurringFrequency.entries.indexOf(frequency).coerceAtLeast(0),
                        onSelect = { idx ->
                            val next = RecurringFrequency.entries[idx]
                            frequency = next
                            dayOfPeriod = if (next == RecurringFrequency.WEEKLY) dayOfPeriod.coerceIn(1, 7) else dayOfPeriod.coerceIn(1, 31)
                        },
                        items = freqLabels,
                    )
                },
            )
            if (frequency == RecurringFrequency.MONTHLY) {
                MochiListPickerRow(title = "每月扣款日", options = monthDayLabels, selectedIndex = (dayOfPeriod - 1).coerceIn(0, 30), onSelect = { dayOfPeriod = it + 1 })
            }
            MochiListRow(
                title = "到期自动记账",
                subtitle = "到达扣款日打开应用自动写入账单",
                trailing = { MochiSwitch(checked = autoPost, onCheckedChange = { autoPost = it }) },
            )
            if (dayReached) {
                MochiListRow(
                    title = if (frequency == RecurringFrequency.MONTHLY) "本月立即记入" else "本周立即记入",
                    subtitle = if (postCurrentPeriodNow) "保存后立即补记本期 ${dayOfPeriod} 日账单" else "从下个周期起自动记账，避免重复",
                    trailing = { MochiSwitch(checked = postCurrentPeriodNow, onCheckedChange = { postCurrentPeriodNow = it }) },
                )
            }
        }
        if (frequency == RecurringFrequency.WEEKLY) {
            MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
                listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日").forEachIndexed { idx, lbl ->
                    MochiChip(label = lbl, selected = dayOfPeriod == idx + 1, onClick = { dayOfPeriod = idx + 1 })
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MochiListSectionHeader(text = stringResource(R.string.sheet_category_label))
            LazyRow(state = catRowState, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(catRowState, extent = 16.dp, vertical = false)) {
                items(categories, key = { it.id }) { cat ->
                    LedgerIconTile(iconName = cat.iconName, label = cat.name, selected = categoryId == cat.id, onClick = { categoryByType[type] = cat.id }, modifier = Modifier.width(72.dp))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MochiListSectionHeader(text = stringResource(R.string.sheet_account_label))
            MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
                resolvedAccounts.forEach { acc -> MochiChip(label = acc, selected = accountName == acc, onClick = { accountName = acc }) }
            }
        }
        if (editingRule != null) {
            MochiListSection {
                MochiListButton(text = "删除固定费用", onClick = { showDeleteConfirm = true }, destructive = true, centered = true, modifier = Modifier.testTag("recurring_delete_button"))
            }
        }
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingRule != null,
        title = "删除「${editingRule?.title.orEmpty()}」？",
        body = "删除后不再自动记账，历史已记账单会保留。",
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = { showDeleteConfirm = false; editingRule?.let { onDelete(it.id) } },
        onDismiss = { showDeleteConfirm = false },
    )
}
