package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountType
import com.example.data.AiMemoryEchoService
import com.example.data.LedgerCatalog
import com.example.data.LedgerDataTransferRepository
import com.example.data.LedgerDateUtils
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerFormatters
import com.example.data.LedgerRepository
import com.example.data.RecurringFrequency
import com.example.data.RecurringRuleRecord
import com.example.data.RefundKind
import com.example.data.TransactionRecord
import com.example.data.TransactionRefundRecord
import com.example.data.TransactionType
import com.example.data.local.AiEchoConfigStore
import com.example.data.local.LocalUserProfile
import com.example.data.local.ThemeMode
import com.example.data.local.UserProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val extendedRepository: LedgerExtendedRepository,
    private val userProfileStore: UserProfileStore,
    private val dataTransferRepository: LedgerDataTransferRepository =
        LedgerDataTransferRepository(repository.dao, userProfileStore, repository.photos),
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val aiConfigStore: AiEchoConfigStore? = userProfileStore as? AiEchoConfigStore,
    private val aiEchoService: AiMemoryEchoService = AiMemoryEchoService(),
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

    private val _optimisticRuleActive = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val ruleToggleJobs = mutableMapOf<String, Job>()
    private val autoPostMutex = Mutex()
    private val accountMutationMutex = Mutex()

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

    private val hiddenDefaultAccountIdsFlow: Flow<Set<String>> =
        userProfileStore.profileFlow
            .map { it.hiddenDefaultAccountIds }
            .distinctUntilChanged()

    private val extendedBundleFlow: Flow<ExtendedDataBundle> = combine(
        budgetsState,
        categoryBudgetsState,
        customCategoriesState,
        combine(accountsState, hiddenDefaultAccountIdsFlow) { accounts, hidden -> accounts to hidden },
        combine(recurringRulesState, _optimisticRuleActive) { rules, optimistic -> rules to optimistic },
    ) { budgets, catBudgets, customCats, (accounts, hiddenDefaultIds), (rulesState, optimistic) ->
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
            hiddenDefaultAccountIds = hiddenDefaultIds,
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
                LedgerDashboardCalculator.buildDashboardState(txState.data, allRefunds, ext.copy(errorMessage = ext.errorMessage ?: refundError), inputs)
            }
            else -> LedgerDashboardState(isLoading = true)
        }
    }.flowOn(computationDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LedgerDashboardState(isLoading = true),
        )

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
        memoryNote: String = "",
        photoFileNames: List<String> = emptyList(),
        onSavedId: ((String) -> Unit)? = null,
        onComplete: () -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result: Result<String> = if (existingId.isNullOrBlank()) {
                repository.addTransactionReturningId(
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    note = note,
                    accountName = accountName,
                    occurredAtMillis = occurredAtMillis,
                    toAccountName = toAccountName,
                    memoryNote = memoryNote,
                    photoFileNames = photoFileNames,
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
                    memoryNote = memoryNote,
                    photoFileNames = photoFileNames,
                ).map { existingId }
            }
            _isSaving.value = false
            result.onSuccess { savedId ->
                userProfileStore.updateLastUsedAccount(accountName)
                _selectedMonth.value = LedgerDateUtils.yearMonthFromMillis(occurredAtMillis)
                _selectedCalendarDayKey.value = LedgerDateUtils.dayKey(occurredAtMillis)
                _snackbarEvents.tryEmit(if (existingId.isNullOrBlank()) "已保存一笔记录" else "已更新账单记录")
                onComplete()
                onSavedId?.invoke(savedId)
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
            val hiddenDefaults = userProfileStore.profileFlow.first().hiddenDefaultAccountIds
            extendedRepository.saveAccountByCurrentBalance(
                existingDocId = existingDocId,
                name = name,
                accountType = accountType,
                targetCurrentBalanceCents = currentBalanceCents,
                colorHex = colorHex,
                hiddenDefaultAccountIds = hiddenDefaults,
            )
                .onSuccess {
                    _snackbarEvents.tryEmit("账户已保存")
                    onComplete()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "账户保存失败") }
        }
    }

    fun deleteAccount(accountId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            var completed = false
            try {
                accountMutationMutex.withLock {
                    val currentProfile = userProfileStore.profileFlow.first()
                    val persisted = extendedRepository.getAllAccountsOnce()
                    val activeAccounts = LedgerDashboardCalculator.computeAccountSummaries(
                        persistedAccounts = persisted,
                        allTransactions = emptyList(),
                        hiddenDefaultAccountIds = currentProfile.hiddenDefaultAccountIds,
                    )
                    val target = activeAccounts.firstOrNull { it.docId == accountId }
                    if (target == null) {
                        completed = true
                        return@withLock
                    }
                    if (activeAccounts.size <= 1) {
                        _snackbarEvents.tryEmit("至少保留一个账户")
                        return@withLock
                    }
                    extendedRepository.deleteAccount(accountId)
                        .onSuccess {
                            val idsToHide = LedgerCatalog.defaultAccounts
                                .filter { spec ->
                                    spec.id == accountId || (
                                        spec.id !in currentProfile.hiddenDefaultAccountIds &&
                                            spec.name == target.name &&
                                            persisted.none { it.id == spec.id }
                                        )
                                }
                                .map { it.id }
                            if (idsToHide.isNotEmpty()) {
                                userProfileStore.updateHiddenDefaultAccountIds(currentProfile.hiddenDefaultAccountIds + idsToHide)
                            }
                            if (currentProfile.lastUsedAccount == target.name) {
                                val fallback = activeAccounts.firstOrNull { it.docId != accountId }?.name
                                if (!fallback.isNullOrBlank()) {
                                    userProfileStore.updateLastUsedAccount(fallback)
                                }
                            }
                            _snackbarEvents.tryEmit("已删除账户")
                            completed = true
                        }
                        .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "删除失败") }
                }
                if (completed) onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit(e.localizedMessage ?: "删除失败")
            }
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
                    runCatching { userProfileStore.updateHiddenDefaultAccountIds(emptySet()) }
                    _snackbarEvents.tryEmit("已清空所有本地账本数据")
                    onComplete()
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "清空失败")
                }
        }
    }

    internal val transfers = DataTransferController(viewModelScope, dataTransferRepository, _snackbarEvents)
    internal val echoes = AiEchoController(viewModelScope, repository, aiConfigStore, aiEchoService, _snackbarEvents) {
        dashboardState.value.customCategories
    }

    override fun onCleared() {
        transfers.clearPendingTransfer()
        super.onCleared()
    }

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
