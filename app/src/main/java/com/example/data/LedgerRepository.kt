package com.example.data

import android.content.Context
import com.example.data.local.LedgerDao
import com.example.data.local.LedgerDatabase
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionRefundEntity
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

    fun observeTransactionRefunds(): Flow<List<TransactionRefundRecord>> =
        dao.observeTransactionRefunds().map { list -> list.map { it.toRecord() } }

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
        val existingRefunds = dao.getRefundsForTransactionOnce(transactionId)
        val totalRefunded = existingRefunds.sumOf { it.amountCents }
        if (totalRefunded > 0L) {
            require(type == TransactionType.EXPENSE) { "该支出已有退款/报销记录，请先移除后再修改类型" }
            require(amountCents >= totalRefunded) { "金额不能小于已冲抵的 ${LedgerFormatters.formatYuan(totalRefunded)}" }
        }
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
        dao.deleteTransactionWithRefundsAtomic(transactionId)
    }

    suspend fun restoreTransaction(record: TransactionRecord): Result<Boolean> = try {
        require(record.id.isNotBlank()) { "账单 ID 不能为空" }
        val existing = dao.getTransactionById(record.id)
        if (existing != null) {
            Result.success(false)
        } else {
            val now = System.currentTimeMillis()
            val entity = buildTransactionEntity(
                id = record.id,
                type = record.resolvedType(),
                amountCents = record.amountCents,
                categoryId = record.categoryId,
                note = record.note,
                accountName = record.accountName,
                occurredAtMillis = record.occurredAtMillis,
                toAccountName = record.toAccountName,
                createdAtMillis = record.createdAtMillis.takeIf { it > 0L } ?: now,
                updatedAtMillis = now,
            )
            val childEntities = record.refunds.mapNotNull { ref ->
                if (ref.id.isBlank() || ref.amountCents !in 1L..MAX_AMOUNT_CENTS) return@mapNotNull null
                TransactionRefundEntity(
                    id = ref.id,
                    parentTransactionId = record.id,
                    kind = ref.resolvedKind().name,
                    amountCents = ref.amountCents,
                    accountName = ref.accountName.trim().ifEmpty { entity.accountName }.take(30),
                    note = ref.note.trim().take(120),
                    occurredAtMillis = ref.occurredAtMillis.coerceIn(MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS),
                    createdAtMillis = ref.createdAtMillis.takeIf { it > 0L } ?: now,
                    updatedAtMillis = now,
                )
            }
            dao.restoreTransactionWithRefundsAtomic(entity, childEntities)
            Result.success(true)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addTransactionRefund(
        parentTransactionId: String,
        kind: RefundKind,
        amountCents: Long,
        accountName: String,
        note: String,
        occurredAtMillis: Long,
    ): Result<TransactionRefundRecord> = try {
        require(parentTransactionId.isNotBlank()) { "原账单 ID 不能为空" }
        val parent = dao.getTransactionById(parentTransactionId)
            ?: throw IllegalStateException("原账单不存在或已被删除")
        require(TransactionType.fromRaw(parent.type) == TransactionType.EXPENSE) { "仅支出账单支持退款或报销冲抵" }
        require(amountCents in 1L..MAX_AMOUNT_CENTS) { "冲抵金额必须大于 0" }
        val existingRefunded = dao.getRefundsForTransactionOnce(parentTransactionId).sumOf { it.amountCents }
        val remaining = (parent.amountCents - existingRefunded).coerceAtLeast(0L)
        require(amountCents <= remaining) { "金额不能超过剩余可冲抵的 ${LedgerFormatters.formatYuan(remaining)}" }
        val now = System.currentTimeMillis()
        val entity = TransactionRefundEntity(
            id = UUID.randomUUID().toString(),
            parentTransactionId = parentTransactionId,
            kind = kind.name,
            amountCents = amountCents,
            accountName = accountName.trim().ifEmpty { parent.accountName }.take(30),
            note = note.trim().take(120),
            occurredAtMillis = occurredAtMillis.coerceIn(MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS),
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        dao.upsertTransactionRefund(entity)
        Result.success(entity.toRecord())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteTransactionRefund(refundId: String): Result<Unit> = runLocalWrite {
        require(refundId.isNotBlank()) { "冲抵记录 ID 不能为空" }
        dao.deleteTransactionRefund(refundId)
    }

    suspend fun restoreTransactionRefund(record: TransactionRefundRecord): Result<Boolean> = try {
        require(record.id.isNotBlank() && record.parentTransactionId.isNotBlank()) { "冲抵记录 ID 不能为空" }
        if (dao.getTransactionRefundById(record.id) != null) {
            Result.success(false)
        } else {
            val parent = dao.getTransactionById(record.parentTransactionId)
                ?: throw IllegalStateException("原账单不存在，无法恢复")
            val existingRefunded = dao.getRefundsForTransactionOnce(record.parentTransactionId).sumOf { it.amountCents }
            require(record.amountCents in 1L..MAX_AMOUNT_CENTS && existingRefunded + record.amountCents <= parent.amountCents) {
                "冲抵金额超过原账单可冲抵额度"
            }
            val now = System.currentTimeMillis()
            dao.upsertTransactionRefund(
                TransactionRefundEntity(
                    id = record.id,
                    parentTransactionId = record.parentTransactionId,
                    kind = record.resolvedKind().name,
                    amountCents = record.amountCents,
                    accountName = record.accountName.trim().ifEmpty { parent.accountName }.take(30),
                    note = record.note.trim().take(120),
                    occurredAtMillis = record.occurredAtMillis.coerceIn(MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS),
                    createdAtMillis = record.createdAtMillis.takeIf { it > 0L } ?: now,
                    updatedAtMillis = now,
                )
            )
            Result.success(true)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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
        periodNowMillis: Long = System.currentTimeMillis(),
    ): Result<Boolean> = try {
        val periodKey = LedgerDateUtils.currentPeriodKey(rule.resolvedFrequency(), periodNowMillis)
        val noteText = rule.note.ifBlank { "[固定费用] ${rule.title}" }
        val txEntity = buildTransactionEntity(
            id = UUID.randomUUID().toString(),
            type = rule.resolvedType(),
            amountCents = rule.amountCents,
            categoryId = rule.categoryId,
            note = noteText,
            accountName = rule.accountName,
            occurredAtMillis = occurredAtMillis,
            toAccountName = null,
            createdAtMillis = periodNowMillis,
            updatedAtMillis = periodNowMillis,
        )
        val posted = dao.postRecurringRuleAtomic(
            transaction = txEntity,
            ruleId = rule.id,
            periodKey = periodKey,
            updatedAtMillis = periodNowMillis,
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
        val YEAR_MONTH_PATTERN = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
        const val MAX_AMOUNT_CENTS = 100_000_000_000L
        const val MIN_EPOCH_MILLIS = 946_684_800_000L
        const val MAX_EPOCH_MILLIS = 4_102_444_800_000L
    }
}
