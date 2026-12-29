package com.example

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.LedgerDateUtils
import com.example.data.RefundKind
import com.example.data.local.LedgerDatabase
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionRefundEntity
import com.example.widget.LedgerWidgetDataLoader
import com.example.widget.LedgerWidgetRenderer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetTest {
    private lateinit var context: Context
    private lateinit var db: LedgerDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `empty database builds safe snapshot and inflates both RemoteViews`() = runTest {
        val snap = LedgerWidgetDataLoader.loadSnapshot(db.ledgerDao())
        assertEquals(0L, snap.monthlyExpenseCents)
        assertEquals(0, snap.monthlyRecordCount)
        assertEquals(7, snap.recentSevenDays.size)
        assertEquals("今", snap.recentSevenDays.last().label)

        val compactParent = FrameLayout(context)
        val compactView = LedgerWidgetRenderer.buildCompactViews(context, snap).apply(context, compactParent)
        assertEquals("¥0.00", compactView.findViewById<TextView>(R.id.widget_expense_amount).text.toString())
        assertEquals(View.VISIBLE, compactView.findViewById<View>(R.id.widget_today_group).visibility)
        assertEquals(View.GONE, compactView.findViewById<View>(R.id.widget_budget_group).visibility)

        val wideParent = FrameLayout(context)
        val wideView = LedgerWidgetRenderer.buildWideViews(context, snap).apply(context, wideParent)
        assertEquals("¥0.00", wideView.findViewById<TextView>(R.id.widget_expense_amount).text.toString())
        assertEquals("0 笔", wideView.findViewById<TextView>(R.id.widget_count_badge).text.toString())
        assertEquals("今", wideView.findViewById<TextView>(R.id.widget_heat_label_d6).text.toString())
    }

    @Test
    fun `snapshot applies net refunds, budget states, and 7-day heatmap levels`() = runTest {
        val dao = db.ledgerDao()
        val cal = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 29, 14, 0, 0)
        }
        val now = cal.timeInMillis
        val ym = LedgerDateUtils.yearMonthFromMillis(now)
        val twoDaysAgo = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -2) }.timeInMillis

        // Paid ¥154.60 today via Alipay with ¥50 AA split -> net ¥104.60
        dao.upsertTransaction(TransactionEntity("t1", "EXPENSE", 15460L, "food", "聚餐", "支付宝", null, now, ym, now, now))
        dao.upsertTransactionRefund(TransactionRefundEntity("r1", "t1", RefundKind.AA_SPLIT.name, 5000L, "微信支付", "AA", now, now, now))
        // ¥200 spent 2 days ago (highest day -> level 4)
        dao.upsertTransaction(TransactionEntity("t2", "EXPENSE", 20000L, "shopping", "外套", "银行卡", null, twoDaysAgo, ym, now, now))
        // Income must not inflate expense
        dao.upsertTransaction(TransactionEntity("t3", "INCOME", 50000L, "salary", "补贴", "银行卡", null, now, ym, now, now))
        // Budget ¥500 -> remaining ¥195.40
        dao.upsertMonthlyBudget(MonthlyBudgetEntity(ym, 50000L, now, now))

        val snap = LedgerWidgetDataLoader.loadSnapshot(dao, now)
        assertEquals(30460L, snap.monthlyExpenseCents)
        assertEquals(50000L, snap.monthlyIncomeCents)
        assertEquals(10460L, snap.todayExpenseCents)
        assertEquals(3, snap.monthlyRecordCount)
        assertFalse(snap.isOverBudget)
        assertEquals(19540L, snap.budgetRemainingCents)
        assertEquals(4, snap.recentSevenDays[4].level)
        assertTrue(snap.recentSevenDays[6].level in 1..3)

        val compactView = LedgerWidgetRenderer.buildCompactViews(context, snap).apply(context, FrameLayout(context))
        assertEquals("12月支出", compactView.findViewById<TextView>(R.id.widget_month_label).text.toString())
        assertEquals("¥304.60", compactView.findViewById<TextView>(R.id.widget_expense_amount).text.toString())
        assertEquals(View.VISIBLE, compactView.findViewById<View>(R.id.widget_budget_group).visibility)
        assertEquals("剩 195.40", compactView.findViewById<TextView>(R.id.widget_budget_text).text.toString())
        assertEquals(View.VISIBLE, compactView.findViewById<View>(R.id.widget_budget_progress).visibility)

        // Over-budget switches to over progress bar
        dao.upsertMonthlyBudget(MonthlyBudgetEntity(ym, 10000L, now, now))
        val overSnap = LedgerWidgetDataLoader.loadSnapshot(dao, now)
        assertTrue(overSnap.isOverBudget)
        val wideView = LedgerWidgetRenderer.buildWideViews(context, overSnap).apply(context, FrameLayout(context))
        assertEquals(View.VISIBLE, wideView.findViewById<View>(R.id.widget_budget_progress_over).visibility)
        assertTrue(wideView.findViewById<TextView>(R.id.widget_sub_metric).text.toString().startsWith("超支"))
    }
}
