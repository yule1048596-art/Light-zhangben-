package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerRepository
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.local.LedgerDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.ui.components.AccountEditorDialog
import com.example.ui.components.AddTransactionSheet
import com.example.ui.components.BudgetDialog
import com.example.ui.components.CategoryBudgetDialog
import com.example.ui.components.CategoryManagerSheet
import com.example.ui.components.RecurringRuleDialog
import com.example.ui.screens.AssetsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.ProfileEditSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatsScreen
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiFloatingActionButton
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.MochiToolbarScaffold
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.LocalMochiBottomBarInset
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState

private sealed interface ActiveSheet {
    val isLarge: Boolean

    data class AddTx(val editing: TransactionRecord?, val initialType: TransactionType) : ActiveSheet {
        override val isLarge: Boolean = true
    }
    data object MonthlyBudget : ActiveSheet { override val isLarge: Boolean = false }
    data class CategoryBudget(val editing: CategoryBudgetProgress?) : ActiveSheet { override val isLarge: Boolean = false }
    data class Account(val editing: AccountSummary?) : ActiveSheet { override val isLarge: Boolean = false }
    data class Recurring(val editing: RecurringRuleRecord?) : ActiveSheet { override val isLarge: Boolean = true }
    data object CategoryManager : ActiveSheet { override val isLarge: Boolean = true }
    data object ProfileEdit : ActiveSheet { override val isLarge: Boolean = false }
}

