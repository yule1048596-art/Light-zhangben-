package com.example.data

import android.content.Context
import com.example.data.local.LedgerDao
import com.example.data.local.LedgerDatabase
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class LedgerRepository(
    val dao: LedgerDao,
) {
    constructor(context: Context) : this(LedgerDatabase.getInstance(context).ledgerDao())

    fun observeTransactions(): Flow<List<TransactionRecord>> =
        dao.observeTransactions().map { list -> list.map { it.toRecord() } }

    fun observeBudgets(): Flow<List<MonthlyBudgetRecord>> =
        dao.observeMonthlyBudgets().map { list -> list.map { it.toRecord() } }

    suspend fun addTransaction(
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String? = null,
    ): Result<Unit> = runLocalWrite {
        val entity = buildTransactionEntity(
            id = UUID.randomUUID().toString(),
            type = type,
            amountCents = amountCents,
            categoryId = categoryId,
            note = note,
            accountName = accountName,
            occurredAtMillis = occurredAtMillis,
            toAccountName = toAccountName,
            createdAtMillis = System.currentTimeMillis(),
        )
        dao.upsertTransaction(entity)
    }

    suspend fun updateTransaction(
        transactionId: String,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String? = null,
    ): Result<Unit> = runLocalWrite {
        require(transactionId.isNotBlank()) { "账单 ID 不能为空" }
        val existing = dao.getTransactionById(transactionId)
        val now = System.currentTimeMillis()
        val entity = buildTransactionEntity(
            id = transactionId,
            type = type,
            amountCents = amountCents,
            categoryId = categoryId,
            note = note,
            accountName = accountName,
            occurredAtMillis = occurredAtMillis,
            toAccountName = toAccountName,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
        )
        dao.upsertTransaction(entity)
    }

    suspend fun deleteTransaction(transactionId: String): Result<Unit> = runLocalWrite {
        require(transactionId.isNotBlank()) { "账单 ID 不能为空" }
        dao.deleteTransaction(transactionId)
    }

    suspend fun saveMonthlyBudget(yearMonth: String, limitCents: Long): Result<Unit> = runLocalWrite {
        require(YEAR_MONTH_PATTERN.matches(yearMonth)) { "月份格式不正确" }
        require(limitCents in 1L..MAX_AMOUNT_CENTS) { "预算金额必须大于 0" }
        val existing = dao.getMonthlyBudget(yearMonth)
        val now = System.currentTimeMillis()
        dao.upsertMonthlyBudget(
            MonthlyBudgetEntity(
                yearMonth = yearMonth,
                limitCents = limitCents,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun deleteMonthlyBudget(yearMonth: String): Result<Unit> = runLocalWrite {
        require(YEAR_MONTH_PATTERN.matches(yearMonth)) { "月份格式不正确" }
        dao.deleteMonthlyBudget(yearMonth)
    }

    suspend fun postRecurringRule(
        rule: RecurringRuleRecord,
        occurredAtMillis: Long = System.currentTimeMillis(),
    ): Result<Boolean> = try {
        val periodKey = LedgerDateUtils.currentPeriodKey(rule.resolvedFrequency())
        val noteText = rule.note.ifBlank { "[固定账单] ${rule.title}" }
        val txEntity = buildTransactionEntity(
            id = UUID.randomUUID().toString(),
            type = rule.resolvedType(),
            amountCents = rule.amountCents,
            categoryId = rule.categoryId,
            note = noteText,
            accountName = rule.accountName,
            occurredAtMillis = occurredAtMillis,
            toAccountName = null,
            createdAtMillis = occurredAtMillis,
            updatedAtMillis = occurredAtMillis,
        )
        val posted = dao.postRecurringRuleAtomic(
            transaction = txEntity,
            ruleId = rule.id,
            periodKey = periodKey,
            updatedAtMillis = occurredAtMillis,
        )
        Result.success(posted)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun clearAllData(): Result<Unit> = runLocalWrite {
        dao.clearAllLedgerData()
    }

    private fun buildTransactionEntity(
        id: String,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        note: String,
        accountName: String,
        occurredAtMillis: Long,
        toAccountName: String?,
        createdAtMillis: Long,
        updatedAtMillis: Long = createdAtMillis,
    ): TransactionEntity {
        val sanitizedNote = note.trim().take(120)
        val sanitizedAccount = accountName.trim().ifEmpty { "微信支付" }.take(30)
        val sanitizedToAccount = toAccountName?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
        val sanitizedCategory = if (type == TransactionType.TRANSFER) "transfer" else categoryId.trim().take(40)
        val clampedMillis = occurredAtMillis.coerceIn(MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS)
        val yearMonth = LedgerDateUtils.yearMonthFromMillis(clampedMillis)

        require(amountCents in 1L..MAX_AMOUNT_CENTS) { "金额必须大于 0" }
        require(sanitizedCategory.isNotEmpty()) { "请选择有效分类" }
        if (type == TransactionType.TRANSFER) {
            require(!sanitizedToAccount.isNullOrEmpty() && sanitizedToAccount != sanitizedAccount) {
                "转出与转入账户不能相同"
            }
        }

        return TransactionEntity(
            id = id,
            type = type.name,
            amountCents = amountCents,
            categoryId = sanitizedCategory,
            note = sanitizedNote,
            accountName = sanitizedAccount,
            toAccountName = if (type == TransactionType.TRANSFER) sanitizedToAccount else null,
            occurredAtMillis = clampedMillis,
            yearMonth = yearMonth,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private suspend inline fun runLocalWrite(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private companion object {
        val YEAR_MONTH_PATTERN = Regex("^[0-9]{4}-[0-9]{2}$")
        const val MAX_AMOUNT_CENTS = 100_000_000_000L
        const val MIN_EPOCH_MILLIS = 946_684_800_000L
        const val MAX_EPOCH_MILLIS = 4_102_444_800_000L
    }
}
