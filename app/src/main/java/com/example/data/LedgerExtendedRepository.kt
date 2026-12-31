package com.example.data

import com.example.data.local.AccountEntity
import com.example.data.local.CategoryBudgetEntity
import com.example.data.local.CustomCategoryEntity
import com.example.data.local.LedgerDao
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionRefundEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val YEAR_MONTH_REGEX = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private val CATEGORY_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
private val COLOR_HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

class LedgerExtendedRepository(
    private val dao: LedgerDao,
) {
    constructor(baseRepo: LedgerRepository) : this(baseRepo.dao)

    // ---- Observe Streams ----

    fun observeCategoryBudgets(): Flow<List<CategoryBudgetRecord>> =
        dao.observeCategoryBudgets().map { list -> list.map { it.toRecord() } }

    fun observeCustomCategories(): Flow<List<CustomCategoryRecord>> =
        dao.observeCustomCategories().map { list -> list.map { it.toRecord() } }

    fun observeAccounts(): Flow<List<AccountRecord>> =
        dao.observeAccounts().map { list -> list.map { it.toRecord() } }

    suspend fun getAllAccountsOnce(): List<AccountRecord> =
        dao.getAllAccountsOnce().map { it.toRecord() }

    fun observeRecurringRules(): Flow<List<RecurringRuleRecord>> =
        dao.observeRecurringRules().map { list -> list.map { it.toRecord() } }

    // ---- Category Budgets ----

    suspend fun saveCategoryBudget(
        yearMonth: String,
        categoryId: String,
        limitCents: Long,
    ): Result<Unit> = runLocalWrite {
        val sanitizedCat = categoryId.trim().take(40)
        val docId = "${yearMonth}_${sanitizedCat}"
        require(YEAR_MONTH_REGEX.matches(yearMonth)) { "月份格式不正确" }
        require(sanitizedCat.isNotEmpty() && CATEGORY_ID_REGEX.matches(sanitizedCat)) {
            "分类标识无效"
        }
        require(limitCents in 1L..100_000_000_000L) { "预算金额必须大于 0" }

        val existing = dao.getCategoryBudgetById(docId)
        val now = System.currentTimeMillis()
        dao.upsertCategoryBudget(
            CategoryBudgetEntity(
                id = docId,
                yearMonth = yearMonth,
                categoryId = sanitizedCat,
                limitCents = limitCents,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun deleteCategoryBudget(docId: String): Result<Unit> = runLocalWrite {
        require(docId.isNotBlank()) { "预算 ID 不能为空" }
        dao.deleteCategoryBudget(docId)
    }

    // ---- Custom Categories ----

    suspend fun saveCustomCategory(
        existingId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
    ): Result<Unit> = runLocalWrite {
        val sanitizedName = name.trim().take(20)
        val sanitizedIcon = iconKey.trim().ifEmpty { "coffee" }.take(32)
        val sanitizedColor = if (COLOR_HEX_REGEX.matches(colorHex)) colorHex else "#145A4A"
        require(sanitizedName.isNotEmpty()) { "请输入分类名称" }
        require(type == TransactionType.EXPENSE || type == TransactionType.INCOME) { "分类仅支持支出或收入" }

        val targetId = existingId?.takeIf { it.isNotBlank() } ?: "custom_${UUID.randomUUID()}"
        require(targetId !in LedgerCatalog.reservedCategoryIds) { "不能覆盖内置分类标识" }
        val existing = dao.getCustomCategoryById(targetId)
        val now = System.currentTimeMillis()
        dao.upsertCustomCategory(
            CustomCategoryEntity(
                id = targetId,
                name = sanitizedName,
                type = existing?.type ?: type.name,
                iconKey = sanitizedIcon,
                colorHex = sanitizedColor,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun deleteCustomCategory(categoryId: String): Result<Unit> = runLocalWrite {
        require(categoryId.isNotBlank()) { "分类 ID 不能为空" }
        val existing = dao.getCustomCategoryById(categoryId)
        val fallbackId = if (existing?.type == TransactionType.INCOME.name) "other_income" else "other_expense"
        dao.deleteCustomCategoryAtomic(
            categoryId = categoryId,
            fallbackCategoryId = fallbackId,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    // ---- Accounts ----

    suspend fun saveAccount(
        existingDocId: String?,
        name: String,
        accountType: AccountType,
        initialBalanceCents: Long,
        colorHex: String,
        hiddenDefaultAccountIds: Set<String> = emptySet(),
    ): Result<Unit> = runLocalWrite {
        val sanitizedName = name.trim().take(30)
        val sanitizedColor = if (COLOR_HEX_REGEX.matches(colorHex)) colorHex else "#145A4A"
        require(sanitizedName.isNotEmpty()) { "请输入账户名称" }
        require(initialBalanceCents in -100_000_000_000L..100_000_000_000L) { "余额超出范围" }

        val targetId = existingDocId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val existing = dao.getAccountById(targetId)
        val defaultSpec = LedgerCatalog.defaultAccounts.firstOrNull { it.id == targetId }
        val previousName = existing?.name ?: defaultSpec?.name
        val allPersisted = dao.getAllAccountsOnce()
        val persistedIds = allPersisted.mapTo(HashSet()) { it.id }
        val occupiedNames = buildSet {
            allPersisted.filter { it.id != targetId }.forEach { add(it.name) }
            LedgerCatalog.defaultAccounts
                .filter { it.id != targetId && it.id !in persistedIds && it.id !in hiddenDefaultAccountIds }
                .forEach { add(it.name) }
        }
        require(sanitizedName !in occupiedNames) { "已存在同名账户，请更换名称" }
        val now = System.currentTimeMillis()
        dao.saveAccountAtomic(
            entity = AccountEntity(
                id = targetId,
                name = sanitizedName,
                accountType = accountType.name,
                initialBalanceCents = initialBalanceCents,
                colorHex = sanitizedColor,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            ),
            previousName = previousName,
            updatedAtMillis = now,
        )
    }

    suspend fun saveAccountByCurrentBalance(
        existingDocId: String?,
        name: String,
        accountType: AccountType,
        targetCurrentBalanceCents: Long,
        colorHex: String,
        hiddenDefaultAccountIds: Set<String> = emptySet(),
    ): Result<Unit> = runLocalWrite {
        val sanitizedName = name.trim().take(30)
        require(sanitizedName.isNotEmpty()) { "请输入账户名称" }
        require(targetCurrentBalanceCents in -100_000_000_000L..100_000_000_000L) { "余额超出范围" }
        val targetId = existingDocId?.takeIf { it.isNotBlank() }
        val existing = targetId?.let { dao.getAccountById(it) }
        val defaultSpec = targetId?.let { id -> LedgerCatalog.defaultAccounts.firstOrNull { it.id == id } }
        val lookupName = existing?.name ?: defaultSpec?.name ?: sanitizedName
        val historyDelta = computeAccountHistoryDeltaCents(
            accountName = lookupName,
            transactions = dao.getAllTransactionsOnce(),
            refunds = dao.getAllTransactionRefundsOnce(),
        )
        val computedInitial = targetCurrentBalanceCents - historyDelta
        saveAccount(
            existingDocId = existingDocId,
            name = sanitizedName,
            accountType = accountType,
            initialBalanceCents = computedInitial,
            colorHex = colorHex,
            hiddenDefaultAccountIds = hiddenDefaultAccountIds,
        ).getOrThrow()
    }

    private fun computeAccountHistoryDeltaCents(
        accountName: String,
        transactions: List<TransactionEntity>,
        refunds: List<TransactionRefundEntity>,
    ): Long {
        var delta = 0L
        val expenseIds = HashSet<String>()
        transactions.forEach { tx ->
            when (TransactionType.fromRaw(tx.type)) {
                TransactionType.EXPENSE -> {
                    expenseIds.add(tx.id)
                    if (tx.accountName == accountName) delta -= tx.amountCents
                }
                TransactionType.INCOME -> {
                    if (tx.accountName == accountName) delta += tx.amountCents
                }
                TransactionType.TRANSFER -> {
                    if (tx.accountName == accountName) delta -= tx.amountCents
                    if (tx.toAccountName == accountName) delta += tx.amountCents
                }
            }
        }
        refunds.forEach { ref ->
            if (ref.parentTransactionId in expenseIds && ref.accountName == accountName) {
                delta += ref.amountCents
            }
        }
        return delta
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> = runLocalWrite {
        require(accountId.isNotBlank()) { "账户 ID 不能为空" }
        dao.deleteAccount(accountId)
    }

    // ---- Recurring Rules ----

    suspend fun saveRecurringRule(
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
        lastPostedPeriod: String = "",
    ): Result<RecurringRuleRecord> = try {
        val sanitizedTitle = title.trim().take(40)
        val sanitizedCat = categoryId.trim().take(40)
        val sanitizedAccount = accountName.trim().ifEmpty { "银行卡" }.take(30)
        val sanitizedNote = note.trim().take(120)
        val clampedDay = when (frequency) {
            RecurringFrequency.MONTHLY -> dayOfPeriod.coerceIn(1, 31).toLong()
            RecurringFrequency.WEEKLY -> dayOfPeriod.coerceIn(1, 7).toLong()
        }
        require(sanitizedTitle.isNotEmpty()) { "请输入固定费用名称" }
        require(type == TransactionType.EXPENSE || type == TransactionType.INCOME) { "固定费用仅支持支出或收入" }
        require(amountCents in 1L..100_000_000_000L) { "金额必须大于 0" }
        require(sanitizedCat.isNotEmpty()) { "请选择分类" }

        val targetId = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val existing = dao.getRecurringRuleById(targetId)
        val now = System.currentTimeMillis()
        val entity = RecurringRuleEntity(
            id = targetId,
            title = sanitizedTitle,
            type = type.name,
            amountCents = amountCents,
            categoryId = sanitizedCat,
            accountName = sanitizedAccount,
            note = sanitizedNote,
            frequency = frequency.name,
            dayOfPeriod = clampedDay,
            active = active,
            autoPost = autoPost,
            lastPostedPeriod = existing?.lastPostedPeriod ?: lastPostedPeriod.take(16),
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
        )
        dao.upsertRecurringRule(entity)
        Result.success(entity.toRecord())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun setRecurringRuleActive(ruleId: String, active: Boolean): Result<Unit> = runLocalWrite {
        require(ruleId.isNotBlank()) { "规则 ID 不能为空" }
        dao.updateRecurringRuleActive(ruleId, active, System.currentTimeMillis())
    }

    suspend fun markRecurringRulePosted(ruleId: String, periodKey: String): Result<Unit> = runLocalWrite {
        require(ruleId.isNotBlank()) { "规则 ID 不能为空" }
        dao.updateRecurringRuleLastPosted(ruleId, periodKey.take(16), System.currentTimeMillis())
    }

    suspend fun deleteRecurringRule(ruleId: String): Result<Unit> = runLocalWrite {
        require(ruleId.isNotBlank()) { "规则 ID 不能为空" }
        dao.deleteRecurringRule(ruleId)
    }

    private suspend inline fun runLocalWrite(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
