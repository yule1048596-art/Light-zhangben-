package com.example.data

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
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

enum class AccountType(val label: String, val icon: ImageVector) {
    EWALLET("电子钱包", Icons.Rounded.AccountBalanceWallet),
    BANK("银行卡", Icons.Rounded.AccountBalance),
    CASH("现金", Icons.Rounded.Payments),
    CREDIT("信用卡", Icons.Rounded.CreditCard),
    INVEST("理财账户", Icons.Rounded.Savings);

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

data class LedgerCategory(
    val id: String,
    val name: String,
    val type: TransactionType,
    val icon: ImageVector,
    val color: Color,
    val isCustom: Boolean = false,
    val iconKey: String = "other",
    val colorHex: String = "#145A4A",
)

data class IconOption(val key: String, val label: String, val icon: ImageVector)

object LedgerCatalog {
    val expenseCategories: List<LedgerCategory> = listOf(
        LedgerCategory("food", "餐饮美食", TransactionType.EXPENSE, Icons.Rounded.Restaurant, CatFood, false, "food", "#D45B43"),
        LedgerCategory("transport", "交通出行", TransactionType.EXPENSE, Icons.Rounded.DirectionsBus, CatTransport, false, "transport", "#2D768F"),
        LedgerCategory("shopping", "购物消费", TransactionType.EXPENSE, Icons.Rounded.ShoppingBag, CatShopping, false, "shopping", "#C46D9E"),
        LedgerCategory("housing", "居家房租", TransactionType.EXPENSE, Icons.Rounded.Home, CatHousing, false, "housing", "#7B68A6"),
        LedgerCategory("entertainment", "休闲娱乐", TransactionType.EXPENSE, Icons.Rounded.Movie, CatEntertainment, false, "entertainment", "#D18A2E"),
        LedgerCategory("health", "医疗健康", TransactionType.EXPENSE, Icons.Rounded.LocalHospital, CatHealth, false, "health", "#2E8B6E"),
        LedgerCategory("education", "学习提升", TransactionType.EXPENSE, Icons.Rounded.School, CatEducation, false, "education", "#4A6FA5"),
        LedgerCategory("other_expense", "其他支出", TransactionType.EXPENSE, Icons.Rounded.MoreHoriz, CatOther, false, "other", "#6E7A76"),
    )

    val incomeCategories: List<LedgerCategory> = listOf(
        LedgerCategory("salary", "工资薪水", TransactionType.INCOME, Icons.Rounded.AccountBalanceWallet, CatSalary, false, "wallet", "#1E825C"),
        LedgerCategory("bonus", "奖金绩效", TransactionType.INCOME, Icons.Rounded.Payments, CatBonus, false, "payments", "#C88A2E"),
        LedgerCategory("investment", "理财收益", TransactionType.INCOME, Icons.Rounded.TrendingUp, CatInvest, false, "invest", "#2C7B99"),
        LedgerCategory("part_time", "兼职副业", TransactionType.INCOME, Icons.Rounded.WorkOutline, CatPartTime, false, "work", "#5E7A4B"),
        LedgerCategory("gift", "红包礼金", TransactionType.INCOME, Icons.Rounded.CardGiftcard, CatGift, false, "gift", "#D46A6A"),
        LedgerCategory("other_income", "其他收入", TransactionType.INCOME, Icons.Rounded.AccountBalance, CatOther, false, "bank", "#6E7A76"),
    )

    val transferCategory = LedgerCategory(
        id = "transfer",
        name = "账户转账",
        type = TransactionType.TRANSFER,
        icon = Icons.Rounded.SwapHoriz,
        color = ForestEmerald,
        isCustom = false,
        iconKey = "transfer",
        colorHex = "#145A4A",
    )

    val allBuiltInCategories: List<LedgerCategory> = expenseCategories + incomeCategories

