package com.example.widget

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.LedgerFormatters

object LedgerWidgetRenderer {
    private val HeatCellIds = intArrayOf(
        R.id.widget_heat_cell_d0,
        R.id.widget_heat_cell_d1,
        R.id.widget_heat_cell_d2,
        R.id.widget_heat_cell_d3,
        R.id.widget_heat_cell_d4,
        R.id.widget_heat_cell_d5,
        R.id.widget_heat_cell_d6,
    )
    private val HeatLabelIds = intArrayOf(
        R.id.widget_heat_label_d0,
        R.id.widget_heat_label_d1,
        R.id.widget_heat_label_d2,
        R.id.widget_heat_label_d3,
        R.id.widget_heat_label_d4,
        R.id.widget_heat_label_d5,
        R.id.widget_heat_label_d6,
    )
    private val HeatBgDrawables = intArrayOf(
        R.drawable.widget_heat_cell_0,
        R.drawable.widget_heat_cell_1,
        R.drawable.widget_heat_cell_2,
        R.drawable.widget_heat_cell_3,
        R.drawable.widget_heat_cell_4,
    )

    fun buildCompactViews(context: Context, snapshot: LedgerWidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_ledger_compact)
        val expenseText = LedgerFormatters.formatYuan(snapshot.monthlyExpenseCents)
        views.setTextViewText(R.id.widget_month_label, snapshot.monthLabel)
        views.setTextViewText(R.id.widget_expense_amount, expenseText)
        views.setTextViewTextSize(R.id.widget_expense_amount, TypedValue.COMPLEX_UNIT_SP, heroSizeSp(expenseText.length, 25f))

        val limit = snapshot.monthlyBudgetLimitCents
        if (limit != null && limit > 0L) {
            views.setViewVisibility(R.id.widget_budget_group, View.VISIBLE)
            views.setViewVisibility(R.id.widget_today_group, View.GONE)
            val statusText = if (snapshot.isOverBudget) {
                "超支 ${LedgerFormatters.formatCompactYuan(snapshot.budgetOverCents)}"
            } else {
                "剩 ${LedgerFormatters.formatCompactYuan(snapshot.budgetRemainingCents)}"
            }
            views.setTextViewText(R.id.widget_budget_text, statusText)
            views.setViewVisibility(R.id.widget_budget_progress, if (snapshot.isOverBudget) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_budget_progress_over, if (snapshot.isOverBudget) View.VISIBLE else View.GONE)
            views.setProgressBar(R.id.widget_budget_progress, 1000, snapshot.budgetPermille, false)
            views.setProgressBar(R.id.widget_budget_progress_over, 1000, 1000, false)
        } else {
            views.setViewVisibility(R.id.widget_budget_group, View.GONE)
            views.setViewVisibility(R.id.widget_today_group, View.VISIBLE)
            views.setTextViewText(R.id.widget_today_text, "今日 ¥${LedgerFormatters.formatCompactYuan(snapshot.todayExpenseCents)}")
            views.setTextViewText(R.id.widget_count_text, "${snapshot.monthlyRecordCount} 笔")
        }

        views.setOnClickPendingIntent(
            android.R.id.background,
            WidgetLaunchContract.createPendingIntent(context, WidgetLaunchContract.ACTION_OPEN_LEDGER, 1001),
        )
        views.setOnClickPendingIntent(
            R.id.widget_add_btn,
            WidgetLaunchContract.createPendingIntent(context, WidgetLaunchContract.ACTION_ADD_EXPENSE, 1002),
        )
        return views
    }

    fun buildWideViews(context: Context, snapshot: LedgerWidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_ledger_wide)
        val expenseText = LedgerFormatters.formatYuan(snapshot.monthlyExpenseCents)
        views.setTextViewText(R.id.widget_month_label, snapshot.monthLabel)
        views.setTextViewText(R.id.widget_count_badge, "${snapshot.monthlyRecordCount} 笔")
        views.setTextViewText(R.id.widget_expense_amount, expenseText)
        views.setTextViewTextSize(R.id.widget_expense_amount, TypedValue.COMPLEX_UNIT_SP, heroSizeSp(expenseText.length, 26f))

        val limit = snapshot.monthlyBudgetLimitCents
        if (limit != null && limit > 0L) {
            val statusText = if (snapshot.isOverBudget) {
                "超支 ¥${LedgerFormatters.formatCompactYuan(snapshot.budgetOverCents)}"
            } else {
                "预算剩余 ¥${LedgerFormatters.formatCompactYuan(snapshot.budgetRemainingCents)}"
            }
            views.setTextViewText(R.id.widget_sub_metric, statusText)
            views.setViewVisibility(R.id.widget_budget_progress, if (snapshot.isOverBudget) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_budget_progress_over, if (snapshot.isOverBudget) View.VISIBLE else View.GONE)
            views.setProgressBar(R.id.widget_budget_progress, 1000, snapshot.budgetPermille, false)
            views.setProgressBar(R.id.widget_budget_progress_over, 1000, 1000, false)
        } else {
            views.setTextViewText(R.id.widget_sub_metric, "今日支出 ¥${LedgerFormatters.formatCompactYuan(snapshot.todayExpenseCents)}")
            views.setViewVisibility(R.id.widget_budget_progress, View.GONE)
            views.setViewVisibility(R.id.widget_budget_progress_over, View.GONE)
        }

        snapshot.recentSevenDays.take(7).forEachIndexed { idx, day ->
            views.setInt(HeatCellIds[idx], "setBackgroundResource", HeatBgDrawables[day.level.coerceIn(0, 4)])
            views.setTextViewText(HeatLabelIds[idx], day.label)
        }

        val openLedgerPi = WidgetLaunchContract.createPendingIntent(context, WidgetLaunchContract.ACTION_OPEN_LEDGER, 2001)
        views.setOnClickPendingIntent(android.R.id.background, openLedgerPi)
        views.setOnClickPendingIntent(R.id.widget_header_area, openLedgerPi)
        views.setOnClickPendingIntent(R.id.widget_hero_area, openLedgerPi)
        views.setOnClickPendingIntent(
            R.id.widget_heatmap_area,
            WidgetLaunchContract.createPendingIntent(context, WidgetLaunchContract.ACTION_OPEN_STATS, 2002),
        )
        views.setOnClickPendingIntent(
            R.id.widget_add_expense_btn,
            WidgetLaunchContract.createPendingIntent(context, WidgetLaunchContract.ACTION_ADD_EXPENSE, 2003),
        )
        views.setOnClickPendingIntent(
            R.id.widget_add_transfer_btn,
            WidgetLaunchContract.createPendingIntent(context, WidgetLaunchContract.ACTION_ADD_TRANSFER, 2004),
        )
        return views
    }

    private fun heroSizeSp(length: Int, base: Float): Float = when {
        length <= 7 -> base
        length <= 9 -> base - 3f
        length <= 11 -> base - 5.5f
        else -> base - 8f
    }
}
