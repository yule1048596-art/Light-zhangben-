package com.example.data

import com.example.data.local.AccountEntity
import com.example.data.local.CategoryBudgetEntity
import com.example.data.local.CustomCategoryEntity
import com.example.data.local.LocalUserProfile
import com.example.data.local.MemoryPhotoPaths
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionRefundEntity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LedgerBackupSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val profileDisplayName: String = LocalUserProfile.DEFAULT_DISPLAY_NAME,
    val profileSubtitle: String = LocalUserProfile.DEFAULT_SUBTITLE,
    val transactions: List<TransactionEntity> = emptyList(),
    val monthlyBudgets: List<MonthlyBudgetEntity> = emptyList(),
    val categoryBudgets: List<CategoryBudgetEntity> = emptyList(),
    val customCategories: List<CustomCategoryEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    val transactionRefunds: List<TransactionRefundEntity> = emptyList(),
    val hiddenDefaultAccountIds: List<String> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val APP_SIGNATURE = "QingLedger"
    }
}

enum class BackupRestoreMode(val label: String) {
    MERGE("合并导入"),
    REPLACE("覆盖恢复"),
}

data class LedgerBackupPreview(
    val fileName: String,
    val snapshot: LedgerBackupSnapshot,
    val newTransactionCount: Int,
    val duplicateTransactionCount: Int,
    internal val archive: java.io.File? = null,
    val missingPhotos: Int = 0,
    val photoCount: Int = snapshot.transactions.photoNames().size,
)

data class BackupRestoreReport(
    val importedTransactions: Int,
    val skippedDuplicates: Int,
    val accountsCount: Int,
    val budgetsCount: Int,
    val customCategoriesCount: Int,
    val recurringRulesCount: Int,
    val mode: BackupRestoreMode,
)

object LedgerBackupCodec {
    private const val MAX_AMOUNT_CENTS = 100_000_000_000L
    private const val MIN_EPOCH_MILLIS = 946_684_800_000L
    private const val MAX_EPOCH_MILLIS = 4_102_444_800_000L
    private val YEAR_MONTH_REGEX = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")

    fun encodeJson(snapshot: LedgerBackupSnapshot): String {
        val root = JSONObject()
        root.put("app", LedgerBackupSnapshot.APP_SIGNATURE)
        root.put("schemaVersion", snapshot.schemaVersion)
        root.put("exportedAtMillis", snapshot.exportedAtMillis)
        root.put(
            "profile",
            JSONObject().apply {
                put("displayName", snapshot.profileDisplayName)
                put("subtitle", snapshot.profileSubtitle)
            },
        )
        root.put("transactions", JSONArray().apply { snapshot.transactions.forEach { put(it.toJson()) } })
        root.put("monthlyBudgets", JSONArray().apply { snapshot.monthlyBudgets.forEach { put(it.toJson()) } })
        root.put("categoryBudgets", JSONArray().apply { snapshot.categoryBudgets.forEach { put(it.toJson()) } })
        root.put("customCategories", JSONArray().apply { snapshot.customCategories.forEach { put(it.toJson()) } })
        root.put("accounts", JSONArray().apply { snapshot.accounts.forEach { put(it.toJson()) } })
        root.put("recurringRules", JSONArray().apply { snapshot.recurringRules.forEach { put(it.toJson()) } })
        root.put("transactionRefunds", JSONArray().apply { snapshot.transactionRefunds.forEach { put(it.toJson()) } })
        root.put("hiddenDefaultAccountIds", JSONArray().apply { snapshot.hiddenDefaultAccountIds.forEach { put(it) } })
        return root.toString(2)
    }

