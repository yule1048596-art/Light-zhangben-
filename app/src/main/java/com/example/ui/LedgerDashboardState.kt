package com.example.ui

import androidx.compose.ui.graphics.Color
import com.example.data.AccountRecord
import com.example.data.AccountType
import com.example.data.CalendarDaySlot
import com.example.data.CategoryBudgetRecord
import com.example.data.CustomCategoryRecord
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.MonthlyBudgetRecord
import com.example.data.RecurringRuleRecord
import com.example.data.SpendingHeatmapData
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.WeekStripDay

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
    val monthlyMemories: List<TransactionRecord> = emptyList(),
    val annualMemories: List<TransactionRecord> = emptyList(),
    val allMemories: List<TransactionRecord> = emptyList(),
)

internal data class FilterInputs(
    val selectedMonth: String,
    val selectedYear: Int,
    val selectedStatsDayKey: String,
    val query: String,
    val filterType: TransactionType?,
    val statsType: TransactionType,
    val selectedCalendarDayKey: String?,
)

internal data class ExtendedDataBundle(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val budgets: List<MonthlyBudgetRecord> = emptyList(),
    val categoryBudgets: List<CategoryBudgetRecord> = emptyList(),
    val customCategories: List<CustomCategoryRecord> = emptyList(),
    val accounts: List<AccountRecord> = emptyList(),
    val hiddenDefaultAccountIds: Set<String> = emptySet(),
    val recurringRules: List<RecurringRuleRecord> = emptyList(),
)
