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

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String)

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

    @Transaction
    suspend fun clearAllLedgerData() {
        deleteAllTransactions()
        deleteAllMonthlyBudgets()
        deleteAllCategoryBudgets()
        deleteAllCustomCategories()
        deleteAllAccounts()
        deleteAllRecurringRules()
    }
}