@Composable
fun MainAppShell() {
    val viewModel: LedgerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing from CreationExtras" }
                val dao = LedgerDatabase.getInstance(app).ledgerDao()
                LedgerViewModel(LedgerRepository(dao), LedgerExtendedRepository(dao), UserPreferencesRepository(app))
            }
        }
    )

    val state by viewModel.dashboardState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val tabState = rememberMochiTabScaffoldState()
    val toastState = rememberMochiToastState()
    val largeSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
    val mediumSheetState = rememberMochiSheetState()
    var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }

    val accountNames = remember(state.accountSummaries) {
        state.accountSummaries.map { it.name }.ifEmpty { LedgerCatalog.accounts }
    }
    val allExpenseCategories = remember(state.customCategories) {
        LedgerCatalog.categoriesFor(TransactionType.EXPENSE, state.customCategories)
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            toastState.show(title = message)
        }
    }

    LaunchedEffect(activeSheet) {
        val sheet = activeSheet ?: return@LaunchedEffect
        if (sheet.isLarge) largeSheetState.show() else mediumSheetState.show()
    }

    val tabs = remember {
        persistentListOf(
            MochiTabItem(
                label = "账单",
                selectedIcon = { tint -> MochiLucideIcon("receipt-text", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("receipt-text", tint = tint) },
            MochiTabItem(
                label = "统计",
                selectedIcon = { tint -> MochiLucideIcon("chart-pie", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("chart-pie", tint = tint) },
            MochiTabItem(
                label = "资产",
                selectedIcon = { tint -> MochiLucideIcon("wallet", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("wallet", tint = tint) },
            MochiTabItem(
                label = "我的",
                selectedIcon = { tint -> MochiLucideIcon("user", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("user", tint = tint) },
        )
    }

    val backdropSheet = if (activeSheet?.isLarge == true || largeSheetState.isVisible) largeSheetState else mediumSheetState

    Box(modifier = Modifier.fillMaxSize()) {
        MochiTabScaffold(
            items = tabs,
            state = tabState,
            modifier = Modifier.fillMaxSize().mochiSheetBackdrop(backdropSheet),
        ) { index ->
            when (index) {
                0 -> MochiToolbarScaffold(
                    toolbar = {
                        val bottomInset = LocalMochiBottomBarInset.current
                        MochiFloatingActionButton(
                            onClick = { activeSheet = ActiveSheet.AddTx(null, TransactionType.EXPENSE) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = bottomInset + 12.dp)
                                .testTag("fab_add_transaction"),
                        ) {
                            MochiLucideIcon(
                                name = "plus",
                                optical = false,
                                size = MochiButtonDefaults.IconGlyphFloating,
                                contentDescription = stringResource(R.string.action_add_record),
                            )
                        }
                    },
                ) {
                    LedgerScreen(
                        state = state,
                        onShiftMonth = viewModel::shiftMonth,
                        onSelectCalendarDay = viewModel::selectCalendarDay,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onFilterTypeChange = viewModel::setFilterType,
                        onOpenBudgetDialog = { activeSheet = ActiveSheet.MonthlyBudget },
                        onPostAllDueRecurring = viewModel::postAllDueRecurringRules,
                        onAddClick = { activeSheet = ActiveSheet.AddTx(null, TransactionType.EXPENSE) },
                        onEditTransaction = { rec -> activeSheet = ActiveSheet.AddTx(rec, rec.resolvedType()) },
                        onSwipeDeleteTransaction = { rec ->
                            viewModel.deleteTransaction(rec.id) {
                                toastState.showUndo(title = "已删除账单", actionLabel = "撤销") {
                                    viewModel.restoreTransaction(rec)
                                }
                            }
                        },
                    )
                }

                1 -> StatsScreen(
                    state = state,
                    onShiftMonth = viewModel::shiftMonth,
                    onShiftYear = viewModel::shiftYear,
                    onStatsTypeChange = viewModel::setStatsType,
                    onAddCategoryBudget = { activeSheet = ActiveSheet.CategoryBudget(null) },
                    onEditCategoryBudget = { item -> activeSheet = ActiveSheet.CategoryBudget(item) },
                )

                2 -> AssetsScreen(
                    state = state,
                    onAddAccount = { activeSheet = ActiveSheet.Account(null) },
                    onEditAccount = { acc -> activeSheet = ActiveSheet.Account(acc) },
                    onTransferClick = { activeSheet = ActiveSheet.AddTx(null, TransactionType.TRANSFER) },
                    onAddRecurring = { activeSheet = ActiveSheet.Recurring(null) },
                    onEditRecurring = { rule -> activeSheet = ActiveSheet.Recurring(rule) },
                    onToggleRecurringActive = viewModel::toggleRecurringRuleActive,
                    onPostRecurringNow = viewModel::postRecurringRuleNow,
                    onPostAllDueRecurring = viewModel::postAllDueRecurringRules,
                )

                else -> ProfileScreen(
                    userProfile = userProfile,
                    state = state,
                    onOpenEditProfile = { activeSheet = ActiveSheet.ProfileEdit },
                    onUpdateThemeMode = viewModel::updateThemeMode,
                    onUpdatePureBlackDark = viewModel::updatePureBlackDark,
                    onUpdateLiquidGlass = viewModel::updateLiquidGlass,
                    onOpenBudgetDialog = { activeSheet = ActiveSheet.MonthlyBudget },
                    onOpenCategoryManager = { activeSheet = ActiveSheet.CategoryManager },
                    onOpenCategoryBudgetDialog = { activeSheet = ActiveSheet.CategoryBudget(null) },
                    onClearAllData = { viewModel.clearAllLocalData() },
                )
            }
        }

        when (val sheet = activeSheet) {
            is ActiveSheet.AddTx -> AddTransactionSheet(
                state = largeSheetState,
                editingRecord = sheet.editing,
                initialType = sheet.initialType,
                customCategories = state.customCategories,
                accountNames = accountNames,
                defaultAccountName = userProfile.lastUsedAccount,
                isSaving = isSaving,
                onDismiss = { activeSheet = null },
                onSave = { id, type, amount, catId, note, acc, ts, toAcc ->
                    viewModel.saveTransaction(id, type, amount, catId, note, acc, ts, toAcc) {}
                },
                onDelete = sheet.editing?.let { rec -> { id -> viewModel.deleteTransaction(id) {} } },
            )
            ActiveSheet.MonthlyBudget -> BudgetDialog(
                state = mediumSheetState,
                yearMonth = state.selectedMonth,
                currentLimitCents = state.monthlyBudgetLimitCents,
                onDismiss = { activeSheet = null },
                onSave = { viewModel.saveMonthlyBudget(it) {} },
                onClear = { viewModel.clearMonthlyBudget {} },
            )
            is ActiveSheet.CategoryBudget -> CategoryBudgetDialog(
                state = mediumSheetState,
                expenseCategories = allExpenseCategories,
                editingBudget = sheet.editing,
                onDismiss = { activeSheet = null },
                onSave = { catId, cents -> viewModel.saveCategoryBudget(catId, cents) {} },
                onDelete = sheet.editing?.let { item -> { docId -> viewModel.deleteCategoryBudget(docId) {} } },
            )
            is ActiveSheet.Account -> AccountEditorDialog(
                state = mediumSheetState,
                editingAccount = sheet.editing,
                onDismiss = { activeSheet = null },
                onSave = { docId, name, type, initCents, hex ->
                    viewModel.saveAccount(docId, name, type, initCents, hex) {}
                },
                onDelete = sheet.editing?.let { acc -> { docId -> viewModel.deleteAccount(docId) {} } },
            )
            is ActiveSheet.Recurring -> RecurringRuleDialog(
                state = largeSheetState,
                editingRule = sheet.editing,
                customCategories = state.customCategories,
                accountNames = accountNames,
                onDismiss = { activeSheet = null },
                onSave = { id, title, type, cents, catId, acc, note, freq, day, active ->
                    viewModel.saveRecurringRule(id, title, type, cents, catId, acc, note, freq, day, active) {}
                },
                onDelete = sheet.editing?.let { rule -> { id -> viewModel.deleteRecurringRule(id) {} } },
            )
            ActiveSheet.CategoryManager -> CategoryManagerSheet(
                state = largeSheetState,
                customCategories = state.customCategories,
                onDismiss = { activeSheet = null },
                onSaveCategory = { id, name, type, iconKey, hex ->
                    viewModel.saveCustomCategory(id, name, type, iconKey, hex) {}
                },
                onDeleteCategory = { viewModel.deleteCustomCategory(it) {} },
            )
            ActiveSheet.ProfileEdit -> ProfileEditSheet(
                state = mediumSheetState,
                userProfile = userProfile,
                onDismiss = { activeSheet = null },
                onSave = { name, subtitle -> viewModel.updateUserProfile(name, subtitle) {} },
            )
            null -> Unit
        }

        MochiToastHost(state = toastState)
    }
}
