package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.AccountRecord
import com.example.data.CategoryBudgetRecord
import com.example.data.CustomCategoryRecord
import com.example.data.MonthlyBudgetRecord
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionAiEcho
import com.example.data.TransactionRecord
import com.example.data.TransactionRefundRecord

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["yearMonth"]),
        Index(value = ["occurredAtMillis"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amountCents: Long,
    val categoryId: String,
    val note: String,
    val accountName: String,
    val toAccountName: String?,
    val occurredAtMillis: Long,
    val yearMonth: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val memoryNote: String = "",
    val photoPaths: String = "",
    val aiTitle: String = "",
    val aiReply: String = "",
    val aiQuote: String = "",
    val aiQuoteSource: String = "",
    val aiQuoteKind: String = "",
    val aiFollowUpQuestion: String = "",
    val userFollowUpReply: String = "",
    val aiFollowUpClosing: String = "",
    val aiGeneratedAtMillis: Long = 0L,
) {
    fun toRecord(): TransactionRecord = TransactionRecord(
        id = id,
        type = type,
        amountCents = amountCents,
        categoryId = categoryId,
        note = note,
        accountName = accountName,
        toAccountName = toAccountName,
        occurredAtMillis = occurredAtMillis,
        yearMonth = yearMonth,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        memoryNote = memoryNote,
        photoFileNames = MemoryPhotoPaths.decode(photoPaths),
        aiEcho = TransactionAiEcho(
            title = aiTitle,
            reply = aiReply,
            quote = aiQuote,
            quoteSource = aiQuoteSource,
            quoteKind = aiQuoteKind,
            followUpQuestion = aiFollowUpQuestion,
            userFollowUpReply = userFollowUpReply,
            followUpClosing = aiFollowUpClosing,
            generatedAtMillis = aiGeneratedAtMillis,
        ),
    )
}

@Entity(
    tableName = "transaction_refunds",
    indices = [
        Index(value = ["parentTransactionId"]),
        Index(value = ["occurredAtMillis"]),
    ],
)
data class TransactionRefundEntity(
    @PrimaryKey val id: String,
    val parentTransactionId: String,
    val kind: String,
    val amountCents: Long,
    val accountName: String,
    val note: String,
    val occurredAtMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toRecord(): TransactionRefundRecord = TransactionRefundRecord(
        id = id,
        parentTransactionId = parentTransactionId,
        kind = kind,
        amountCents = amountCents,
        accountName = accountName,
        note = note,
        occurredAtMillis = occurredAtMillis,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(tableName = "monthly_budgets")
data class MonthlyBudgetEntity(
    @PrimaryKey val yearMonth: String,
    val limitCents: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toRecord(): MonthlyBudgetRecord = MonthlyBudgetRecord(
        id = yearMonth,
        yearMonth = yearMonth,
        limitCents = limitCents,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "category_budgets",
    indices = [Index(value = ["yearMonth"])],
)
data class CategoryBudgetEntity(
    @PrimaryKey val id: String,
    val yearMonth: String,
    val categoryId: String,
    val limitCents: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toRecord(): CategoryBudgetRecord = CategoryBudgetRecord(
        id = id,
        yearMonth = yearMonth,
        categoryId = categoryId,
        limitCents = limitCents,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorHex: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toRecord(): CustomCategoryRecord = CustomCategoryRecord(
        id = id,
        name = name,
        type = type,
        iconKey = iconKey,
        colorHex = colorHex,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val accountType: String,
    val initialBalanceCents: Long,
    val colorHex: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toRecord(): AccountRecord = AccountRecord(
        id = id,
        name = name,
        accountType = accountType,
        initialBalanceCents = initialBalanceCents,
        colorHex = colorHex,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String,
    val amountCents: Long,
    val categoryId: String,
    val accountName: String,
    val note: String,
    val frequency: String,
    val dayOfPeriod: Long,
    val active: Boolean,
    val autoPost: Boolean = true,
    val lastPostedPeriod: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toRecord(): RecurringRuleRecord = RecurringRuleRecord(
        id = id,
        title = title,
        type = type,
        amountCents = amountCents,
        categoryId = categoryId,
        accountName = accountName,
        note = note,
        frequency = frequency,
        dayOfPeriod = dayOfPeriod,
        active = active,
        autoPost = autoPost,
        lastPostedPeriod = lastPostedPeriod,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}
