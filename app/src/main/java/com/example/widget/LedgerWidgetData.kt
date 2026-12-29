package com.example.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.data.LedgerDateUtils
import com.example.data.TransactionType
import com.example.data.local.LedgerDao
import java.util.Calendar

object WidgetLaunchContract {
    const val ACTION_OPEN_LEDGER = "com.aistudio.qingledger.action.OPEN_LEDGER"
    const val ACTION_ADD_EXPENSE = "com.aistudio.qingledger.action.ADD_EXPENSE"
    const val ACTION_ADD_INCOME = "com.aistudio.qingledger.action.ADD_INCOME"
    const val ACTION_ADD_TRANSFER = "com.aistudio.qingledger.action.ADD_TRANSFER"
    const val ACTION_OPEN_STATS = "com.aistudio.qingledger.action.OPEN_STATS"

    val supportedActions: Set<String> = setOf(
        ACTION_OPEN_LEDGER,
        ACTION_ADD_EXPENSE,
        ACTION_ADD_INCOME,
        ACTION_ADD_TRANSFER,
        ACTION_OPEN_STATS,
    )

    fun createLaunchIntent(context: Context, action: String): Intent =
        Intent(context, MainActivity::class.java).apply {
            this.action = action
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun createPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            createLaunchIntent(context, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

data class WidgetHeatDay(val dayKey: String, val label: String, val amountCents: Long, val level: Int)

data class LedgerWidgetSnapshot(
    val yearMonth: String,
    val monthLabel: String,
    val monthlyExpenseCents: Long,
    val monthlyIncomeCents: Long,
    val monthlyBalanceCents: Long,
    val monthlyRecordCount: Int,
    val todayExpenseCents: Long,
    val monthlyBudgetLimitCents: Long?,
    val recentSevenDays: List<WidgetHeatDay>,
) {
    val budgetOverCents: Long get() = monthlyBudgetLimitCents?.let { (monthlyExpenseCents - it).coerceAtLeast(0L) } ?: 0L
    val budgetRemainingCents: Long get() = monthlyBudgetLimitCents?.let { (it - monthlyExpenseCents).coerceAtLeast(0L) } ?: 0L
    val isOverBudget: Boolean get() = monthlyBudgetLimitCents != null && monthlyBudgetLimitCents > 0L && monthlyExpenseCents > monthlyBudgetLimitCents
    val budgetPermille: Int
        get() {
            val limit = monthlyBudgetLimitCents ?: return 0
            if (limit <= 0L) return 0
            return ((monthlyExpenseCents.toDouble() / limit.toDouble()) * 1000.0).toInt().coerceIn(0, 1000)
        }
}

object LedgerWidgetDataLoader {
    private val WeekSingleLabels = arrayOf("日", "一", "二", "三", "四", "五", "六")

    suspend fun loadSnapshot(dao: LedgerDao, nowMillis: Long = System.currentTimeMillis()): LedgerWidgetSnapshot {
        val transactions = dao.getAllTransactionsOnce()
        val refunds = dao.getAllTransactionRefundsOnce()
        val budgets = dao.getAllMonthlyBudgetsOnce()

        val yearMonth = LedgerDateUtils.yearMonthFromMillis(nowMillis)
        val monthNum = yearMonth.split("-").getOrNull(1)?.toIntOrNull() ?: 1
        val todayKey = LedgerDateUtils.dayKey(nowMillis)
        val refundedByParent = refunds.groupBy { it.parentTransactionId }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        val monthRecords = transactions.filter { it.yearMonth == yearMonth }
        var monthlyExpense = 0L
        var monthlyIncome = 0L
        var todayExpense = 0L
        val dailyExpense = mutableMapOf<String, Long>()

        transactions.forEach { tx ->
            val type = TransactionType.fromRaw(tx.type)
            val net = if (type == TransactionType.EXPENSE) {
                (tx.amountCents - (refundedByParent[tx.id] ?: 0L)).coerceAtLeast(0L)
            } else tx.amountCents
            if (type == TransactionType.EXPENSE && net > 0L) {
                val dk = LedgerDateUtils.dayKey(tx.occurredAtMillis)
                dailyExpense[dk] = (dailyExpense[dk] ?: 0L) + net
                if (dk == todayKey) todayExpense += net
            }
            if (tx.yearMonth == yearMonth) {
                when (type) {
                    TransactionType.EXPENSE -> monthlyExpense += net
                    TransactionType.INCOME -> monthlyIncome += tx.amountCents
                    TransactionType.TRANSFER -> Unit
                }
            }
        }

        return LedgerWidgetSnapshot(
            yearMonth = yearMonth,
            monthLabel = "${monthNum}月支出",
            monthlyExpenseCents = monthlyExpense,
            monthlyIncomeCents = monthlyIncome,
            monthlyBalanceCents = monthlyIncome - monthlyExpense,
            monthlyRecordCount = monthRecords.size,
            todayExpenseCents = todayExpense,
            monthlyBudgetLimitCents = budgets.firstOrNull { it.yearMonth == yearMonth }?.limitCents?.takeIf { it > 0L },
            recentSevenDays = buildRecentSevenDays(nowMillis, dailyExpense),
        )
    }

    private fun buildRecentSevenDays(nowMillis: Long, dailyExpense: Map<String, Long>): List<WidgetHeatDay> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val keys = (6 downTo 0).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val dk = LedgerDateUtils.dayKey(c.timeInMillis)
            val label = if (offset == 0) "今" else WeekSingleLabels[(c.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            Triple(dk, label, dailyExpense[dk] ?: 0L)
        }
        val maxVal = keys.maxOfOrNull { it.third } ?: 0L
        return keys.map { (dk, label, amt) ->
            val level = when {
                amt <= 0L || maxVal <= 0L -> 0
                amt * 4L <= maxVal -> 1
                amt * 2L <= maxVal -> 2
                amt * 4L <= maxVal * 3L -> 3
                else -> 4
            }
            WidgetHeatDay(dayKey = dk, label = label, amountCents = amt, level = level)
        }
    }
}
