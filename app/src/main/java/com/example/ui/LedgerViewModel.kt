package com.example.ui

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountRecord
import com.example.data.AccountType
import com.example.data.BackupRestoreMode
import com.example.data.BillImportPreview
import com.example.data.CalendarDaySlot
import com.example.data.CategoryBudgetRecord
import com.example.data.CustomCategoryRecord
import com.example.data.JsonBackupPreview
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDataTransferRepository
import com.example.data.LedgerDateUtils
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerFormatters
import com.example.data.LedgerRepository
import com.example.data.MonthlyBudgetRecord
import com.example.data.RecurringFrequency
import com.example.data.RecurringRuleRecord
import com.example.data.RefundKind
import com.example.data.SpendingHeatmapBuilder
import com.example.data.SpendingHeatmapData
import com.example.data.TransactionRecord
import com.example.data.TransactionRefundRecord
import com.example.data.TransactionType
import com.example.data.WeekStripDay
import com.example.data.local.LocalUserProfile
import com.example.data.local.ThemeMode
import com.example.data.local.UserProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

data class DailyTransactionGroup(
    val dayKey: String,
    val headerLabel: String,
    val expenseCents: Long,
    val incomeCents: Long,
    val items: List<TransactionRecord>,
)

data class CategoryStat(
    val category: LedgerCategory,
    val totalCents: Long,
    val count: Int,
    val share: Float,
)

data class MonthlyTrendPoint(
    val yearMonth: String,
    val label: String,
    val expenseCents: Long,
    val incomeCents: Long,
)

data class CategoryBudgetProgress(
    val docId: String,
    val category: LedgerCategory,
    val limitCents: Long,
    val spentCents: Long,
) {
    val progress: Float get() = if (limitCents > 0L) spentCents.toFloat() / limitCents.toFloat() else 0f
}

data class AccountSummary(
    val docId: String,
    val name: String,
    val accountType: AccountType,
    val colorHex: String,
    val color: Color,
    val initialBalanceCents: Long,
    val currentBalanceCents: Long,
    val persisted: Boolean,
)

data class CalendarDayCellData(
    val slot: CalendarDaySlot,
    val expenseCents: Long,
    val incomeCents: Long,
    val recordCount: Int,
    val heatIntensity: Float,
)

enum class StatsPeriodMode { DAILY, MONTHLY, ANNUAL }

data class DailyReportData(
    val dayKey: String,
    val expenseCents: Long,
    val incomeCents: Long,
    val balanceCents: Long,
    val recordCount: Int,
    val expenseCount: Int,
    val incomeCount: Int,
    val maxSingleExpense: TransactionRecord?,
    val maxSingleIncome: TransactionRecord?,
    val categoryStats: List<CategoryStat>,
    val transactions: List<TransactionRecord>,
    val weekDays: List<WeekStripDay>,
)

data class YearSummaryData(
    val year: Int,
    val recordCount: Int,
    val expenseCents: Long,
    val incomeCents: Long,
)

data class AnnualReportData(
    val year: Int,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val balanceCents: Long,
    val savingsRatePercent: Int?,
    val recordCount: Int,
    val monthlyPoints: List<MonthlyTrendPoint>,
    val categoryStats: List<CategoryStat>,
    val peakExpenseMonth: MonthlyTrendPoint?,
    val bestSavingMonth: MonthlyTrendPoint?,
    val averageMonthlyExpenseCents: Long,
)

data class LedgerDashboardState(
    val selectedMonth: String = LedgerDateUtils.currentYearMonth(),
    val selectedYear: Int = LedgerDateUtils.currentYear(),
    val selectedStatsDayKey: String = LedgerDateUtils.todayKey(),
    val searchQuery: String = "",
    val filterType: TransactionType? = null,
    val statsType: TransactionType = TransactionType.EXPENSE,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val monthlyExpenseCents: Long = 0L,
    val monthlyIncomeCents: Long = 0L,
    val monthlyBalanceCents: Long = 0L,
    val monthlyBudgetLimitCents: Long? = null,
    val dailyGroups: List<DailyTransactionGroup> = emptyList(),
    val monthlyRecordCount: Int = 0,
    val categoryStats: List<CategoryStat> = emptyList(),
    val sixMonthTrend: List<MonthlyTrendPoint> = emptyList(),
    val dailyAverageExpenseCents: Long = 0L,
    val dailyAverageIncomeCents: Long = 0L,
    val maxSingleExpense: TransactionRecord? = null,
    val maxSingleIncome: TransactionRecord? = null,
    val savingsRatePercent: Int? = null,
    val totalRecordCount: Int = 0,
    val totalActiveDays: Int = 0,
    val lifetimeExpenseCents: Long = 0L,
    val lifetimeIncomeCents: Long = 0L,
    // New feature data
    val customCategories: List<LedgerCategory> = emptyList(),
    val accountSummaries: List<AccountSummary> = emptyList(),
    val totalAssetsCents: Long = 0L,
    val totalDebtCents: Long = 0L,
    val netWorthCents: Long = 0L,
    val categoryBudgets: List<CategoryBudgetProgress> = emptyList(),
    val recurringRules: List<RecurringRuleRecord> = emptyList(),
    val dueRecurringRules: List<RecurringRuleRecord> = emptyList(),
    val monthlyFixedExpenseCents: Long = 0L,
    val monthlyFixedIncomeCents: Long = 0L,
    val activeRecurringCount: Int = 0,
    val postedFixedExpenseThisMonthCents: Long = 0L,
    val calendarCells: List<CalendarDayCellData> = emptyList(),
    val selectedCalendarDayKey: String? = null,
    val selectedDayTransactions: List<TransactionRecord> = emptyList(),
    val dailyReport: DailyReportData? = null,
    val annualReport: AnnualReportData? = null,
    val rollingHeatmap: SpendingHeatmapData? = null,
    val annualHeatmap: SpendingHeatmapData? = null,
    val profileExpenseHeatmap: SpendingHeatmapData? = null,
    val monthRecordCounts: Map<String, Int> = emptyMap(),
    val yearSummaries: Map<Int, YearSummaryData> = emptyMap(),
    val transactionsById: Map<String, TransactionRecord> = emptyMap(),
)

private data class FilterInputs(
    val selectedMonth: String,
    val selectedYear: Int,
    val selectedStatsDayKey: String,
    val query: String,
    val filterType: TransactionType?,
    val statsType: TransactionType,
    val selectedCalendarDayKey: String?,
)

private data class ExtendedDataBundle(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val budgets: List<MonthlyBudgetRecord> = emptyList(),
    val categoryBudgets: List<CategoryBudgetRecord> = emptyList(),
    val customCategories: List<CustomCategoryRecord> = emptyList(),
    val accounts: List<AccountRecord> = emptyList(),
    val recurringRules: List<RecurringRuleRecord> = emptyList(),
)

