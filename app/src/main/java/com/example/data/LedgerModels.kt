package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.CatBonus
import com.example.ui.theme.CatEducation
import com.example.ui.theme.CatEntertainment
import com.example.ui.theme.CatFood
import com.example.ui.theme.CatGift
import com.example.ui.theme.CatHealth
import com.example.ui.theme.CatHousing
import com.example.ui.theme.CatInvest
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatPartTime
import com.example.ui.theme.CatSalary
import com.example.ui.theme.CatShopping
import com.example.ui.theme.CatTransport
import com.example.ui.theme.ForestEmerald
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class TransactionType(val label: String) {
    EXPENSE("支出"),
    INCOME("收入"),
    TRANSFER("转账");

    companion object {
        fun fromRaw(raw: String): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class AccountType(val label: String, val iconName: String) {
    EWALLET("电子钱包", "smartphone"),
    BANK("银行卡", "landmark"),
    CASH("现金", "banknote"),
    CREDIT("信用卡", "credit-card"),
    INVEST("理财账户", "piggy-bank");

    companion object {
        fun fromRaw(raw: String): AccountType =
            entries.firstOrNull { it.name == raw } ?: EWALLET
    }
}

enum class RecurringFrequency(val label: String) {
    MONTHLY("按月"),
    WEEKLY("按周");

    companion object {
        fun fromRaw(raw: String): RecurringFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class RefundKind(val label: String, val iconName: String) {
    REFUND("退款", "rotate-ccw"),
    REIMBURSEMENT("报销", "hand-coins"),
    AA_SPLIT("AA 分摊", "users");

    companion object {
        fun fromRaw(raw: String): RefundKind =
            entries.firstOrNull { it.name == raw } ?: REFUND
    }
}

data class TransactionRefundRecord(
    val id: String = "",
    val parentTransactionId: String = "",
    val kind: String = RefundKind.REFUND.name,
    val amountCents: Long = 0L,
    val accountName: String = "微信支付",
    val note: String = "",
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
) {
    fun resolvedKind(): RefundKind = RefundKind.fromRaw(kind)
}

data class LedgerCategory(
    val id: String,
    val name: String,
    val type: TransactionType,
    val iconName: String,
    val color: Color,
    val isCustom: Boolean = false,
    val iconKey: String = "other",
    val colorHex: String = "#145A4A",
)

data class IconOption(val key: String, val label: String, val iconName: String)

object LedgerCatalog {
    val expenseCategories: List<LedgerCategory> = listOf(
        LedgerCategory("food", "餐饮美食", TransactionType.EXPENSE, "utensils", CatFood, false, "food", "#D45B43"),
        LedgerCategory("transport", "交通出行", TransactionType.EXPENSE, "bus", CatTransport, false, "transport", "#2D768F"),
        LedgerCategory("shopping", "购物消费", TransactionType.EXPENSE, "shopping-bag", CatShopping, false, "shopping", "#C46D9E"),
        LedgerCategory("housing", "居家房租", TransactionType.EXPENSE, "house", CatHousing, false, "housing", "#7B68A6"),
        LedgerCategory("entertainment", "休闲娱乐", TransactionType.EXPENSE, "clapperboard", CatEntertainment, false, "entertainment", "#D18A2E"),
        LedgerCategory("health", "医疗健康", TransactionType.EXPENSE, "heart-pulse", CatHealth, false, "health", "#2E8B6E"),
        LedgerCategory("education", "学习提升", TransactionType.EXPENSE, "graduation-cap", CatEducation, false, "education", "#4A6FA5"),
        LedgerCategory("other_expense", "其他支出", TransactionType.EXPENSE, "ellipsis", CatOther, false, "other", "#6E7A76"),
    )

    val incomeCategories: List<LedgerCategory> = listOf(
        LedgerCategory("salary", "工资薪水", TransactionType.INCOME, "wallet", CatSalary, false, "wallet", "#1E825C"),
        LedgerCategory("bonus", "奖金绩效", TransactionType.INCOME, "award", CatBonus, false, "payments", "#C88A2E"),
        LedgerCategory("investment", "理财收益", TransactionType.INCOME, "trending-up", CatInvest, false, "invest", "#2C7B99"),
        LedgerCategory("part_time", "兼职副业", TransactionType.INCOME, "briefcase", CatPartTime, false, "work", "#5E7A4B"),
        LedgerCategory("gift", "红包礼金", TransactionType.INCOME, "gift", CatGift, false, "gift", "#D46A6A"),
        LedgerCategory("other_income", "其他收入", TransactionType.INCOME, "landmark", CatOther, false, "bank", "#6E7A76"),
    )

    val transferCategory = LedgerCategory(
        id = "transfer",
        name = "账户转账",
        type = TransactionType.TRANSFER,
        iconName = "arrow-left-right",
        color = ForestEmerald,
        isCustom = false,
        iconKey = "transfer",
        colorHex = "#145A4A",
    )

    val allBuiltInCategories: List<LedgerCategory> = expenseCategories + incomeCategories
    val reservedCategoryIds: Set<String> = (allBuiltInCategories.map { it.id } + transferCategory.id).toSet()

    val customIconOptions: List<IconOption> = listOf(
        IconOption("coffee", "咖啡", "coffee"),
        IconOption("pets", "宠物", "paw-print"),
        IconOption("fitness", "健身", "dumbbell"),
        IconOption("flight", "旅行", "plane"),
        IconOption("devices", "数码", "laptop"),
        IconOption("clothes", "服饰", "shirt"),
        IconOption("games", "游戏", "gamepad-2"),
        IconOption("music", "音乐", "headphones"),
        IconOption("cake", "甜品", "cake"),
        IconOption("child", "亲子", "baby"),
        IconOption("sparkle", "美妆", "flower-2"),
        IconOption("savings", "储蓄", "piggy-bank"),
        IconOption("food", "餐饮", "utensils"),
        IconOption("shopping", "购物", "shopping-bag"),
        IconOption("wallet", "钱包", "wallet"),
        IconOption("gift", "礼金", "gift"),
    )

    val customColorHexPalette: List<String> = listOf(
        "#145A4A", "#D45B43", "#C88A2E", "#2D768F",
        "#7B68A6", "#C46D9E", "#2E8B6E", "#4A6FA5",
    )

    data class DefaultAccountSpec(
        val id: String,
        val name: String,
        val type: AccountType,
        val colorHex: String,
    )

    val defaultAccounts: List<DefaultAccountSpec> = listOf(
        DefaultAccountSpec("default_wechat", "微信支付", AccountType.EWALLET, "#1E825C"),
        DefaultAccountSpec("default_alipay", "支付宝", AccountType.EWALLET, "#2D768F"),
        DefaultAccountSpec("default_bank", "银行卡", AccountType.BANK, "#145A4A"),
        DefaultAccountSpec("default_cash", "现金", AccountType.CASH, "#C88A2E"),
        DefaultAccountSpec("default_credit", "信用卡", AccountType.CREDIT, "#D45B43"),
    )

    val defaultAccountIds: Set<String> = defaultAccounts.mapTo(HashSet()) { it.id }

    val accounts: List<String> = defaultAccounts.map { it.name }

    fun iconNameForKey(key: String): String {
        return customIconOptions.firstOrNull { it.key == key }?.iconName
            ?: allBuiltInCategories.firstOrNull { it.iconKey == key }?.iconName
            ?: "ellipsis"
    }

    fun parseColorHex(hex: String, fallback: Color = ForestEmerald): Color {
        return try {
            val cleaned = hex.removePrefix("#")
            if (cleaned.length == 6) {
                Color(("FF$cleaned").toLong(16))
            } else {
                fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    fun categoriesFor(
        type: TransactionType,
        customCategories: List<LedgerCategory> = emptyList(),
    ): List<LedgerCategory> {
        if (type == TransactionType.TRANSFER) return listOf(transferCategory)
        val builtIn = if (type == TransactionType.EXPENSE) expenseCategories else incomeCategories
        val custom = customCategories.filter { it.type == type }
        return builtIn + custom
    }

    fun findCategory(
        id: String,
        type: TransactionType,
        customCategories: List<LedgerCategory> = emptyList(),
    ): LedgerCategory {
        if (type == TransactionType.TRANSFER || id == "transfer") return transferCategory
        val validForType = categoriesFor(type, customCategories)
        return validForType.firstOrNull { it.id == id } ?: validForType.last()
    }
}

enum class AiQuoteKind(val label: String, val iconName: String) {
    POEM("诗句", "feather"),
    LYRIC("歌词", "music"),
    ESSAY("书影", "bookmark"),
    MEME("会心一笑", "smile");

    companion object {
        fun fromRaw(raw: String?): AiQuoteKind =
            entries.firstOrNull { it.name == raw?.trim()?.uppercase() } ?: ESSAY
    }
}

data class TransactionAiEcho(
    val title: String = "",
    val reply: String = "",
    val quote: String = "",
    val quoteSource: String = "",
    val quoteKind: String = "",
    val followUpQuestion: String = "",
    val userFollowUpReply: String = "",
    val followUpClosing: String = "",
    val generatedAtMillis: Long = 0L,
) {
    val hasEcho: Boolean
        get() = title.isNotBlank() || reply.isNotBlank() || quote.isNotBlank()

    val hasPendingFollowUp: Boolean
        get() = followUpQuestion.isNotBlank() && userFollowUpReply.isBlank()

    fun resolvedQuoteKind(): AiQuoteKind = AiQuoteKind.fromRaw(quoteKind)
}

data class TransactionRecord(
    val id: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val categoryId: String = "food",
    val note: String = "",
    val accountName: String = "微信支付",
    val toAccountName: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val yearMonth: String = LedgerDateUtils.currentYearMonth(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val refundedCents: Long = 0L,
    val refunds: List<TransactionRefundRecord> = emptyList(),
    val memoryNote: String = "",
    val photoFileNames: List<String> = emptyList(),
    val aiEcho: TransactionAiEcho = TransactionAiEcho(),
) {
    fun resolvedType(): TransactionType = TransactionType.fromRaw(type)

    val hasMemory: Boolean
        get() = memoryNote.isNotBlank() || photoFileNames.isNotEmpty()

    val netAmountCents: Long
        get() = if (resolvedType() == TransactionType.EXPENSE) {
            (amountCents - refundedCents).coerceAtLeast(0L)
        } else {
            amountCents
        }

    val remainingRefundableCents: Long
        get() = if (resolvedType() == TransactionType.EXPENSE) {
            (amountCents - refundedCents).coerceAtLeast(0L)
        } else {
            0L
        }

    fun refundSummaryBadge(): String? {
        if (refundedCents <= 0L) return null
        val kinds = refunds.map { it.resolvedKind() }.distinct()
        return when (kinds.singleOrNull()) {
            RefundKind.REFUND -> if (netAmountCents == 0L) "全额退款" else "已退 ${LedgerFormatters.formatYuan(refundedCents)}"
            RefundKind.REIMBURSEMENT -> if (netAmountCents == 0L) "已全额报销" else "已报销 ${LedgerFormatters.formatYuan(refundedCents)}"
            RefundKind.AA_SPLIT -> "AA ${LedgerFormatters.formatYuan(refundedCents)}"
            null -> if (netAmountCents == 0L) "全额冲抵" else "冲抵 ${LedgerFormatters.formatYuan(refundedCents)}"
        }
    }
}

data class MonthlyBudgetRecord(
    val id: String = "",
    val yearMonth: String = LedgerDateUtils.currentYearMonth(),
    val limitCents: Long = 0L,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
)

data class CategoryBudgetRecord(
    val id: String = "",
    val yearMonth: String = LedgerDateUtils.currentYearMonth(),
    val categoryId: String = "",
    val limitCents: Long = 0L,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
)

data class CustomCategoryRecord(
    val id: String = "",
    val name: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val iconKey: String = "coffee",
    val colorHex: String = "#145A4A",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
) {
    fun toLedgerCategory(): LedgerCategory = LedgerCategory(
        id = id,
        name = name.ifBlank { "自定义" },
        type = TransactionType.fromRaw(type),
        iconName = LedgerCatalog.iconNameForKey(iconKey),
        color = LedgerCatalog.parseColorHex(colorHex),
        isCustom = true,
        iconKey = iconKey,
        colorHex = colorHex,
    )
}

data class AccountRecord(
    val id: String = "",
    val name: String = "",
    val accountType: String = AccountType.EWALLET.name,
    val initialBalanceCents: Long = 0L,
    val colorHex: String = "#145A4A",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
) {
    fun resolvedAccountType(): AccountType = AccountType.fromRaw(accountType)
}

data class RecurringRuleRecord(
    val id: String = "",
    val title: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val categoryId: String = "housing",
    val accountName: String = "银行卡",
    val note: String = "",
    val frequency: String = RecurringFrequency.MONTHLY.name,
    val dayOfPeriod: Long = 1L,
    val active: Boolean = true,
    val autoPost: Boolean = true,
    val lastPostedPeriod: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
) {
    fun resolvedType(): TransactionType = TransactionType.fromRaw(type)
    fun resolvedFrequency(): RecurringFrequency = RecurringFrequency.fromRaw(frequency)
}

object LedgerFormatters {
    private val currencyFormat = DecimalFormat("#,##0.00")

    fun formatUnsignedYuan(cents: Long): String {
        val absYuan = kotlin.math.abs(cents) / 100.0
        return currencyFormat.format(absYuan)
    }

    fun formatYuan(cents: Long, showSign: Boolean = false): String {
        val absYuan = kotlin.math.abs(cents) / 100.0
        val formatted = currencyFormat.format(absYuan)
        return when {
            cents < 0 -> "-¥$formatted"
            showSign && cents > 0 -> "+¥$formatted"
            else -> "¥$formatted"
        }
    }

    fun formatCompactYuan(cents: Long): String {
        val yuan = cents / 100.0
        return if (cents % 100L == 0L) {
            DecimalFormat("#,##0").format(yuan)
        } else {
            currencyFormat.format(yuan)
        }
    }

    fun formatShortTileYuan(cents: Long): String {
        val absYuan = kotlin.math.abs(cents) / 100.0
        return when {
            absYuan >= 10000 -> String.format(Locale.US, "%.1fw", absYuan / 10000.0)
            absYuan >= 1000 -> String.format(Locale.US, "%.1fk", absYuan / 1000.0)
            cents % 100L == 0L -> (kotlin.math.abs(cents) / 100L).toString()
            else -> String.format(Locale.US, "%.0f", absYuan)
        }
    }

    fun parseYuanToCents(input: String, allowNegative: Boolean = false, allowZero: Boolean = false): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            val cents = bd.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            val minBound = if (allowNegative) -100_000_000_000L else if (allowZero) 0L else 1L
            if (cents in minBound..100_000_000_000L) cents else null
        } catch (_: Exception) {
            null
        }
    }
}

data class CalendarDaySlot(
    val dayOfMonth: Int?,
    val dayKey: String?,
    val isToday: Boolean = false,
)

data class WeekStripDay(
    val dayKey: String,
    val dayOfMonth: Int,
    val weekLabel: String,
    val isToday: Boolean = false,
    val recordCount: Int = 0,
    val hasExpense: Boolean = false,
    val hasIncome: Boolean = false,
)

data class HeatmapDayCell(
    val dayKey: String,
    val month: Int,
    val dayOfMonth: Int,
    val dayOfWeekSun0: Int, // 0=Sun..6=Sat
    val amountCents: Long,
    val recordCount: Int,
    val level: Int, // 0..4
    val inRange: Boolean = true,
    val isToday: Boolean = false,
)

data class HeatmapMonthLabel(
    val weekIndex: Int,
    val label: String,
)

data class SpendingHeatmapData(
    val weeks: List<List<HeatmapDayCell?>>, // Each week column has 7 slots (0=Sun..6=Sat)
    val monthLabels: List<HeatmapMonthLabel>,
    val activeDaysCount: Int,
    val totalAmountCents: Long,
    val peakDay: HeatmapDayCell?,
)

object LedgerDateUtils {
    private val WeekDayShortLabels = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
    private val WeekDaySingleLabels = arrayOf("一", "二", "三", "四", "五", "六", "日")
    private val DayKeyFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    private val TimeFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }

    fun currentYearMonth(): String = yearMonthFromMillis(System.currentTimeMillis())

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun yearOf(yearMonth: String): Int =
        yearMonth.split("-").getOrNull(0)?.toIntOrNull() ?: currentYear()

    fun yearMonthOf(dayKey: String): String {
        val parts = dayKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull()
        val month = parts.getOrNull(1)?.toIntOrNull()
        return if (year != null && month != null && month in 1..12) {
            String.format(Locale.US, "%04d-%02d", year, month)
        } else {
            currentYearMonth()
        }
    }

    fun parseDayKey(dayKey: String): Triple<Int, Int, Int>? {
        val parts = dayKey.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val d = parts.getOrNull(2)?.toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Triple(y, m, d)
    }

    fun formatDayKey(year: Int, month: Int, day: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun shiftDayKey(dayKey: String, deltaDays: Int): String {
        val (y, m, d) = parseDayKey(dayKey) ?: return todayKey()
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d)
            add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        return formatDayKey(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun formatChineseDayTitle(dayKey: String): String {
        val (_, m, d) = parseDayKey(dayKey) ?: return dayKey
        return "${m}月${d}日"
    }

    fun formatChineseDaySubtitle(dayKey: String): String {
        val (y, m, d) = parseDayKey(dayKey) ?: return ""
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d)
        }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val week = WeekDayShortLabels[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        return when {
            isSameDay(cal, today) -> "今天 ${y}年 $week"
            isSameDay(cal, yesterday) -> "昨天 ${y}年 $week"
            else -> "${y}年 $week"
        }
    }

    fun buildWeekStrip(dayKey: String): List<WeekStripDay> {
        val (y, m, d) = parseDayKey(dayKey) ?: return emptyList()
        val anchor = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d)
        }
        val offsetFromMonday = (anchor.get(Calendar.DAY_OF_WEEK) + 5) % 7
        anchor.add(Calendar.DAY_OF_YEAR, -offsetFromMonday)
        val today = todayKey()
        return (0..6).map { idx ->
            val key = formatDayKey(
                anchor.get(Calendar.YEAR),
                anchor.get(Calendar.MONTH) + 1,
                anchor.get(Calendar.DAY_OF_MONTH),
            )
            val dom = anchor.get(Calendar.DAY_OF_MONTH)
            anchor.add(Calendar.DAY_OF_YEAR, 1)
            WeekStripDay(
                dayKey = key,
                dayOfMonth = dom,
                weekLabel = WeekDaySingleLabels[idx],
                isToday = key == today,
            )
        }
    }

    fun monthsOfYear(year: Int): List<String> =
        (1..12).map { m -> String.format(Locale.US, "%04d-%02d", year, m) }

    fun yearMonthFromMillis(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: currentYear()
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatChineseYearMonth(yearMonth: String): String {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0) ?: ""
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
        return "${year}年${month}月"
    }

    fun formatShortMonth(yearMonth: String): String {
        val month = yearMonth.split("-").getOrNull(1)?.toIntOrNull() ?: 1
        return "${month}月"
    }

    fun dayKey(millis: Long): String =
        DayKeyFormat.get()!!.format(Date(millis))

    fun todayKey(): String = dayKey(System.currentTimeMillis())

    fun currentPeriodKey(frequency: RecurringFrequency): String =
        currentPeriodKey(frequency, System.currentTimeMillis())

    fun currentPeriodKey(frequency: RecurringFrequency, nowMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (frequency) {
            RecurringFrequency.MONTHLY -> yearMonthFromMillis(nowMillis)
            RecurringFrequency.WEEKLY -> {
                // Anchor weekly period key on ISO Monday date (yyyy-MM-dd) so cross-year weeks never split.
                val dowMon1 = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Mon=0..Sun=6
                cal.add(Calendar.DAY_OF_YEAR, -dowMon1)
                "W-${dayKey(cal.timeInMillis)}"
            }
        }
    }

    fun isDayReachedInCurrentPeriod(
        frequency: RecurringFrequency,
        dayOfPeriod: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (frequency) {
            RecurringFrequency.MONTHLY -> {
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.get(Calendar.DAY_OF_MONTH) >= dayOfPeriod.coerceIn(1, maxDay)
            }
            RecurringFrequency.WEEKLY -> {
                val todayMon1 = ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1 // Mon=1..Sun=7
                todayMon1 >= dayOfPeriod.coerceIn(1, 7)
            }
        }
    }

    fun isTodayBillingDay(
        frequency: RecurringFrequency,
        dayOfPeriod: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (frequency) {
            RecurringFrequency.MONTHLY -> {
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.get(Calendar.DAY_OF_MONTH) == dayOfPeriod.coerceIn(1, maxDay)
            }
            RecurringFrequency.WEEKLY -> {
                val todayMon1 = ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
                todayMon1 == dayOfPeriod.coerceIn(1, 7)
            }
        }
    }

    fun isRuleDueInCurrentPeriod(
        rule: RecurringRuleRecord,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!rule.active) return false
        val freq = rule.resolvedFrequency()
        val period = currentPeriodKey(freq, nowMillis)
        if (rule.lastPostedPeriod == period) return false
        return isDayReachedInCurrentPeriod(freq, rule.dayOfPeriod.toInt(), nowMillis)
    }

    fun scheduledMillisForCurrentPeriod(
        frequency: RecurringFrequency,
        dayOfPeriod: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        when (frequency) {
            RecurringFrequency.MONTHLY -> {
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, dayOfPeriod.coerceIn(1, maxDay))
            }
            RecurringFrequency.WEEKLY -> {
                val dowMon0 = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
                val targetMon0 = dayOfPeriod.coerceIn(1, 7) - 1
                cal.add(Calendar.DAY_OF_YEAR, targetMon0 - dowMon0)
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, 9)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return minOf(cal.timeInMillis, nowMillis)
    }

    fun daysUntilNextBilling(
        rule: RecurringRuleRecord,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        val freq = rule.resolvedFrequency()
        val day = rule.dayOfPeriod.toInt()
        val currentPeriod = currentPeriodKey(freq, nowMillis)
        val alreadyPosted = rule.lastPostedPeriod == currentPeriod
        if (!alreadyPosted && isDayReachedInCurrentPeriod(freq, day, nowMillis)) return 0

        val today = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = Calendar.getInstance().apply { timeInMillis = today.timeInMillis }
        when (freq) {
            RecurringFrequency.MONTHLY -> {
                if (alreadyPosted) {
                    next.set(Calendar.DAY_OF_MONTH, 1)
                    next.add(Calendar.MONTH, 1)
                }
                val maxDay = next.getActualMaximum(Calendar.DAY_OF_MONTH)
                next.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
            }
            RecurringFrequency.WEEKLY -> {
                val todayMon0 = (next.get(Calendar.DAY_OF_WEEK) + 5) % 7
                val targetMon0 = day.coerceIn(1, 7) - 1
                val delta = if (alreadyPosted) (7 - todayMon0) + targetMon0 else (targetMon0 - todayMon0).coerceAtLeast(0)
                next.add(Calendar.DAY_OF_YEAR, delta)
            }
        }
        var days = 0
        val cursor = Calendar.getInstance().apply { timeInMillis = today.timeInMillis }
        while (cursor.before(next) && days < 62) {
            cursor.add(Calendar.DAY_OF_YEAR, 1)
            days++
        }
        return days
    }

    fun monthlyEquivalentCents(rule: RecurringRuleRecord): Long = when (rule.resolvedFrequency()) {
        RecurringFrequency.MONTHLY -> rule.amountCents
        RecurringFrequency.WEEKLY -> (rule.amountCents * 52L + 6L) / 12L
    }

    fun formatRecurringSchedule(frequency: RecurringFrequency, dayOfPeriod: Int): String {
        return when (frequency) {
            RecurringFrequency.MONTHLY -> "每月 ${dayOfPeriod.coerceIn(1, 31)} 日"
            RecurringFrequency.WEEKLY -> {
                val names = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                "每${names[(dayOfPeriod - 1).coerceIn(0, 6)]}"
            }
        }
    }

    fun buildCalendarSlots(yearMonth: String): List<CalendarDaySlot> {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: currentYear()
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        // Convert Calendar.DAY_OF_WEEK (Sun=1, Mon=2..Sat=7) to Monday-first offset (Mon=0..Sun=6)
        val firstDayOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val today = todayKey()

        val result = mutableListOf<CalendarDaySlot>()
        repeat(firstDayOffset) { result.add(CalendarDaySlot(null, null, false)) }
        for (day in 1..daysInMonth) {
            val key = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            result.add(CalendarDaySlot(day, key, key == today))
        }
        while (result.size % 7 != 0) {
            result.add(CalendarDaySlot(null, null, false))
        }
        return result
    }

    fun formatDayHeader(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val weekNames = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
        val weekDay = weekNames[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        val dateText = "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日"
        return when {
            isSameDay(cal, today) -> "今天 $dateText $weekDay"
            isSameDay(cal, yesterday) -> "昨天 $dateText $weekDay"
            else -> "$dateText $weekDay"
        }
    }

    fun formatChipDate(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            isSameDay(cal, today) -> "今天"
            isSameDay(cal, yesterday) -> "昨天"
            else -> "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日"
        }
    }

    fun formatTime(millis: Long): String =
        TimeFormat.get()!!.format(Date(millis))

    fun timeOfDayLabel(millis: Long): String {
        val hour = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0..4 -> "深夜"
            in 5..8 -> "清晨"
            in 9..11 -> "上午"
            in 12..13 -> "中午"
            in 14..17 -> "午后"
            in 18..19 -> "傍晚"
            else -> "夜晚"
        }
    }

    fun timeOfDayIconName(millis: Long): String {
        val hour = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..8 -> "sunrise"
            in 9..17 -> "sun"
            in 18..19 -> "sunset"
            else -> "moon"
        }
    }

    fun formatMemoryMoment(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return "${year}年${month}月${day}日 ${timeOfDayLabel(millis)}"
    }

    fun daysElapsedInMonth(yearMonth: String): Int {
        val nowYm = currentYearMonth()
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: currentYear()
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return if (yearMonth == nowYm) {
            Calendar.getInstance().get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        } else {
            cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        }
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