    val customIconOptions: List<IconOption> = listOf(
        IconOption("coffee", "咖啡", Icons.Rounded.Coffee),
        IconOption("pets", "宠物", Icons.Rounded.Pets),
        IconOption("fitness", "健身", Icons.Rounded.FitnessCenter),
        IconOption("flight", "旅行", Icons.Rounded.Flight),
        IconOption("devices", "数码", Icons.Rounded.Devices),
        IconOption("clothes", "服饰", Icons.Rounded.Checkroom),
        IconOption("games", "游戏", Icons.Rounded.SportsEsports),
        IconOption("music", "音乐", Icons.Rounded.MusicNote),
        IconOption("cake", "甜品", Icons.Rounded.Cake),
        IconOption("child", "亲子", Icons.Rounded.ChildCare),
        IconOption("sparkle", "美妆", Icons.Rounded.AutoAwesome),
        IconOption("savings", "储蓄", Icons.Rounded.Savings),
        IconOption("food", "餐饮", Icons.Rounded.Restaurant),
        IconOption("shopping", "购物", Icons.Rounded.ShoppingBag),
        IconOption("wallet", "钱包", Icons.Rounded.AccountBalanceWallet),
        IconOption("gift", "礼金", Icons.Rounded.CardGiftcard),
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

    val accounts: List<String> = defaultAccounts.map { it.name }

    fun iconForKey(key: String): ImageVector {
        return customIconOptions.firstOrNull { it.key == key }?.icon
            ?: allBuiltInCategories.firstOrNull { it.iconKey == key }?.icon
            ?: Icons.Rounded.MoreHoriz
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
        return (allBuiltInCategories + customCategories).firstOrNull { it.id == id }
            ?: categoriesFor(type).last()
    }
}

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val categoryId: String = "food",
    val note: String = "",
    val accountName: String = "微信支付",
    val toAccountName: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val yearMonth: String = LedgerDateUtils.currentYearMonth(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedType(): TransactionType = TransactionType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class MonthlyBudgetRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val yearMonth: String = LedgerDateUtils.currentYearMonth(),
    val limitCents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CategoryBudgetRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val yearMonth: String = LedgerDateUtils.currentYearMonth(),
    val categoryId: String = "",
    val limitCents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CustomCategoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val iconKey: String = "coffee",
    val colorHex: String = "#145A4A",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toLedgerCategory(): LedgerCategory = LedgerCategory(
        id = id,
        name = name.ifBlank { "自定义" },
        type = TransactionType.fromRaw(type),
        icon = LedgerCatalog.iconForKey(iconKey),
        color = LedgerCatalog.parseColorHex(colorHex),
        isCustom = true,
        iconKey = iconKey,
        colorHex = colorHex,
    )
}

@Keep
@IgnoreExtraProperties
data class AccountRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val accountType: String = AccountType.EWALLET.name,
    val initialBalanceCents: Long = 0L,
    val colorHex: String = "#145A4A",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedAccountType(): AccountType = AccountType.fromRaw(accountType)
}

@Keep
@IgnoreExtraProperties
data class RecurringRuleRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val categoryId: String = "housing",
    val accountName: String = "银行卡",
    val note: String = "",
    val frequency: String = RecurringFrequency.MONTHLY.name,
    val dayOfPeriod: Long = 1L,
    val active: Boolean = true,
    val lastPostedPeriod: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedType(): TransactionType = TransactionType.fromRaw(type)
    fun resolvedFrequency(): RecurringFrequency = RecurringFrequency.fromRaw(frequency)
}

object LedgerFormatters {
    private val currencyFormat = DecimalFormat("#,##0.00")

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

object LedgerDateUtils {
    fun currentYearMonth(): String = yearMonthFromMillis(System.currentTimeMillis())

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun yearOf(yearMonth: String): Int =
        yearMonth.split("-").getOrNull(0)?.toIntOrNull() ?: currentYear()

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
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    fun todayKey(): String = dayKey(System.currentTimeMillis())

    fun currentPeriodKey(frequency: RecurringFrequency): String {
        val cal = Calendar.getInstance()
        return when (frequency) {
            RecurringFrequency.MONTHLY -> currentYearMonth()
            RecurringFrequency.WEEKLY -> {
                cal.firstDayOfWeek = Calendar.MONDAY
                val week = cal.get(Calendar.WEEK_OF_YEAR)
                String.format(Locale.US, "%04d-W%02d", cal.get(Calendar.YEAR), week)
            }
        }
    }

    fun isRuleDueInCurrentPeriod(rule: RecurringRuleRecord): Boolean {
        if (!rule.active) return false
        val period = currentPeriodKey(rule.resolvedFrequency())
        return rule.lastPostedPeriod != period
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
            isSameDay(cal, today) -> "今天 · $dateText $weekDay"
            isSameDay(cal, yesterday) -> "昨天 · $dateText $weekDay"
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
        SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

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