data class DataTransferUiState(
    val isBusy: Boolean = false,
    val pendingJsonBackup: JsonBackupPreview? = null,
    val pendingBillImport: BillImportPreview? = null,
)

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val extendedRepository: LedgerExtendedRepository,
    private val userProfileStore: UserProfileStore,
    private val dataTransferRepository: LedgerDataTransferRepository =
        LedgerDataTransferRepository(repository.dao, userProfileStore),
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(LedgerDateUtils.currentYearMonth())
    private val _selectedYear = MutableStateFlow(LedgerDateUtils.currentYear())
    private val _selectedStatsDayKey = MutableStateFlow(LedgerDateUtils.todayKey())
    private val _searchQuery = MutableStateFlow("")
    private val _filterType = MutableStateFlow<TransactionType?>(null)
    private val _statsType = MutableStateFlow(TransactionType.EXPENSE)
    private val _selectedCalendarDayKey = MutableStateFlow<String?>(LedgerDateUtils.todayKey())

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _transferState = MutableStateFlow(DataTransferUiState())
    val transferState: StateFlow<DataTransferUiState> = _transferState.asStateFlow()

    private val _optimisticRuleActive = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val ruleToggleJobs = mutableMapOf<String, Job>()
    private val autoPostMutex = Mutex()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val userProfile: StateFlow<LocalUserProfile> = userProfileStore.profileFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = LocalUserProfile(),
    )

    private fun <T> Flow<List<T>>.toSafeDataState(label: String): StateFlow<DataLoadState<List<T>>> =
        this.map<List<T>, DataLoadState<List<T>>> { DataLoadState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing $label", error)
                emit(DataLoadState.Error(error.localizedMessage ?: "无法加载$label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataLoadState.Loading,
            )

    private val transactionsState = repository.observeTransactions().toSafeDataState("账单记录")
    private val refundsState = repository.observeTransactionRefunds().toSafeDataState("退款冲抵")
    private val budgetsState = repository.observeBudgets().toSafeDataState("月度预算")
    private val categoryBudgetsState = extendedRepository.observeCategoryBudgets().toSafeDataState("分类预算")
    private val customCategoriesState = extendedRepository.observeCustomCategories().toSafeDataState("自定义分类")
    private val accountsState = extendedRepository.observeAccounts().toSafeDataState("账户列表")
    private val recurringRulesState = extendedRepository.observeRecurringRules().toSafeDataState("固定费用")

    init {
        viewModelScope.launch {
            recurringRulesState.collect { loadState ->
                val rules = (loadState as? DataLoadState.Success)?.data ?: return@collect
                autoPostDueRules(rules)
            }
        }
    }

    private val filterInputsFlow: Flow<FilterInputs> = combine(
        _selectedMonth,
        _selectedYear,
        _selectedStatsDayKey,
        combine(_searchQuery, _filterType) { q, f -> q to f },
        combine(_statsType, _selectedCalendarDayKey) { s, d -> s to d },
    ) { month, year, statsDay, (query, filterType), (statsType, dayKey) ->
        FilterInputs(month, year, statsDay, query, filterType, statsType, dayKey)
    }

    private val extendedBundleFlow: Flow<ExtendedDataBundle> = combine(
        budgetsState,
        categoryBudgetsState,
        customCategoriesState,
        accountsState,
        combine(recurringRulesState, _optimisticRuleActive) { rules, optimistic -> rules to optimistic },
    ) { budgets, catBudgets, customCats, accounts, (rulesState, optimistic) ->
        val allStates = listOf(budgets, catBudgets, customCats, accounts, rulesState)
        val anyLoading = allStates.any { it is DataLoadState.Loading }
        val firstError = allStates.filterIsInstance<DataLoadState.Error>().firstOrNull()?.message
        val resolvedRules = (rulesState as? DataLoadState.Success)?.data.orEmpty().map { rule ->
            val override = optimistic[rule.id]
            if (override != null) rule.copy(active = override) else rule
        }
        ExtendedDataBundle(
            isLoading = anyLoading,
            errorMessage = firstError,
            budgets = (budgets as? DataLoadState.Success)?.data.orEmpty(),
            categoryBudgets = (catBudgets as? DataLoadState.Success)?.data.orEmpty(),
            customCategories = (customCats as? DataLoadState.Success)?.data.orEmpty(),
            accounts = (accounts as? DataLoadState.Success)?.data.orEmpty(),
            recurringRules = resolvedRules,
        )
    }

    val dashboardState: StateFlow<LedgerDashboardState> = combine(
        combine(transactionsState, refundsState) { tx, refunds -> tx to refunds },
        extendedBundleFlow,
        filterInputsFlow,
    ) { (txState, refState), ext, inputs ->
        when {
            txState is DataLoadState.Loading || refState is DataLoadState.Loading || ext.isLoading -> LedgerDashboardState(
                selectedMonth = inputs.selectedMonth,
                selectedYear = inputs.selectedYear,
                selectedStatsDayKey = inputs.selectedStatsDayKey,
                searchQuery = inputs.query,
                filterType = inputs.filterType,
                statsType = inputs.statsType,
                isLoading = true,
            )

            txState is DataLoadState.Error -> LedgerDashboardState(
                selectedMonth = inputs.selectedMonth,
                selectedYear = inputs.selectedYear,
                selectedStatsDayKey = inputs.selectedStatsDayKey,
                searchQuery = inputs.query,
                filterType = inputs.filterType,
                statsType = inputs.statsType,
                isLoading = false,
                errorMessage = txState.message,
            )

            txState is DataLoadState.Success -> {
                val allRefunds = (refState as? DataLoadState.Success)?.data.orEmpty()
                val refundError = (refState as? DataLoadState.Error)?.message
                buildDashboardState(txState.data, allRefunds, ext.copy(errorMessage = ext.errorMessage ?: refundError), inputs)
            }
            else -> LedgerDashboardState(isLoading = true)
        }
    }.flowOn(computationDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LedgerDashboardState(isLoading = true),
        )

    private fun buildDashboardState(
        rawTransactions: List<TransactionRecord>,
        allRefunds: List<TransactionRefundRecord>,
        ext: ExtendedDataBundle,
        inputs: FilterInputs,
    ): LedgerDashboardState {
        val refundsByParent = allRefunds.groupBy { it.parentTransactionId }
        val allTransactions = rawTransactions.map { tx ->
            if (tx.resolvedType() == TransactionType.EXPENSE) {
                val children = refundsByParent[tx.id].orEmpty()
                if (children.isEmpty()) tx
                else tx.copy(refundedCents = children.sumOf { it.amountCents }, refunds = children)
            } else tx
        }
        val transactionsById = allTransactions.associateBy { it.id }

        val customCategories = ext.customCategories.map { it.toLedgerCategory() }
        val monthBudget = ext.budgets.firstOrNull { it.yearMonth == inputs.selectedMonth }?.limitCents

        val monthRecords = allTransactions.filter { it.yearMonth == inputs.selectedMonth }
        val monthExpenses = monthRecords.filter { it.resolvedType() == TransactionType.EXPENSE }
        val monthIncomes = monthRecords.filter { it.resolvedType() == TransactionType.INCOME }

        val monthExpenseCents = monthExpenses.sumOf { it.netAmountCents }
        val monthIncomeCents = monthIncomes.sumOf { it.amountCents }

        val trimmedQuery = inputs.query.trim().lowercase()
        val filteredRecords = monthRecords.filter { rec ->
            val typeOk = inputs.filterType == null || rec.resolvedType() == inputs.filterType
            val queryOk = if (trimmedQuery.isEmpty()) {
                true
            } else {
                val catName = LedgerCatalog.findCategory(rec.categoryId, rec.resolvedType(), customCategories).name
                rec.note.lowercase().contains(trimmedQuery) ||
                    rec.accountName.lowercase().contains(trimmedQuery) ||
                    (rec.toAccountName?.lowercase()?.contains(trimmedQuery) == true) ||
                    catName.lowercase().contains(trimmedQuery) ||
                    rec.refunds.any { ref ->
                        ref.note.lowercase().contains(trimmedQuery) ||
                            ref.resolvedKind().label.lowercase().contains(trimmedQuery) ||
                            ref.accountName.lowercase().contains(trimmedQuery)
                    }
            }
            typeOk && queryOk
        }

        val dailyGroups = filteredRecords
            .groupBy { LedgerDateUtils.dayKey(it.occurredAtMillis) }
            .entries
            .sortedByDescending { it.key }
            .map { (dayKey, items) ->
                DailyTransactionGroup(
                    dayKey = dayKey,
                    headerLabel = LedgerDateUtils.formatDayHeader(items.first().occurredAtMillis),
                    expenseCents = items.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents },
                    incomeCents = items.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
                    items = items,
                )
            }

        // Category breakdown (month)
        val statsRecords = if (inputs.statsType == TransactionType.EXPENSE) monthExpenses else monthIncomes
        val categoryStats = computeCategoryStats(statsRecords, inputs.statsType, customCategories)

        // Category budgets for selected month
        val monthExpenseByCat = monthExpenses.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.netAmountCents } }
        val categoryBudgets = ext.categoryBudgets
            .filter { it.yearMonth == inputs.selectedMonth }
            .map { rec ->
                CategoryBudgetProgress(
                    docId = rec.id,
                    category = LedgerCatalog.findCategory(rec.categoryId, TransactionType.EXPENSE, customCategories),
                    limitCents = rec.limitCents,
                    spentCents = monthExpenseByCat[rec.categoryId] ?: 0L,
                )
            }
            .sortedByDescending { it.progress }

        // 6-month trend
        val sixMonthTrend = (-5..0).map { offset ->
            val ym = LedgerDateUtils.shiftYearMonth(inputs.selectedMonth, offset)
            val recs = allTransactions.filter { it.yearMonth == ym }
            MonthlyTrendPoint(
                yearMonth = ym,
                label = LedgerDateUtils.formatShortMonth(ym),
                expenseCents = recs.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents },
                incomeCents = recs.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
            )
        }

        // Calendar heatmap for selected month
        val monthByDay = monthRecords.groupBy { LedgerDateUtils.dayKey(it.occurredAtMillis) }
        val maxDayExpense = monthByDay.values.maxOfOrNull { list ->
            list.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents }
        }?.coerceAtLeast(1L) ?: 1L
        val calendarCells = LedgerDateUtils.buildCalendarSlots(inputs.selectedMonth).map { slot ->
            val list = slot.dayKey?.let { monthByDay[it] }.orEmpty()
            val exp = list.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents }
            val inc = list.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents }
            CalendarDayCellData(
                slot = slot,
                expenseCents = exp,
                incomeCents = inc,
                recordCount = list.size,
                heatIntensity = if (exp > 0L) (exp.toFloat() / maxDayExpense.toFloat()).coerceIn(0.18f, 1f) else 0f,
            )
        }
        val activeDayKey = inputs.selectedCalendarDayKey
            ?.takeIf { it.startsWith(inputs.selectedMonth) }
            ?: calendarCells.firstOrNull { it.slot.isToday }?.slot?.dayKey
            ?: calendarCells.firstOrNull { it.recordCount > 0 }?.slot?.dayKey
            ?: calendarCells.firstOrNull { it.slot.dayKey != null }?.slot?.dayKey
        val selectedDayTransactions = activeDayKey?.let { monthByDay[it] }.orEmpty()

        // Accounts & Live Balances
        val accountSummaries = computeAccountSummaries(ext.accounts, allTransactions)
        val totalAssets = accountSummaries.filter { it.currentBalanceCents > 0L }.sumOf { it.currentBalanceCents }
        val totalDebt = accountSummaries.filter { it.currentBalanceCents < 0L }.sumOf { -it.currentBalanceCents }

        // Daily report & activity maps across all transactions
        val allByDay = allTransactions.groupBy { LedgerDateUtils.dayKey(it.occurredAtMillis) }
        val dailyReport = computeDailyReport(
            dayKey = inputs.selectedStatsDayKey,
            statsType = inputs.statsType,
            allByDay = allByDay,
            customCategories = customCategories,
        )
        val monthRecordCounts = allTransactions.groupingBy { it.yearMonth }.eachCount()
        val yearSummaries = computeYearSummaries(allTransactions)

        // Annual report
        val annualReport = computeAnnualReport(
            year = inputs.selectedYear,
            statsType = inputs.statsType,
            allTransactions = allTransactions,
            customCategories = customCategories,
        )

        // Daily spending/income contribution heatmaps
        val effectiveStatsType = if (inputs.statsType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
        val statsAmountsByDay = mutableMapOf<String, Long>()
        val statsCountsByDay = mutableMapOf<String, Int>()
        val expenseAmountsByDay = mutableMapOf<String, Long>()
        val expenseCountsByDay = mutableMapOf<String, Int>()
        allByDay.forEach { (dayKey, recs) ->
            var expSum = 0L
            var expCnt = 0
            var activeSum = 0L
            var activeCnt = 0
            recs.forEach { tx ->
                val t = tx.resolvedType()
                val effectiveAmt = if (t == TransactionType.EXPENSE) tx.netAmountCents else tx.amountCents
                if (t == TransactionType.EXPENSE && effectiveAmt > 0L) {
                    expSum += effectiveAmt
                    expCnt += 1
                }
                if (t == effectiveStatsType && effectiveAmt > 0L) {
                    activeSum += effectiveAmt
                    activeCnt += 1
                }
            }
            if (expCnt > 0) {
                expenseAmountsByDay[dayKey] = expSum
                expenseCountsByDay[dayKey] = expCnt
            }
            if (activeCnt > 0) {
                statsAmountsByDay[dayKey] = activeSum
                statsCountsByDay[dayKey] = activeCnt
            }
        }
        val rollingEndDay = resolveHeatmapEndDayForMonth(inputs.selectedMonth)
        val rollingHeatmap = SpendingHeatmapBuilder.buildRolling(
            endDayKey = rollingEndDay,
            weekColumns = 26,
            dailyAmounts = statsAmountsByDay,
            dailyCounts = statsCountsByDay,
        )
        val annualHeatmap = SpendingHeatmapBuilder.buildYear(
            year = inputs.selectedYear,
            dailyAmounts = statsAmountsByDay,
            dailyCounts = statsCountsByDay,
        )
        val profileExpenseHeatmap = SpendingHeatmapBuilder.buildRolling(
            endDayKey = LedgerDateUtils.todayKey(),
            weekColumns = 26,
            dailyAmounts = expenseAmountsByDay,
            dailyCounts = expenseCountsByDay,
        )

        // Recurring / monthly fixed expenses
        val nowMillis = System.currentTimeMillis()
        val sortedRules = ext.recurringRules.sortedWith(
            compareByDescending<RecurringRuleRecord> { it.active }
                .thenBy { it.dayOfPeriod }
        )
        val dueRules = sortedRules.filter { !it.autoPost && LedgerDateUtils.isRuleDueInCurrentPeriod(it, nowMillis) }
        val activeRules = sortedRules.filter { it.active }
        val activeExpenseRules = activeRules.filter { it.resolvedType() == TransactionType.EXPENSE }
        val monthlyFixedExpenseCents = activeExpenseRules.sumOf { LedgerDateUtils.monthlyEquivalentCents(it) }
        val monthlyFixedIncomeCents = activeRules
            .filter { it.resolvedType() == TransactionType.INCOME }
            .sumOf { LedgerDateUtils.monthlyEquivalentCents(it) }
        val postedFixedExpenseThisMonthCents = activeExpenseRules
            .filter { it.lastPostedPeriod == LedgerDateUtils.currentPeriodKey(it.resolvedFrequency(), nowMillis) }
            .sumOf { LedgerDateUtils.monthlyEquivalentCents(it) }

        val daysElapsed = LedgerDateUtils.daysElapsedInMonth(inputs.selectedMonth)
        val dailyAvg = if (daysElapsed > 0) monthExpenseCents / daysElapsed else 0L
        val dailyAvgIncome = if (daysElapsed > 0) monthIncomeCents / daysElapsed else 0L
        val maxExpense = monthExpenses.filter { it.netAmountCents > 0L }.maxByOrNull { it.netAmountCents }
        val maxIncome = monthIncomes.maxByOrNull { it.amountCents }
        val savingsRate = if (monthIncomeCents > 0L) {
            (((monthIncomeCents - monthExpenseCents) * 100.0) / monthIncomeCents).toInt()
        } else null

        val activeDays = allTransactions.map { LedgerDateUtils.dayKey(it.occurredAtMillis) }.distinct().size

        return LedgerDashboardState(
            selectedMonth = inputs.selectedMonth,
            selectedYear = inputs.selectedYear,
            selectedStatsDayKey = inputs.selectedStatsDayKey,
            searchQuery = inputs.query,
            filterType = inputs.filterType,
            statsType = inputs.statsType,
            isLoading = false,
            errorMessage = ext.errorMessage,
            monthlyExpenseCents = monthExpenseCents,
            monthlyIncomeCents = monthIncomeCents,
            monthlyBalanceCents = monthIncomeCents - monthExpenseCents,
            monthlyBudgetLimitCents = monthBudget,
            dailyGroups = dailyGroups,
            monthlyRecordCount = monthRecords.size,
            categoryStats = categoryStats,
            sixMonthTrend = sixMonthTrend,
            dailyAverageExpenseCents = dailyAvg,
            dailyAverageIncomeCents = dailyAvgIncome,
            maxSingleExpense = maxExpense,
            maxSingleIncome = maxIncome,
            savingsRatePercent = savingsRate,
            totalRecordCount = allTransactions.size,
            totalActiveDays = activeDays,
            lifetimeExpenseCents = allTransactions.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents },
            lifetimeIncomeCents = allTransactions.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
            customCategories = customCategories,
            accountSummaries = accountSummaries,
            totalAssetsCents = totalAssets,
            totalDebtCents = totalDebt,
            netWorthCents = totalAssets - totalDebt,
            categoryBudgets = categoryBudgets,
            recurringRules = sortedRules,
            dueRecurringRules = dueRules,
            monthlyFixedExpenseCents = monthlyFixedExpenseCents,
            monthlyFixedIncomeCents = monthlyFixedIncomeCents,
            activeRecurringCount = activeRules.size,
            postedFixedExpenseThisMonthCents = postedFixedExpenseThisMonthCents,
            calendarCells = calendarCells,
            selectedCalendarDayKey = activeDayKey,
            selectedDayTransactions = selectedDayTransactions,
            dailyReport = dailyReport,
            annualReport = annualReport,
            rollingHeatmap = rollingHeatmap,
            annualHeatmap = annualHeatmap,
            profileExpenseHeatmap = profileExpenseHeatmap,
            monthRecordCounts = monthRecordCounts,
            yearSummaries = yearSummaries,
            transactionsById = transactionsById,
        )
    }

    private fun computeCategoryStats(
        records: List<TransactionRecord>,
        type: TransactionType,
        customCategories: List<LedgerCategory>,
    ): List<CategoryStat> {
        fun effectiveCents(tx: TransactionRecord) =
            if (type == TransactionType.EXPENSE) tx.netAmountCents else tx.amountCents
        val total = records.sumOf(::effectiveCents)
        // Resolve category BEFORE grouping so deleted custom categories merge into one fallback bucket without duplicate Lazy keys.
        return records
            .groupBy { LedgerCatalog.findCategory(it.categoryId, type, customCategories) }
            .mapNotNull { (resolvedCategory, list) ->
                val sum = list.sumOf(::effectiveCents)
                if (sum <= 0L) null
                else CategoryStat(
                    category = resolvedCategory,
                    totalCents = sum,
                    count = list.count { effectiveCents(it) > 0L },
                    share = if (total > 0L) sum.toFloat() / total.toFloat() else 0f,
                )
            }
            .sortedByDescending { it.totalCents }
    }

    private fun computeAccountSummaries(
        persistedAccounts: List<AccountRecord>,
        allTransactions: List<TransactionRecord>,
    ): List<AccountSummary> {
        val deltaByName = mutableMapOf<String, Long>()
        allTransactions.forEach { tx ->
            when (tx.resolvedType()) {
                TransactionType.EXPENSE -> {
                    deltaByName[tx.accountName] = (deltaByName[tx.accountName] ?: 0L) - tx.amountCents
                    tx.refunds.forEach { ref ->
                        deltaByName[ref.accountName] = (deltaByName[ref.accountName] ?: 0L) + ref.amountCents
                    }
                }
                TransactionType.INCOME -> {
                    deltaByName[tx.accountName] = (deltaByName[tx.accountName] ?: 0L) + tx.amountCents
                }
                TransactionType.TRANSFER -> {
                    deltaByName[tx.accountName] = (deltaByName[tx.accountName] ?: 0L) - tx.amountCents
                    val target = tx.toAccountName
                    if (!target.isNullOrBlank()) {
                        deltaByName[target] = (deltaByName[target] ?: 0L) + tx.amountCents
                    }
                }
            }
        }

        val byId = persistedAccounts.associateBy { it.id }
        val byName = persistedAccounts.associateBy { it.name }
        val merged = mutableListOf<AccountSummary>()

        // Include default accounts (upgraded with persisted doc if user edited its balance)
        LedgerCatalog.defaultAccounts.forEach { spec ->
            val saved = byId[spec.id] ?: byName[spec.name]
            val name = saved?.name ?: spec.name
            val initial = saved?.initialBalanceCents ?: 0L
            val delta = deltaByName[name] ?: 0L
            val hex = saved?.colorHex ?: spec.colorHex
            merged.add(
                AccountSummary(
                    docId = saved?.id ?: spec.id,
                    name = name,
                    accountType = saved?.resolvedAccountType() ?: spec.type,
                    colorHex = hex,
                    color = LedgerCatalog.parseColorHex(hex),
                    initialBalanceCents = initial,
                    currentBalanceCents = initial + delta,
                    persisted = saved != null,
                )
            )
        }

        val usedIds = merged.map { it.docId }.toSet()
        val usedNames = merged.map { it.name }.toSet()
        persistedAccounts
            .filter { it.id !in usedIds && it.name !in usedNames }
            .forEach { acc ->
                val delta = deltaByName[acc.name] ?: 0L
                merged.add(
                    AccountSummary(
                        docId = acc.id,
                        name = acc.name,
                        accountType = acc.resolvedAccountType(),
                        colorHex = acc.colorHex,
                        color = LedgerCatalog.parseColorHex(acc.colorHex),
                        initialBalanceCents = acc.initialBalanceCents,
                        currentBalanceCents = acc.initialBalanceCents + delta,
                        persisted = true,
                    )
                )
            }

        return merged
    }

    private fun computeAnnualReport(
        year: Int,
        statsType: TransactionType,
        allTransactions: List<TransactionRecord>,
        customCategories: List<LedgerCategory>,
    ): AnnualReportData {
        val prefix = "$year-"
        val yearTx = allTransactions.filter { it.yearMonth.startsWith(prefix) }
        val yearExpenses = yearTx.filter { it.resolvedType() == TransactionType.EXPENSE }
        val yearIncomes = yearTx.filter { it.resolvedType() == TransactionType.INCOME }
        val totalExpense = yearExpenses.sumOf { it.netAmountCents }
        val totalIncome = yearIncomes.sumOf { it.amountCents }
        val balance = totalIncome - totalExpense
        val savingsRate = if (totalIncome > 0L) ((balance * 100.0) / totalIncome).toInt() else null

        val monthlyPoints = LedgerDateUtils.monthsOfYear(year).map { ym ->
            val monthList = yearTx.filter { it.yearMonth == ym }
            MonthlyTrendPoint(
                yearMonth = ym,
                label = LedgerDateUtils.formatShortMonth(ym),
                expenseCents = monthList.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents },
                incomeCents = monthList.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
            )
        }

        val nowCal = Calendar.getInstance()
        val elapsedMonthsInYear = when {
            year == nowCal.get(Calendar.YEAR) -> (nowCal.get(Calendar.MONTH) + 1).coerceIn(1, 12)
            else -> 12
        }
        val peakExpense = monthlyPoints.filter { it.expenseCents > 0L }.maxByOrNull { it.expenseCents }
        val bestSaving = monthlyPoints
            .filter { it.incomeCents > 0L || it.expenseCents > 0L }
            .maxByOrNull { it.incomeCents - it.expenseCents }

        val targetRecords = if (statsType == TransactionType.INCOME) yearIncomes else yearExpenses
        val effectiveType = if (statsType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE

        return AnnualReportData(
            year = year,
            totalExpenseCents = totalExpense,
            totalIncomeCents = totalIncome,
            balanceCents = balance,
            savingsRatePercent = savingsRate,
            recordCount = yearTx.size,
            monthlyPoints = monthlyPoints,
            categoryStats = computeCategoryStats(targetRecords, effectiveType, customCategories),
            peakExpenseMonth = peakExpense,
            bestSavingMonth = bestSaving,
            averageMonthlyExpenseCents = totalExpense / elapsedMonthsInYear,
        )
    }

    private fun computeDailyReport(
        dayKey: String,
        statsType: TransactionType,
        allByDay: Map<String, List<TransactionRecord>>,
        customCategories: List<LedgerCategory>,
    ): DailyReportData {
        val dayRecords = allByDay[dayKey].orEmpty()
            .sortedByDescending { it.occurredAtMillis }
        val dayExpenses = dayRecords.filter { it.resolvedType() == TransactionType.EXPENSE }
        val dayIncomes = dayRecords.filter { it.resolvedType() == TransactionType.INCOME }
        val expenseCents = dayExpenses.sumOf { it.netAmountCents }
        val incomeCents = dayIncomes.sumOf { it.amountCents }
        val effectiveType = if (statsType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
        val targetRecords = if (effectiveType == TransactionType.INCOME) dayIncomes else dayExpenses
        val weekDays = LedgerDateUtils.buildWeekStrip(dayKey).map { slot ->
            val list = allByDay[slot.dayKey].orEmpty()
            slot.copy(
                recordCount = list.size,
                hasExpense = list.any { it.resolvedType() == TransactionType.EXPENSE && it.netAmountCents > 0L },
                hasIncome = list.any { it.resolvedType() == TransactionType.INCOME },
            )
        }
        return DailyReportData(
            dayKey = dayKey,
            expenseCents = expenseCents,
            incomeCents = incomeCents,
            balanceCents = incomeCents - expenseCents,
            recordCount = dayRecords.size,
            expenseCount = dayExpenses.size,
            incomeCount = dayIncomes.size,
            maxSingleExpense = dayExpenses.filter { it.netAmountCents > 0L }.maxByOrNull { it.netAmountCents },
            maxSingleIncome = dayIncomes.maxByOrNull { it.amountCents },
            categoryStats = computeCategoryStats(targetRecords, effectiveType, customCategories),
            transactions = dayRecords,
            weekDays = weekDays,
        )
    }

    private fun computeYearSummaries(allTransactions: List<TransactionRecord>): Map<Int, YearSummaryData> {
        return allTransactions
            .groupBy { LedgerDateUtils.yearOf(it.yearMonth) }
            .mapValues { (year, list) ->
                YearSummaryData(
                    year = year,
                    recordCount = list.size,
                    expenseCents = list.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.netAmountCents },
                    incomeCents = list.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
                )
            }
    }

    private fun resolveHeatmapEndDayForMonth(yearMonth: String): String {
        val today = LedgerDateUtils.todayKey()
        if (today.startsWith(yearMonth)) return today
        val parts = yearMonth.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: return today
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return today
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, (m - 1).coerceIn(0, 11), 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return LedgerDateUtils.formatDayKey(y, m.coerceIn(1, 12), maxDay)
    }

    private fun resolveBestDayInMonth(yearMonth: String): String {
        val current = _selectedStatsDayKey.value
        if (current.startsWith(yearMonth)) return current
        val today = LedgerDateUtils.todayKey()
        if (today.startsWith(yearMonth)) return today
        val txList = (transactionsState.value as? DataLoadState.Success)?.data.orEmpty()
        val latestInMonth = txList
            .asSequence()
            .filter { it.yearMonth == yearMonth }
            .maxByOrNull { it.occurredAtMillis }
            ?.let { LedgerDateUtils.dayKey(it.occurredAtMillis) }
        return latestInMonth ?: "$yearMonth-01"
    }

    // ---- Navigation / Filter Actions ----

    fun selectMonth(yearMonth: String) {
        val parts = yearMonth.split("-")
        val y = (parts.getOrNull(0)?.toIntOrNull() ?: LedgerDateUtils.currentYear()).coerceIn(2000, 2099)
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        val normalized = String.format(java.util.Locale.US, "%04d-%02d", y, m)
        _selectedMonth.value = normalized
        _selectedYear.value = y
        val syncedDay = resolveBestDayInMonth(normalized)
        _selectedStatsDayKey.value = syncedDay
        _selectedCalendarDayKey.value = syncedDay
    }

    fun shiftMonth(delta: Int) {
        selectMonth(LedgerDateUtils.shiftYearMonth(_selectedMonth.value, delta))
    }

    fun selectYear(year: Int) {
        val clamped = year.coerceIn(2000, 2099)
        _selectedYear.value = clamped
        if (LedgerDateUtils.yearOf(_selectedMonth.value) != clamped) {
            val nowYear = LedgerDateUtils.currentYear()
            val targetMonth = if (clamped == nowYear) {
                LedgerDateUtils.currentYearMonth()
            } else {
                val txList = (transactionsState.value as? DataLoadState.Success)?.data.orEmpty()
                txList.asSequence()
                    .filter { it.yearMonth.startsWith("$clamped-") }
                    .map { it.yearMonth }
                    .maxOrNull()
                    ?: String.format(java.util.Locale.US, "%04d-01", clamped)
            }
            selectMonth(targetMonth)
        }
    }

    fun shiftYear(delta: Int) {
        selectYear(_selectedYear.value + delta)
    }

    fun selectStatsDay(dayKey: String) {
        if (LedgerDateUtils.parseDayKey(dayKey) == null) return
        val ym = LedgerDateUtils.yearMonthOf(dayKey)
        _selectedStatsDayKey.value = dayKey
        _selectedCalendarDayKey.value = dayKey
        _selectedMonth.value = ym
        _selectedYear.value = LedgerDateUtils.yearOf(ym)
    }

    fun shiftStatsDay(deltaDays: Int) {
        selectStatsDay(LedgerDateUtils.shiftDayKey(_selectedStatsDayKey.value, deltaDays))
    }

    fun selectCalendarDay(dayKey: String) {
        _selectedCalendarDayKey.value = dayKey
        if (LedgerDateUtils.parseDayKey(dayKey) != null) {
            _selectedStatsDayKey.value = dayKey
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilterType(type: TransactionType?) {
        _filterType.value = type
    }

    fun setStatsType(type: TransactionType) {
        _statsType.value = type
    }

    // ---- Transaction & Overall Budget CRUD ----

    fun saveTransaction(
        existingId: String?,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String? = null,
        onComplete: () -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (existingId.isNullOrBlank()) {
                repository.addTransaction(
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    note = note,
                    accountName = accountName,
                    occurredAtMillis = occurredAtMillis,
                    toAccountName = toAccountName,
                )
            } else {
                repository.updateTransaction(
                    transactionId = existingId,
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    note = note,
                    accountName = accountName,
                    occurredAtMillis = occurredAtMillis,
                    toAccountName = toAccountName,
                )
            }
            _isSaving.value = false
            result.onSuccess {
                userProfileStore.updateLastUsedAccount(accountName)
                _selectedMonth.value = LedgerDateUtils.yearMonthFromMillis(occurredAtMillis)
                _selectedCalendarDayKey.value = LedgerDateUtils.dayKey(occurredAtMillis)
                _snackbarEvents.tryEmit(if (existingId.isNullOrBlank()) "已保存一笔记录" else "已更新账单记录")
                onComplete()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "保存失败，请重试")
            }
        }
    }

    fun deleteTransaction(
        transactionId: String,
        silentToast: Boolean = false,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.deleteTransaction(transactionId)
                .onSuccess {
                    if (!silentToast) _snackbarEvents.tryEmit("已删除账单记录")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
        }
    }

    fun saveMonthlyBudget(limitCents: Long, onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.saveMonthlyBudget(_selectedMonth.value, limitCents)
                .onSuccess {
                    _snackbarEvents.tryEmit("本月预算已更新")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "预算保存失败") }
        }
    }

    fun clearMonthlyBudget(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.deleteMonthlyBudget(_selectedMonth.value)
                .onSuccess {
                    _snackbarEvents.tryEmit("已清除本月预算")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "清除预算失败") }
        }
    }

    // ---- Category Budget CRUD ----

    fun saveCategoryBudget(categoryId: String, limitCents: Long, onComplete: () -> Unit) {
        viewModelScope.launch {
            extendedRepository.saveCategoryBudget(_selectedMonth.value, categoryId, limitCents)
                .onSuccess {
                    _snackbarEvents.tryEmit("分类预算已保存")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "分类预算保存失败") }
        }
    }

    fun deleteCategoryBudget(docId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            extendedRepository.deleteCategoryBudget(docId)
                .onSuccess {
                    _snackbarEvents.tryEmit("已移除该分类预算")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
        }
    }

    // ---- Custom Categories CRUD ----

    fun saveCustomCategory(
        existingId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            extendedRepository.saveCustomCategory(existingId, name, type, iconKey, colorHex)
                .onSuccess {
                    _snackbarEvents.tryEmit(if (existingId.isNullOrBlank()) "已创建自定义分类" else "已更新分类")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "分类保存失败") }
        }
    }

    fun deleteCustomCategory(categoryId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            extendedRepository.deleteCustomCategory(categoryId)
                .onSuccess {
                    _snackbarEvents.tryEmit("已删除自定义分类")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
        }
    }

    // ---- Accounts CRUD ----

    fun saveAccount(
        existingDocId: String?,
        name: String,
        accountType: AccountType,
        currentBalanceCents: Long,
        colorHex: String,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            extendedRepository.saveAccountByCurrentBalance(existingDocId, name, accountType, currentBalanceCents, colorHex)
                .onSuccess {
                    _snackbarEvents.tryEmit("账户已保存")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "账户保存失败") }
        }
    }

    fun deleteAccount(accountId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            extendedRepository.deleteAccount(accountId)
                .onSuccess {
                    _snackbarEvents.tryEmit("已删除账户")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
        }
    }

    // ---- Recurring Rules CRUD & Posting ----

    private suspend fun autoPostDueRules(rules: List<RecurringRuleRecord>) {
        autoPostMutex.withLock {
            val now = System.currentTimeMillis()
            val due = rules.filter { it.active && it.autoPost && LedgerDateUtils.isRuleDueInCurrentPeriod(it, now) }
            if (due.isEmpty()) return
            var posted = 0
            var firstPosted: RecurringRuleRecord? = null
            for (rule in due) {
                val occurredAt = LedgerDateUtils.scheduledMillisForCurrentPeriod(
                    frequency = rule.resolvedFrequency(),
                    dayOfPeriod = rule.dayOfPeriod.toInt(),
                    nowMillis = now,
                )
                val res = repository.postRecurringRule(rule, occurredAtMillis = occurredAt, periodNowMillis = now)
                if (res.getOrDefault(false)) {
                    if (firstPosted == null) firstPosted = rule
                    posted++
                }
            }
            if (posted == 1 && firstPosted != null) {
                _snackbarEvents.tryEmit(
                    "已自动记账「${firstPosted.title}」${LedgerFormatters.formatYuan(firstPosted.amountCents)}",
                )
            } else if (posted > 1) {
                _snackbarEvents.tryEmit("已自动记入 $posted 笔月度固定费用")
            }
        }
    }

    fun saveRecurringRule(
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
        autoPost: Boolean = true,
        postCurrentPeriodNow: Boolean = false,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val isNew = existingId.isNullOrBlank()
            val dayReached = LedgerDateUtils.isDayReachedInCurrentPeriod(frequency, dayOfPeriod, now)
            val initialLastPosted = if (isNew && dayReached && !postCurrentPeriodNow) {
                LedgerDateUtils.currentPeriodKey(frequency, now)
            } else ""
            extendedRepository.saveRecurringRule(
                existingId = existingId,
                title = title,
                type = type,
                amountCents = amountCents,
                categoryId = categoryId,
                accountName = accountName,
                note = note,
                frequency = frequency,
                dayOfPeriod = dayOfPeriod,
                active = active,
                autoPost = autoPost,
                lastPostedPeriod = initialLastPosted,
            ).onSuccess { saved ->
                if (isNew && dayReached && postCurrentPeriodNow && !autoPost) {
                    val occurredAt = LedgerDateUtils.scheduledMillisForCurrentPeriod(frequency, dayOfPeriod, now)
                    repository.postRecurringRule(saved, occurredAtMillis = occurredAt, periodNowMillis = now)
                }
                val message = when {
                    !isNew -> "已更新固定费用"
                    dayReached && !postCurrentPeriodNow -> "已添加固定费用，下期起自动记账"
                    dayReached && postCurrentPeriodNow && !autoPost -> "已添加并记入本月账单"
                    else -> "已添加固定费用"
                }
                _snackbarEvents.tryEmit(message)
                onComplete()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "固定费用保存失败")
            }
        }
    }

    fun toggleRecurringRuleActive(ruleId: String, active: Boolean) {
        _optimisticRuleActive.value = _optimisticRuleActive.value + (ruleId to active)
        ruleToggleJobs[ruleId]?.cancel()
        ruleToggleJobs[ruleId] = viewModelScope.launch {
            val result = extendedRepository.setRecurringRuleActive(ruleId, active)
            _optimisticRuleActive.value = _optimisticRuleActive.value - ruleId
            result.onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "状态切换失败") }
        }
    }

    fun deleteRecurringRule(ruleId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            extendedRepository.deleteRecurringRule(ruleId)
                .onSuccess {
                    _snackbarEvents.tryEmit("已删除固定费用")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
        }
    }

    fun postRecurringRuleNow(rule: RecurringRuleRecord) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val freq = rule.resolvedFrequency()
            val occurredAt = if (LedgerDateUtils.isDayReachedInCurrentPeriod(freq, rule.dayOfPeriod.toInt(), now)) {
                LedgerDateUtils.scheduledMillisForCurrentPeriod(freq, rule.dayOfPeriod.toInt(), now)
            } else now
            repository.postRecurringRule(rule, occurredAtMillis = occurredAt, periodNowMillis = now)
                .onSuccess { posted ->
                    if (posted) {
                        _snackbarEvents.tryEmit("「${rule.title}」已入账")
                    } else {
                        _snackbarEvents.tryEmit("「${rule.title}」本期已入账")
                    }
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "入账失败")
                }
        }
    }

    fun postAllDueRecurringRules() {
        val due = dashboardState.value.dueRecurringRules
        if (due.isEmpty()) return
        viewModelScope.launch {
            var posted = 0
            val now = System.currentTimeMillis()
            for (rule in due) {
                val occurredAt = LedgerDateUtils.scheduledMillisForCurrentPeriod(
                    frequency = rule.resolvedFrequency(),
                    dayOfPeriod = rule.dayOfPeriod.toInt(),
                    nowMillis = now,
                )
                val res = repository.postRecurringRule(rule, occurredAtMillis = occurredAt, periodNowMillis = now)
                if (res.getOrDefault(false)) {
                    posted++
                }
            }
            if (posted > 0) {
                _snackbarEvents.tryEmit("已一键入账 $posted 笔固定费用")
            }
        }
    }

    fun updateUserProfile(displayName: String, subtitle: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                userProfileStore.updateProfile(displayName, subtitle)
                _snackbarEvents.tryEmit("账本信息已更新")
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "保存失败")
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            try {
                userProfileStore.updateThemeMode(mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "外观切换失败")
            }
        }
    }

    fun updatePureBlackDark(enabled: Boolean) {
        viewModelScope.launch {
            try {
                userProfileStore.updatePureBlackDark(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "画布模式切换失败")
            }
        }
    }

    fun restoreTransaction(record: TransactionRecord) {
        viewModelScope.launch {
            repository.restoreTransaction(record)
                .onSuccess { restored ->
                    if (restored) _snackbarEvents.tryEmit("已恢复账单")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "恢复失败")
                }
        }
    }

    fun addTransactionRefund(
        parentTransactionId: String,
        kind: RefundKind,
        amountCents: Long,
        accountName: String,
        note: String,
        occurredAtMillis: Long,
        onComplete: () -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addTransactionRefund(
                parentTransactionId = parentTransactionId,
                kind = kind,
                amountCents = amountCents,
                accountName = accountName,
                note = note,
                occurredAtMillis = occurredAtMillis,
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarEvents.tryEmit("已记录${kind.label} ${LedgerFormatters.formatYuan(amountCents)}")
                onComplete()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "记录冲抵失败")
            }
        }
    }

    fun deleteTransactionRefund(
        refundId: String,
        silentToast: Boolean = false,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.deleteTransactionRefund(refundId)
                .onSuccess {
                    if (!silentToast) _snackbarEvents.tryEmit("已删除冲抵记录")
                    onComplete()
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败")
                }
        }
    }

    fun restoreTransactionRefund(record: TransactionRefundRecord) {
        viewModelScope.launch {
            repository.restoreTransactionRefund(record)
                .onSuccess { restored ->
                    if (restored) _snackbarEvents.tryEmit("已恢复冲抵记录")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "恢复失败")
                }
        }
    }

    fun clearAllLocalData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.clearAllData()
                .onSuccess {
                    _snackbarEvents.tryEmit("已清空所有本地账本数据")
                    onComplete()
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "清空失败")
                }
        }
    }

    // ---- Backup, Export & Third-Party CSV Bill Import ----

    fun exportJsonBackupToUri(contentResolver: ContentResolver, uri: Uri) {
        if (_transferState.value.isBusy) return
        viewModelScope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.buildJsonBackup().mapCatching { json ->
                writeTextToUri(contentResolver, uri, json)
            }
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess {
                _snackbarEvents.tryEmit("完整备份已导出（JSON）")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "导出备份失败")
            }
        }
    }

    fun exportCsvToUri(contentResolver: ContentResolver, uri: Uri) {
        if (_transferState.value.isBusy) return
        viewModelScope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.buildTransactionsCsv().mapCatching { csv ->
                writeTextToUri(contentResolver, uri, csv)
            }
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess {
                _snackbarEvents.tryEmit("账单表格已导出（CSV）")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "导出 CSV 失败")
            }
        }
    }

    fun inspectJsonBackupUri(contentResolver: ContentResolver, uri: Uri, fileName: String, onReady: () -> Unit) {
        if (_transferState.value.isBusy) return
        viewModelScope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = runCatching { readBytesFromUri(contentResolver, uri) }
                .fold(
                    onSuccess = { bytes -> dataTransferRepository.previewJsonBackup(bytes, fileName) },
                    onFailure = { Result.failure(it) },
                )
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess { preview ->
                _transferState.value = _transferState.value.copy(pendingJsonBackup = preview, pendingBillImport = null)
                onReady()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "无法读取备份文件")
            }
        }
    }

    fun confirmRestoreJsonBackup(mode: BackupRestoreMode, onComplete: () -> Unit) {
        val pending = _transferState.value.pendingJsonBackup ?: return
        if (_transferState.value.isBusy) return
        viewModelScope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.applyJsonBackup(pending.snapshot, mode)
            result.onSuccess { report ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                val msg = if (mode == BackupRestoreMode.REPLACE) {
                    "已覆盖恢复 ${report.importedTransactions} 笔账单"
                } else {
                    "已合并导入 ${report.importedTransactions} 笔账单（跳过 ${report.skippedDuplicates} 笔重复）"
                }
                _snackbarEvents.tryEmit(msg)
                onComplete()
            }.onFailure { err ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                _snackbarEvents.tryEmit(err.localizedMessage ?: "恢复备份失败")
            }
        }
    }

    fun inspectBillCsvUri(contentResolver: ContentResolver, uri: Uri, fileName: String, onReady: () -> Unit) {
        if (_transferState.value.isBusy) return
        viewModelScope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = runCatching { readBytesFromUri(contentResolver, uri) }
                .fold(
                    onSuccess = { bytes -> dataTransferRepository.previewBillCsv(bytes, fileName) },
                    onFailure = { Result.failure(it) },
                )
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess { preview ->
                _transferState.value = _transferState.value.copy(pendingBillImport = preview, pendingJsonBackup = null)
                onReady()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "无法解析该 CSV 账单")
            }
        }
    }

    fun confirmImportBillCsv(fallbackAccountName: String, onComplete: () -> Unit) {
        val pending = _transferState.value.pendingBillImport ?: return
        if (_transferState.value.isBusy) return
        viewModelScope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.applyBillImport(pending, fallbackAccountName)
            result.onSuccess { count ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                val msg = if (count > 0) "已导入 $count 笔${pending.source.label}" else "所有账单均已存在，未新增记录"
                _snackbarEvents.tryEmit(msg)
                onComplete()
            }.onFailure { err ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                _snackbarEvents.tryEmit(err.localizedMessage ?: "导入账单失败")
            }
        }
    }

    fun clearPendingTransfer() {
        _transferState.value = _transferState.value.copy(pendingJsonBackup = null, pendingBillImport = null)
    }

    private suspend fun writeTextToUri(resolver: ContentResolver, uri: Uri, content: String) =
        withContext(Dispatchers.IO) {
            resolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("无法写入目标文件")
        }

    private suspend fun readBytesFromUri(resolver: ContentResolver, uri: Uri): ByteArray =
        withContext(Dispatchers.IO) {
            resolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                require(bytes.size <= MAX_IMPORT_BYTES) { "文件过大（超过 25MB），请分时间段导出后重试" }
                bytes
            } ?: throw IllegalStateException("无法读取所选文件")
        }

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val MAX_IMPORT_BYTES = 25 * 1024 * 1024
    }
}
