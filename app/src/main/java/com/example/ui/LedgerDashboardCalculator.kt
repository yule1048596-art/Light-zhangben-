package com.example.ui

import com.example.data.AccountRecord
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.RecurringRuleRecord
import com.example.data.SpendingHeatmapBuilder
import com.example.data.TransactionRecord
import com.example.data.TransactionRefundRecord
import com.example.data.TransactionType
import java.util.Calendar

internal object LedgerDashboardCalculator {
    fun buildDashboardState(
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
                    rec.memoryNote.lowercase().contains(trimmedQuery) ||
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
        val accountSummaries = computeAccountSummaries(ext.accounts, allTransactions, ext.hiddenDefaultAccountIds)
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
        val allMemories = allTransactions.filter { it.hasMemory }
        val monthlyMemories = allMemories.filter { it.yearMonth == inputs.selectedMonth }
        val annualMemories = allMemories.filter { it.yearMonth.startsWith("${inputs.selectedYear}-") }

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
            monthlyMemories = monthlyMemories,
            annualMemories = annualMemories,
            allMemories = allMemories,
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

    internal fun computeAccountSummaries(
        persistedAccounts: List<AccountRecord>,
        allTransactions: List<TransactionRecord>,
        hiddenDefaultAccountIds: Set<String> = emptySet(),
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
        LedgerCatalog.defaultAccounts
            .filter { it.id !in hiddenDefaultAccountIds }
            .forEach { spec ->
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
}