    fun decodeJson(rawBytes: ByteArray): LedgerBackupSnapshot {
        val text = rawBytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
        require(text.isNotEmpty()) { "备份文件为空" }
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            throw IllegalArgumentException("无法解析 JSON，请确认选择的是轻账本备份文件")
        }
        val app = root.optString("app", "")
        val hasSchema = root.has("schemaVersion")
        val hasTx = root.has("transactions")
        require(app == LedgerBackupSnapshot.APP_SIGNATURE || (hasSchema && hasTx)) {
            "不是有效的轻账本 JSON 备份文件"
        }
        require(root.optJSONArray("transactions") != null) { "账单列表缺失或格式不正确" }
        val schemaVersion = root.optInt("schemaVersion", LedgerBackupSnapshot.CURRENT_SCHEMA_VERSION)
        require(schemaVersion in 1..LedgerBackupSnapshot.CURRENT_SCHEMA_VERSION) {
            "备份版本过高（v$schemaVersion），请更新轻账本后再恢复"
        }
        val now = System.currentTimeMillis()
        val profileObj = root.optJSONObject("profile")
        val rawCustomCats = root.optJSONArray("customCategories").mapObjects { parseCustomCategory(it, now) }
        val customCategories = rawCustomCats.filter { it.id !in LedgerCatalog.reservedCategoryIds }
        val hiddenDefaultsArray = root.optJSONArray("hiddenDefaultAccountIds")
        val hiddenDefaultAccountIds = if (hiddenDefaultsArray == null) {
            emptyList()
        } else {
            buildList {
                for (i in 0 until hiddenDefaultsArray.length()) {
                    val id = hiddenDefaultsArray.optString(i).trim()
                    if (id in LedgerCatalog.defaultAccountIds) add(id)
                }
            }.distinct()
        }
        return LedgerBackupSnapshot(
            schemaVersion = schemaVersion,
            exportedAtMillis = root.optLong("exportedAtMillis", now),
            profileDisplayName = profileObj?.optString("displayName")
                ?.trim()?.take(24)?.ifEmpty { LocalUserProfile.DEFAULT_DISPLAY_NAME }
                ?: LocalUserProfile.DEFAULT_DISPLAY_NAME,
            profileSubtitle = profileObj?.optString("subtitle")
                ?.trim()?.take(48)?.ifEmpty { LocalUserProfile.DEFAULT_SUBTITLE }
                ?: LocalUserProfile.DEFAULT_SUBTITLE,
            transactions = root.optJSONArray("transactions").mapObjects { parseTransaction(it, now) },
            monthlyBudgets = root.optJSONArray("monthlyBudgets").mapObjects { parseMonthlyBudget(it, now) },
            categoryBudgets = root.optJSONArray("categoryBudgets").mapObjects { parseCategoryBudget(it, now) },
            customCategories = customCategories,
            accounts = root.optJSONArray("accounts").mapObjects { parseAccount(it, now) },
            recurringRules = root.optJSONArray("recurringRules").mapObjects { parseRecurringRule(it, now) },
            transactionRefunds = root.optJSONArray("transactionRefunds").mapObjects { parseTransactionRefund(it, now) },
            hiddenDefaultAccountIds = hiddenDefaultAccountIds,
        )
    }

    fun exportTransactionsCsv(
        transactions: List<TransactionEntity>,
        customCategories: List<CustomCategoryEntity>,
    ): String {
        val customCats = customCategories.map { it.toRecord().toLedgerCategory() }
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("交易时间,收/支,分类,金额(元),账户,转入账户,备注,账单ID\n")
        transactions.sortedByDescending { it.occurredAtMillis }.forEach { tx ->
            val type = TransactionType.fromRaw(tx.type)
            val catName = LedgerCatalog.findCategory(tx.categoryId, type, customCats).name
            val amountStr = String.format(Locale.US, "%.2f", tx.amountCents / 100.0)
            val cols = listOf(
                sdf.format(Date(tx.occurredAtMillis)),
                type.label,
                sanitizeCsvTextCell(catName),
                amountStr,
                sanitizeCsvTextCell(tx.accountName),
                sanitizeCsvTextCell(tx.toAccountName.orEmpty()),
                sanitizeCsvTextCell(tx.note),
                tx.id,
            )
            sb.append(cols.joinToString(",") { escapeCsvCell(it) }).append('\n')
        }
        return sb.toString()
    }

    private fun sanitizeCsvTextCell(value: String): String {
        val trimmed = value.trimStart()
        return if (trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@')) "'$value" else value
    }

    private fun escapeCsvCell(value: String): String {
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun <T> JSONArray?.mapObjects(mapper: (JSONObject) -> T?): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            mapper(obj)?.let { out.add(it) }
        }
        return out
    }

    private fun TransactionEntity.toJson() = JSONObject().apply {
        put("id", id)
        put("type", type)
        put("amountCents", amountCents)
        put("categoryId", categoryId)
        put("note", note)
        put("accountName", accountName)
        put("toAccountName", toAccountName ?: JSONObject.NULL)
        put("occurredAtMillis", occurredAtMillis)
        put("yearMonth", yearMonth)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
        put("memoryNote", memoryNote)
        put("photoPaths", photoPaths)
        put("aiTitle", aiTitle)
        put("aiReply", aiReply)
        put("aiQuote", aiQuote)
        put("aiQuoteSource", aiQuoteSource)
        put("aiQuoteKind", aiQuoteKind)
        put("aiFollowUpQuestion", aiFollowUpQuestion)
        put("userFollowUpReply", userFollowUpReply)
        put("aiFollowUpClosing", aiFollowUpClosing)
        put("aiGeneratedAtMillis", aiGeneratedAtMillis)
    }

    private fun MonthlyBudgetEntity.toJson() = JSONObject().apply {
        put("yearMonth", yearMonth)
        put("limitCents", limitCents)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    private fun CategoryBudgetEntity.toJson() = JSONObject().apply {
        put("id", id)
        put("yearMonth", yearMonth)
        put("categoryId", categoryId)
        put("limitCents", limitCents)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    private fun CustomCategoryEntity.toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("type", type)
        put("iconKey", iconKey)
        put("colorHex", colorHex)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    private fun AccountEntity.toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("accountType", accountType)
        put("initialBalanceCents", initialBalanceCents)
        put("colorHex", colorHex)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    private fun RecurringRuleEntity.toJson() = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("type", type)
        put("amountCents", amountCents)
        put("categoryId", categoryId)
        put("accountName", accountName)
        put("note", note)
        put("frequency", frequency)
        put("dayOfPeriod", dayOfPeriod)
        put("active", active)
        put("autoPost", autoPost)
        put("lastPostedPeriod", lastPostedPeriod)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    private fun TransactionRefundEntity.toJson() = JSONObject().apply {
        put("id", id)
        put("parentTransactionId", parentTransactionId)
        put("kind", kind)
        put("amountCents", amountCents)
        put("accountName", accountName)
        put("note", note)
        put("occurredAtMillis", occurredAtMillis)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    private fun parseTransaction(obj: JSONObject, now: Long): TransactionEntity? {
        val id = obj.optString("id").trim().take(80)
        if (id.isEmpty()) return null
        val type = TransactionType.fromRaw(obj.optString("type"))
        val amountCents = obj.optLong("amountCents", -1L)
        if (amountCents !in 1L..MAX_AMOUNT_CENTS) return null
        val occurredAt = obj.optLong("occurredAtMillis", now).coerceIn(MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS)
        val yearMonth = LedgerDateUtils.yearMonthFromMillis(occurredAt)
        val account = obj.optString("accountName").trim().ifEmpty { "微信支付" }.take(30)
        val toAccount = if (obj.isNull("toAccountName")) {
            null
        } else {
            obj.optString("toAccountName").trim().take(30).takeIf { it.isNotEmpty() && it != account }
        }
        if (type == TransactionType.TRANSFER && toAccount == null) return null
        val catId = if (type == TransactionType.TRANSFER) {
            "transfer"
        } else {
            obj.optString("categoryId").trim().take(40).ifEmpty {
                if (type == TransactionType.INCOME) "other_income" else "other_expense"
            }
        }
        return TransactionEntity(
            id = id,
            type = type.name,
            amountCents = amountCents,
            categoryId = catId,
            note = obj.optString("note").trim().take(120),
            accountName = account,
            toAccountName = if (type == TransactionType.TRANSFER) toAccount else null,
            occurredAtMillis = occurredAt,
            yearMonth = yearMonth,
            createdAtMillis = obj.optLong("createdAtMillis", occurredAt),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
            memoryNote = obj.optString("memoryNote").trim().take(1000),
            photoPaths = MemoryPhotoPaths.encode(MemoryPhotoPaths.decode(obj.optString("photoPaths"))),
            aiTitle = obj.optString("aiTitle").trim().take(24),
            aiReply = obj.optString("aiReply").trim().take(260),
            aiQuote = obj.optString("aiQuote").trim().take(180),
            aiQuoteSource = obj.optString("aiQuoteSource").trim().take(64),
            aiQuoteKind = obj.optString("aiQuoteKind").trim().take(16),
            aiFollowUpQuestion = obj.optString("aiFollowUpQuestion").trim().take(80),
            userFollowUpReply = obj.optString("userFollowUpReply").trim().take(300),
            aiFollowUpClosing = obj.optString("aiFollowUpClosing").trim().take(200),
            aiGeneratedAtMillis = obj.optLong("aiGeneratedAtMillis", 0L).coerceAtLeast(0L),
        )
    }

    private fun parseMonthlyBudget(obj: JSONObject, now: Long): MonthlyBudgetEntity? {
        val ym = obj.optString("yearMonth").trim()
        val limit = obj.optLong("limitCents", -1L)
        if (!YEAR_MONTH_REGEX.matches(ym) || limit !in 1L..MAX_AMOUNT_CENTS) return null
        return MonthlyBudgetEntity(
            yearMonth = ym,
            limitCents = limit,
            createdAtMillis = obj.optLong("createdAtMillis", now),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
        )
    }

    private fun parseCategoryBudget(obj: JSONObject, now: Long): CategoryBudgetEntity? {
        val id = obj.optString("id").trim().take(64)
        val ym = obj.optString("yearMonth").trim()
        val catId = obj.optString("categoryId").trim().take(40)
        val limit = obj.optLong("limitCents", -1L)
        if (id.isEmpty() || !YEAR_MONTH_REGEX.matches(ym) || catId.isEmpty() || limit !in 1L..MAX_AMOUNT_CENTS) {
            return null
        }
        return CategoryBudgetEntity(
            id = id,
            yearMonth = ym,
            categoryId = catId,
            limitCents = limit,
            createdAtMillis = obj.optLong("createdAtMillis", now),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
        )
    }

    private fun parseCustomCategory(obj: JSONObject, now: Long): CustomCategoryEntity? {
        val id = obj.optString("id").trim().take(64)
        val name = obj.optString("name").trim().take(20)
        if (id.isEmpty() || name.isEmpty()) return null
        val type = TransactionType.fromRaw(obj.optString("type"))
        val safeType = if (type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
        return CustomCategoryEntity(
            id = id,
            name = name,
            type = safeType.name,
            iconKey = obj.optString("iconKey").trim().ifEmpty { "coffee" }.take(32),
            colorHex = obj.optString("colorHex").trim().ifEmpty { "#145A4A" }.take(7),
            createdAtMillis = obj.optLong("createdAtMillis", now),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
        )
    }

    private fun parseAccount(obj: JSONObject, now: Long): AccountEntity? {
        val id = obj.optString("id").trim().take(64)
        val name = obj.optString("name").trim().take(30)
        val initCents = obj.optLong("initialBalanceCents", 0L)
        if (id.isEmpty() || name.isEmpty() || initCents !in -MAX_AMOUNT_CENTS..MAX_AMOUNT_CENTS) return null
        return AccountEntity(
            id = id,
            name = name,
            accountType = AccountType.fromRaw(obj.optString("accountType")).name,
            initialBalanceCents = initCents,
            colorHex = obj.optString("colorHex").trim().ifEmpty { "#145A4A" }.take(7),
            createdAtMillis = obj.optLong("createdAtMillis", now),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
        )
    }

    private fun parseRecurringRule(obj: JSONObject, now: Long): RecurringRuleEntity? {
        val id = obj.optString("id").trim().take(64)
        val title = obj.optString("title").trim().take(40)
        val amount = obj.optLong("amountCents", -1L)
        val catId = obj.optString("categoryId").trim().take(40)
        if (id.isEmpty() || title.isEmpty() || amount !in 1L..MAX_AMOUNT_CENTS || catId.isEmpty()) return null
        val type = TransactionType.fromRaw(obj.optString("type"))
        val safeType = if (type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
        val freq = RecurringFrequency.fromRaw(obj.optString("frequency"))
        val day = obj.optLong("dayOfPeriod", 1L).let {
            if (freq == RecurringFrequency.WEEKLY) it.coerceIn(1L, 7L) else it.coerceIn(1L, 31L)
        }
        return RecurringRuleEntity(
            id = id,
            title = title,
            type = safeType.name,
            amountCents = amount,
            categoryId = catId,
            accountName = obj.optString("accountName").trim().ifEmpty { "银行卡" }.take(30),
            note = obj.optString("note").trim().take(120),
            frequency = freq.name,
            dayOfPeriod = day,
            active = obj.optBoolean("active", true),
            autoPost = obj.optBoolean("autoPost", true),
            lastPostedPeriod = obj.optString("lastPostedPeriod").trim().take(16),
            createdAtMillis = obj.optLong("createdAtMillis", now),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
        )
    }

    private fun parseTransactionRefund(obj: JSONObject, now: Long): TransactionRefundEntity? {
        val id = obj.optString("id").trim().take(80)
        val parentId = obj.optString("parentTransactionId").trim().take(80)
        val amount = obj.optLong("amountCents", -1L)
        if (id.isEmpty() || parentId.isEmpty() || amount !in 1L..MAX_AMOUNT_CENTS) return null
        val occurredAt = obj.optLong("occurredAtMillis", now).coerceIn(MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS)
        return TransactionRefundEntity(
            id = id,
            parentTransactionId = parentId,
            kind = RefundKind.fromRaw(obj.optString("kind")).name,
            amountCents = amount,
            accountName = obj.optString("accountName").trim().ifEmpty { "微信支付" }.take(30),
            note = obj.optString("note").trim().take(120),
            occurredAtMillis = occurredAt,
            createdAtMillis = obj.optLong("createdAtMillis", occurredAt),
            updatedAtMillis = obj.optLong("updatedAtMillis", now),
        )
    }
}
