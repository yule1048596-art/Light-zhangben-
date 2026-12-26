package com.example.ui

import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountRecord
import com.example.data.AccountType
import com.example.data.CalendarDaySlot
import com.example.data.CategoryBudgetRecord
import com.example.data.CustomCategoryRecord
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerRepository
import com.example.data.MonthlyBudgetRecord
import com.example.data.RecurringFrequency
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.local.LocalUserProfile
import com.example.data.local.ThemeMode
import com.example.data.local.UserProfileStore
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val maxSingleExpense: TransactionRecord? = null,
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
    val calendarCells: List<CalendarDayCellData> = emptyList(),
    val selectedCalendarDayKey: String? = null,
    val selectedDayTransactions: List<TransactionRecord> = emptyList(),
    val annualReport: AnnualReportData? = null,
)

private data class FilterInputs(
    val selectedMonth: String,
    val selectedYear: Int,
    val query: String,
    val filterType: TransactionType?,
    val statsType: TransactionType,
    val selectedCalendarDayKey: String?,
)

private data class ExtendedDataBundle(
    val budgets: List<MonthlyBudgetRecord>,
    val categoryBudgets: List<CategoryBudgetRecord>,
    val customCategories: List<CustomCategoryRecord>,
    val accounts: List<AccountRecord>,
    val recurringRules: List<RecurringRuleRecord>,
)

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val extendedRepository: LedgerExtendedRepository,
    private val userProfileStore: UserProfileStore,
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(LedgerDateUtils.currentYearMonth())
    private val _selectedYear = MutableStateFlow(LedgerDateUtils.currentYear())
    private val _searchQuery = MutableStateFlow("")
    private val _filterType = MutableStateFlow<TransactionType?>(null)
    private val _statsType = MutableStateFlow(TransactionType.EXPENSE)
    private val _selectedCalendarDayKey = MutableStateFlow<String?>(LedgerDateUtils.todayKey())

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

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
    private val budgetsState = repository.observeBudgets().toSafeDataState("月度预算")
    private val categoryBudgetsState = extendedRepository.observeCategoryBudgets().toSafeDataState("分类预算")
    private val customCategoriesState = extendedRepository.observeCustomCategories().toSafeDataState("自定义分类")
    private val accountsState = extendedRepository.observeAccounts().toSafeDataState("账户列表")
    private val recurringRulesState = extendedRepository.observeRecurringRules().toSafeDataState("周期账单")

    private val filterInputsFlow: Flow<FilterInputs> = combine(
        _selectedMonth,
        _selectedYear,
        _searchQuery,
        _filterType,
        combine(_statsType, _selectedCalendarDayKey) { s, d -> s to d },
    ) { month, year, query, filterType, (statsType, dayKey) ->
        FilterInputs(month, year, query, filterType, statsType, dayKey)
    }

    private val extendedBundleFlow: Flow<ExtendedDataBundle> = combine(
        budgetsState,
        categoryBudgetsState,
        customCategoriesState,
        accountsState,
        recurringRulesState,
    ) { budgets, catBudgets, customCats, accounts, rules ->
        ExtendedDataBundle(
            budgets = (budgets as? DataLoadState.Success)?.data.orEmpty(),
            categoryBudgets = (catBudgets as? DataLoadState.Success)?.data.orEmpty(),
            customCategories = (customCats as? DataLoadState.Success)?.data.orEmpty(),
            accounts = (accounts as? DataLoadState.Success)?.data.orEmpty(),
            recurringRules = (rules as? DataLoadState.Success)?.data.orEmpty(),
        )
    }

    val dashboardState: StateFlow<LedgerDashboardState> = combine(
        transactionsState,
        extendedBundleFlow,
        filterInputsFlow,
    ) { txState, ext, inputs ->
        when (txState) {
            is DataLoadState.Loading -> LedgerDashboardState(
                selectedMonth = inputs.selectedMonth,
                selectedYear = inputs.selectedYear,
                searchQuery = inputs.query,
                filterType = inputs.filterType,
                statsType = inputs.statsType,
                isLoading = true,
            )

            is DataLoadState.Error -> LedgerDashboardState(
                selectedMonth = inputs.selectedMonth,
                selectedYear = inputs.selectedYear,
                searchQuery = inputs.query,
                filterType = inputs.filterType,
                statsType = inputs.statsType,
                isLoading = false,
                errorMessage = txState.message,
            )

            is DataLoadState.Success -> buildDashboardState(txState.data, ext, inputs)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = LedgerDashboardState(isLoading = true),
    )

    private fun buildDashboardState(
        allTransactions: List<TransactionRecord>,
        ext: ExtendedDataBundle,
        inputs: FilterInputs,
    ): LedgerDashboardState {
        val customCategories = ext.customCategories.map { it.toLedgerCategory() }
        val monthBudget = ext.budgets.firstOrNull { it.yearMonth == inputs.selectedMonth }?.limitCents

        val monthRecords = allTransactions.filter { it.yearMonth == inputs.selectedMonth }
        val monthExpenses = monthRecords.filter { it.resolvedType() == TransactionType.EXPENSE }
        val monthIncomes = monthRecords.filter { it.resolvedType() == TransactionType.INCOME }

        val monthExpenseCents = monthExpenses.sumOf { it.amountCents }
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
                    catName.lowercase().contains(trimmedQuery)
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
                    expenseCents = items.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents },
                    incomeCents = items.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
                    items = items,
                )
            }

        // Category breakdown (month)
        val statsRecords = if (inputs.statsType == TransactionType.EXPENSE) monthExpenses else monthIncomes
        val categoryStats = computeCategoryStats(statsRecords, inputs.statsType, customCategories)

        // Category budgets for selected month
        val monthExpenseByCat = monthExpenses.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.amountCents } }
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
                expenseCents = recs.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents },
                incomeCents = recs.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
            )
        }

        // Calendar heatmap for selected month
        val monthByDay = monthRecords.groupBy { LedgerDateUtils.dayKey(it.occurredAtMillis) }
        val maxDayExpense = monthByDay.values.maxOfOrNull { list ->
            list.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents }
        }?.coerceAtLeast(1L) ?: 1L
        val calendarCells = LedgerDateUtils.buildCalendarSlots(inputs.selectedMonth).map { slot ->
            val list = slot.dayKey?.let { monthByDay[it] }.orEmpty()
            val exp = list.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents }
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

        // Annual report
        val annualReport = computeAnnualReport(
            year = inputs.selectedYear,
            statsType = inputs.statsType,
            allTransactions = allTransactions,
            customCategories = customCategories,
        )

        // Recurring rules
        val sortedRules = ext.recurringRules.sortedWith(
            compareByDescending<RecurringRuleRecord> { it.active }
                .thenBy { it.dayOfPeriod }
        )
        val dueRules = sortedRules.filter { LedgerDateUtils.isRuleDueInCurrentPeriod(it) }

        val daysElapsed = LedgerDateUtils.daysElapsedInMonth(inputs.selectedMonth)
        val dailyAvg = if (daysElapsed > 0) monthExpenseCents / daysElapsed else 0L
        val maxExpense = monthExpenses.maxByOrNull { it.amountCents }
        val savingsRate = if (monthIncomeCents > 0L) {
            (((monthIncomeCents - monthExpenseCents) * 100.0) / monthIncomeCents).toInt()
        } else null

        val activeDays = allTransactions.map { LedgerDateUtils.dayKey(it.occurredAtMillis) }.distinct().size

        return LedgerDashboardState(
            selectedMonth = inputs.selectedMonth,
            selectedYear = inputs.selectedYear,
            searchQuery = inputs.query,
            filterType = inputs.filterType,
            statsType = inputs.statsType,
            isLoading = false,
            errorMessage = null,
            monthlyExpenseCents = monthExpenseCents,
            monthlyIncomeCents = monthIncomeCents,
            monthlyBalanceCents = monthIncomeCents - monthExpenseCents,
            monthlyBudgetLimitCents = monthBudget,
            dailyGroups = dailyGroups,
            monthlyRecordCount = monthRecords.size,
            categoryStats = categoryStats,
            sixMonthTrend = sixMonthTrend,
            dailyAverageExpenseCents = dailyAvg,
            maxSingleExpense = maxExpense,
            savingsRatePercent = savingsRate,
            totalRecordCount = allTransactions.size,
            totalActiveDays = activeDays,
            lifetimeExpenseCents = allTransactions.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents },
            lifetimeIncomeCents = allTransactions.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
            customCategories = customCategories,
            accountSummaries = accountSummaries,
            totalAssetsCents = totalAssets,
            totalDebtCents = totalDebt,
            netWorthCents = totalAssets - totalDebt,
            categoryBudgets = categoryBudgets,
            recurringRules = sortedRules,
            dueRecurringRules = dueRules,
            calendarCells = calendarCells,
            selectedCalendarDayKey = activeDayKey,
            selectedDayTransactions = selectedDayTransactions,
            annualReport = annualReport,
        )
    }

    private fun computeCategoryStats(
        records: List<TransactionRecord>,
        type: TransactionType,
        customCategories: List<LedgerCategory>,
    ): List<CategoryStat> {
        val total = records.sumOf { it.amountCents }
        return records
            .groupBy { it.categoryId }
            .map { (catId, list) ->
                val sum = list.sumOf { it.amountCents }
                CategoryStat(
                    category = LedgerCatalog.findCategory(catId, type, customCategories),
                    totalCents = sum,
                    count = list.size,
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
        val totalExpense = yearExpenses.sumOf { it.amountCents }
        val totalIncome = yearIncomes.sumOf { it.amountCents }
        val balance = totalIncome - totalExpense
        val savingsRate = if (totalIncome > 0L) ((balance * 100.0) / totalIncome).toInt() else null

        val monthlyPoints = LedgerDateUtils.monthsOfYear(year).map { ym ->
            val monthList = yearTx.filter { it.yearMonth == ym }
            MonthlyTrendPoint(
                yearMonth = ym,
                label = LedgerDateUtils.formatShortMonth(ym),
                expenseCents = monthList.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents },
                incomeCents = monthList.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
            )
        }

        val activeExpenseMonths = monthlyPoints.count { it.expenseCents > 0L }.coerceAtLeast(1)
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
            averageMonthlyExpenseCents = totalExpense / activeExpenseMonths,
        )
    }

    // ---- Navigation / Filter Actions ----

    fun shiftMonth(delta: Int) {
        val next = LedgerDateUtils.shiftYearMonth(_selectedMonth.value, delta)
        _selectedMonth.value = next
        _selectedYear.value = LedgerDateUtils.yearOf(next)
    }

    fun shiftYear(delta: Int) {
        _selectedYear.value = (_selectedYear.value + delta).coerceIn(2000, 2099)
    }

    fun selectCalendarDay(dayKey: String) {
        _selectedCalendarDayKey.value = dayKey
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

    fun deleteTransaction(transactionId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteTransaction(transactionId)
                .onSuccess {
                    _snackbarEvents.tryEmit("已删除账单记录")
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
        initialBalanceCents: Long,
        colorHex: String,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            extendedRepository.saveAccount(existingDocId, name, accountType, initialBalanceCents, colorHex)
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
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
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
            ).onSuccess {
                _snackbarEvents.tryEmit(if (existingId.isNullOrBlank()) "已添加周期账单" else "已更新周期账单")
                onComplete()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "周期账单保存失败")
            }
        }
    }

    fun toggleRecurringRuleActive(ruleId: String, active: Boolean) {
        viewModelScope.launch {
            extendedRepository.setRecurringRuleActive(ruleId, active)
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "状态切换失败") }
        }
    }

    fun deleteRecurringRule(ruleId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            extendedRepository.deleteRecurringRule(ruleId)
                .onSuccess {
                    _snackbarEvents.tryEmit("已删除周期账单")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
        }
    }

    fun postRecurringRuleNow(rule: RecurringRuleRecord) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.postRecurringRule(rule, now)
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
                val res = repository.postRecurringRule(rule, now)
                if (res.getOrDefault(false)) {
                    posted++
                }
            }
            if (posted > 0) {
                _snackbarEvents.tryEmit("已一键入账 $posted 笔周期账单")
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

    fun updateLiquidGlass(enabled: Boolean) {
        viewModelScope.launch {
            try {
                userProfileStore.updateLiquidGlass(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "材质切换失败")
            }
        }
    }

    fun restoreTransaction(record: TransactionRecord) {
        saveTransaction(
            existingId = null,
            type = record.resolvedType(),
            amountCents = record.amountCents,
            categoryId = record.categoryId,
            note = record.note,
            accountName = record.accountName,
            occurredAtMillis = record.occurredAtMillis,
            toAccountName = record.toAccountName,
            onComplete = {},
        )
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

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
