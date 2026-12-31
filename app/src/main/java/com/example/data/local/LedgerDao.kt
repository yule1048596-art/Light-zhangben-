package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM transactions ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT photoPaths FROM transactions WHERE photoPaths != ''")
    suspend fun getPhotoReferences(): List<String>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(entity: TransactionEntity)

    @Query(
        "UPDATE transactions SET aiTitle = :aiTitle, aiReply = :aiReply, aiQuote = :aiQuote, aiQuoteSource = :aiQuoteSource, aiQuoteKind = :aiQuoteKind, aiFollowUpQuestion = :aiFollowUpQuestion, userFollowUpReply = :userFollowUpReply, aiFollowUpClosing = :aiFollowUpClosing, aiGeneratedAtMillis = :aiGeneratedAtMillis, updatedAtMillis = :updatedAtMillis WHERE id = :id",
    )
    suspend fun updateTransactionAiEcho(
        id: String,
        aiTitle: String,
        aiReply: String,
        aiQuote: String,
        aiQuoteSource: String,
        aiQuoteKind: String,
        aiFollowUpQuestion: String,
        userFollowUpReply: String,
        aiFollowUpClosing: String,
        aiGeneratedAtMillis: Long,
        updatedAtMillis: Long,
    )

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String)

    @Query("SELECT * FROM transaction_refunds ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    fun observeTransactionRefunds(): Flow<List<TransactionRefundEntity>>

    @Query("SELECT * FROM transaction_refunds WHERE parentTransactionId = :parentTransactionId ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    suspend fun getRefundsForTransactionOnce(parentTransactionId: String): List<TransactionRefundEntity>

    @Query("SELECT * FROM transaction_refunds WHERE id = :id LIMIT 1")
    suspend fun getTransactionRefundById(id: String): TransactionRefundEntity?

    @Query("SELECT * FROM transaction_refunds ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    suspend fun getAllTransactionRefundsOnce(): List<TransactionRefundEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactionRefund(entity: TransactionRefundEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactionRefunds(entities: List<TransactionRefundEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionRefundsIgnore(entities: List<TransactionRefundEntity>)

    @Query("DELETE FROM transaction_refunds WHERE id = :id")
    suspend fun deleteTransactionRefund(id: String)

    @Query("DELETE FROM transaction_refunds WHERE parentTransactionId = :parentTransactionId")
    suspend fun deleteRefundsForTransaction(parentTransactionId: String)

    @Query("DELETE FROM transaction_refunds")
    suspend fun deleteAllTransactionRefunds()

    @Transaction
    suspend fun deleteTransactionWithRefundsAtomic(id: String) {
        deleteRefundsForTransaction(id)
        deleteTransaction(id)
    }

    @Transaction
    suspend fun restoreTransactionWithRefundsAtomic(
        transaction: TransactionEntity,
        refunds: List<TransactionRefundEntity>,
    ) {
        upsertTransaction(transaction)
        if (refunds.isNotEmpty()) upsertTransactionRefunds(refunds)
    }

    @Query("SELECT * FROM monthly_budgets ORDER BY yearMonth DESC")
    fun observeMonthlyBudgets(): Flow<List<MonthlyBudgetEntity>>

    @Query("SELECT * FROM monthly_budgets WHERE yearMonth = :yearMonth LIMIT 1")
    suspend fun getMonthlyBudget(yearMonth: String): MonthlyBudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthlyBudget(entity: MonthlyBudgetEntity)

    @Query("DELETE FROM monthly_budgets WHERE yearMonth = :yearMonth")
    suspend fun deleteMonthlyBudget(yearMonth: String)

    @Query("SELECT * FROM category_budgets ORDER BY yearMonth DESC, categoryId ASC")
    fun observeCategoryBudgets(): Flow<List<CategoryBudgetEntity>>

    @Query("SELECT * FROM category_budgets WHERE id = :id LIMIT 1")
    suspend fun getCategoryBudgetById(id: String): CategoryBudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategoryBudget(entity: CategoryBudgetEntity)

    @Query("DELETE FROM category_budgets WHERE id = :id")
    suspend fun deleteCategoryBudget(id: String)

    @Query("SELECT * FROM custom_categories ORDER BY createdAtMillis ASC")
    fun observeCustomCategories(): Flow<List<CustomCategoryEntity>>

    @Query("SELECT * FROM custom_categories WHERE id = :id LIMIT 1")
    suspend fun getCustomCategoryById(id: String): CustomCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomCategory(entity: CustomCategoryEntity)

    @Query("DELETE FROM custom_categories WHERE id = :id")
    suspend fun deleteCustomCategory(id: String)

    @Query("SELECT * FROM accounts ORDER BY createdAtMillis ASC")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(entity: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteAccount(id: String)

    @Query("SELECT * FROM recurring_rules ORDER BY createdAtMillis ASC")
    fun observeRecurringRules(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getRecurringRuleById(id: String): RecurringRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringRule(entity: RecurringRuleEntity)

    @Query("UPDATE recurring_rules SET active = :active, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateRecurringRuleActive(id: String, active: Boolean, updatedAtMillis: Long)

    @Query("UPDATE recurring_rules SET lastPostedPeriod = :periodKey, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateRecurringRuleLastPosted(id: String, periodKey: String, updatedAtMillis: Long)

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteRecurringRule(id: String)

    @Transaction
    suspend fun postRecurringRuleAtomic(
        transaction: TransactionEntity,
        ruleId: String,
        periodKey: String,
        updatedAtMillis: Long,
    ): Boolean {
        val current = getRecurringRuleById(ruleId) ?: return false
        if (current.lastPostedPeriod == periodKey) return false
        upsertTransaction(transaction)
        updateRecurringRuleLastPosted(ruleId, periodKey, updatedAtMillis)
        return true
    }

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Query("DELETE FROM monthly_budgets")
    suspend fun deleteAllMonthlyBudgets()

    @Query("DELETE FROM category_budgets")
    suspend fun deleteAllCategoryBudgets()

    @Query("DELETE FROM custom_categories")
    suspend fun deleteAllCustomCategories()

    @Query("DELETE FROM accounts")
    suspend fun deleteAllAccounts()

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAllRecurringRules()

    @Query("SELECT * FROM transactions ORDER BY occurredAtMillis DESC, createdAtMillis DESC")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM monthly_budgets ORDER BY yearMonth DESC")
    suspend fun getAllMonthlyBudgetsOnce(): List<MonthlyBudgetEntity>

    @Query("SELECT * FROM category_budgets ORDER BY yearMonth DESC, categoryId ASC")
    suspend fun getAllCategoryBudgetsOnce(): List<CategoryBudgetEntity>

    @Query("SELECT * FROM custom_categories ORDER BY createdAtMillis ASC")
    suspend fun getAllCustomCategoriesOnce(): List<CustomCategoryEntity>

    @Query("SELECT * FROM accounts ORDER BY createdAtMillis ASC")
    suspend fun getAllAccountsOnce(): List<AccountEntity>

    @Query("SELECT * FROM recurring_rules ORDER BY createdAtMillis ASC")
    suspend fun getAllRecurringRulesOnce(): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(entities: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthlyBudgets(entities: List<MonthlyBudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategoryBudgets(entities: List<CategoryBudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomCategories(entities: List<CustomCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(entities: List<AccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringRules(entities: List<RecurringRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionsIgnore(entities: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMonthlyBudgetsIgnore(entities: List<MonthlyBudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryBudgetsIgnore(entities: List<CategoryBudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomCategoriesIgnore(entities: List<CustomCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountsIgnore(entities: List<AccountEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRecurringRulesIgnore(entities: List<RecurringRuleEntity>)

    @Query("UPDATE transactions SET categoryId = :fallbackCategoryId, updatedAtMillis = :updatedAtMillis WHERE categoryId = :deletedCategoryId")
    suspend fun reassignTransactionCategory(deletedCategoryId: String, fallbackCategoryId: String, updatedAtMillis: Long)

    @Query("UPDATE recurring_rules SET categoryId = :fallbackCategoryId, updatedAtMillis = :updatedAtMillis WHERE categoryId = :deletedCategoryId")
    suspend fun reassignRecurringRuleCategory(deletedCategoryId: String, fallbackCategoryId: String, updatedAtMillis: Long)

    @Query("DELETE FROM category_budgets WHERE categoryId = :deletedCategoryId")
    suspend fun deleteCategoryBudgetsByCategory(deletedCategoryId: String)

    @Transaction
    suspend fun deleteCustomCategoryAtomic(
        categoryId: String,
        fallbackCategoryId: String,
        updatedAtMillis: Long,
    ) {
        reassignTransactionCategory(categoryId, fallbackCategoryId, updatedAtMillis)
        reassignRecurringRuleCategory(categoryId, fallbackCategoryId, updatedAtMillis)
        deleteCategoryBudgetsByCategory(categoryId)
        deleteCustomCategory(categoryId)
    }

    @Query("UPDATE transactions SET accountName = :newName, updatedAtMillis = :updatedAtMillis WHERE accountName = :oldName")
    suspend fun renameTransactionSourceAccount(oldName: String, newName: String, updatedAtMillis: Long)

    @Query("UPDATE transactions SET toAccountName = :newName, updatedAtMillis = :updatedAtMillis WHERE toAccountName = :oldName")
    suspend fun renameTransactionTargetAccount(oldName: String, newName: String, updatedAtMillis: Long)

    @Query("UPDATE recurring_rules SET accountName = :newName, updatedAtMillis = :updatedAtMillis WHERE accountName = :oldName")
    suspend fun renameRecurringRuleAccount(oldName: String, newName: String, updatedAtMillis: Long)

    @Query("UPDATE transaction_refunds SET accountName = :newName, updatedAtMillis = :updatedAtMillis WHERE accountName = :oldName")
    suspend fun renameRefundAccount(oldName: String, newName: String, updatedAtMillis: Long)

    @Transaction
    suspend fun saveAccountAtomic(
        entity: AccountEntity,
        previousName: String?,
        updatedAtMillis: Long,
    ) {
        upsertAccount(entity)
        if (!previousName.isNullOrBlank() && previousName != entity.name) {
            renameTransactionSourceAccount(previousName, entity.name, updatedAtMillis)
            renameTransactionTargetAccount(previousName, entity.name, updatedAtMillis)
            renameRecurringRuleAccount(previousName, entity.name, updatedAtMillis)
            renameRefundAccount(previousName, entity.name, updatedAtMillis)
        }
    }

    @Transaction
    suspend fun restoreBackupAtomic(
        replaceExisting: Boolean,
        transactions: List<TransactionEntity>,
        monthlyBudgets: List<MonthlyBudgetEntity>,
        categoryBudgets: List<CategoryBudgetEntity>,
        customCategories: List<CustomCategoryEntity>,
        accounts: List<AccountEntity>,
        recurringRules: List<RecurringRuleEntity>,
        transactionRefunds: List<TransactionRefundEntity> = emptyList(),
    ) {
        if (replaceExisting) {
            clearAllLedgerData()
            if (customCategories.isNotEmpty()) upsertCustomCategories(customCategories)
            if (accounts.isNotEmpty()) upsertAccounts(accounts)
            if (monthlyBudgets.isNotEmpty()) upsertMonthlyBudgets(monthlyBudgets)
            if (categoryBudgets.isNotEmpty()) upsertCategoryBudgets(categoryBudgets)
            if (recurringRules.isNotEmpty()) upsertRecurringRules(recurringRules)
            if (transactions.isNotEmpty()) upsertTransactions(transactions)
            if (transactionRefunds.isNotEmpty()) upsertTransactionRefunds(transactionRefunds)
        } else {
            if (customCategories.isNotEmpty()) insertCustomCategoriesIgnore(customCategories)
            if (accounts.isNotEmpty()) insertAccountsIgnore(accounts)
            if (monthlyBudgets.isNotEmpty()) insertMonthlyBudgetsIgnore(monthlyBudgets)
            if (categoryBudgets.isNotEmpty()) insertCategoryBudgetsIgnore(categoryBudgets)
            if (recurringRules.isNotEmpty()) insertRecurringRulesIgnore(recurringRules)
            if (transactions.isNotEmpty()) insertTransactionsIgnore(transactions)
            if (transactionRefunds.isNotEmpty()) insertTransactionRefundsIgnore(transactionRefunds)
        }
    }

    @Transaction
    suspend fun clearAllLedgerData() {
        deleteAllTransactionRefunds()
        deleteAllTransactions()
        deleteAllMonthlyBudgets()
        deleteAllCategoryBudgets()
        deleteAllCustomCategories()
        deleteAllAccounts()
        deleteAllRecurringRules()
    }
}
