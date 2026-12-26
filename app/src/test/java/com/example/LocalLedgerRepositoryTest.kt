package com.example

import com.example.data.AccountType
import com.example.data.LedgerDateUtils
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerFormatters
import com.example.data.LedgerRepository
import com.example.data.RecurringFrequency
import com.example.data.TransactionType
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryBudgetEntity
import com.example.data.local.CustomCategoryEntity
import com.example.data.local.LedgerDao
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLedgerRepositoryTest {

    private class FakeLedgerDao : LedgerDao {
        private val txFlow = MutableStateFlow<Map<String, TransactionEntity>>(emptyMap())
        private val budgetFlow = MutableStateFlow<Map<String, MonthlyBudgetEntity>>(emptyMap())
        private val catBudgetFlow = MutableStateFlow<Map<String, CategoryBudgetEntity>>(emptyMap())
        private val customCatFlow = MutableStateFlow<Map<String, CustomCategoryEntity>>(emptyMap())
        private val accountFlow = MutableStateFlow<Map<String, AccountEntity>>(emptyMap())
        private val ruleFlow = MutableStateFlow<Map<String, RecurringRuleEntity>>(emptyMap())

        override fun observeTransactions(): Flow<List<TransactionEntity>> =
            txFlow.map { map ->
                map.values.sortedWith(
                    compareByDescending<TransactionEntity> { it.occurredAtMillis }
                        .thenByDescending { it.createdAtMillis }
                )
            }

        override suspend fun getTransactionById(id: String) = txFlow.value[id]
        override suspend fun upsertTransaction(entity: TransactionEntity) {
            txFlow.value = txFlow.value + (entity.id to entity)
        }
        override suspend fun deleteTransaction(id: String) { txFlow.value = txFlow.value - id }

        override fun observeMonthlyBudgets() = budgetFlow.map { it.values.toList() }
        override suspend fun getMonthlyBudget(yearMonth: String) = budgetFlow.value[yearMonth]
        override suspend fun upsertMonthlyBudget(entity: MonthlyBudgetEntity) {
            budgetFlow.value = budgetFlow.value + (entity.yearMonth to entity)
        }
        override suspend fun deleteMonthlyBudget(yearMonth: String) { budgetFlow.value = budgetFlow.value - yearMonth }

        override fun observeCategoryBudgets() = catBudgetFlow.map { it.values.toList() }
        override suspend fun getCategoryBudgetById(id: String) = catBudgetFlow.value[id]
        override suspend fun upsertCategoryBudget(entity: CategoryBudgetEntity) {
            catBudgetFlow.value = catBudgetFlow.value + (entity.id to entity)
        }
        override suspend fun deleteCategoryBudget(id: String) { catBudgetFlow.value = catBudgetFlow.value - id }

        override fun observeCustomCategories() = customCatFlow.map { it.values.toList() }
        override suspend fun getCustomCategoryById(id: String) = customCatFlow.value[id]
        override suspend fun upsertCustomCategory(entity: CustomCategoryEntity) {
            customCatFlow.value = customCatFlow.value + (entity.id to entity)
        }
        override suspend fun deleteCustomCategory(id: String) { customCatFlow.value = customCatFlow.value - id }

        override fun observeAccounts() = accountFlow.map { it.values.toList() }
        override suspend fun getAccountById(id: String) = accountFlow.value[id]
        override suspend fun upsertAccount(entity: AccountEntity) {
            accountFlow.value = accountFlow.value + (entity.id to entity)
        }
        override suspend fun deleteAccount(id: String) { accountFlow.value = accountFlow.value - id }

        override fun observeRecurringRules() = ruleFlow.map { it.values.toList() }
        override suspend fun getRecurringRuleById(id: String) = ruleFlow.value[id]
        override suspend fun upsertRecurringRule(entity: RecurringRuleEntity) {
            ruleFlow.value = ruleFlow.value + (entity.id to entity)
        }
        override suspend fun updateRecurringRuleActive(id: String, active: Boolean, updatedAtMillis: Long) {
            ruleFlow.value[id]?.let {
                ruleFlow.value = ruleFlow.value + (id to it.copy(active = active, updatedAtMillis = updatedAtMillis))
            }
        }
        override suspend fun updateRecurringRuleLastPosted(id: String, periodKey: String, updatedAtMillis: Long) {
            ruleFlow.value[id]?.let {
                ruleFlow.value = ruleFlow.value + (id to it.copy(lastPostedPeriod = periodKey, updatedAtMillis = updatedAtMillis))
            }
        }
        override suspend fun deleteRecurringRule(id: String) { ruleFlow.value = ruleFlow.value - id }

        override suspend fun deleteAllTransactions() { txFlow.value = emptyMap() }
        override suspend fun deleteAllMonthlyBudgets() { budgetFlow.value = emptyMap() }
        override suspend fun deleteAllCategoryBudgets() { catBudgetFlow.value = emptyMap() }
        override suspend fun deleteAllCustomCategories() { customCatFlow.value = emptyMap() }
        override suspend fun deleteAllAccounts() { accountFlow.value = emptyMap() }
        override suspend fun deleteAllRecurringRules() { ruleFlow.value = emptyMap() }
    }

    @Test
    fun `add update and delete transaction locally`() = runTest {
        val dao = FakeLedgerDao()
        val repo = LedgerRepository(dao)

        val addRes = repo.addTransaction(
            type = TransactionType.EXPENSE,
            amountCents = 3550L,
            categoryId = "food",
            note = "午餐拉面",
            accountName = "微信支付",
            occurredAtMillis = 1_765_000_000_000L,
        )
        assertTrue(addRes.isSuccess)
        val inserted = repo.observeTransactions().first()
        assertEquals(1, inserted.size)
        assertEquals(3550L, inserted.first().amountCents)
        assertEquals("午餐拉面", inserted.first().note)

        val updateRes = repo.updateTransaction(
            transactionId = inserted.first().id,
            type = TransactionType.EXPENSE,
            amountCents = 4200L,
            categoryId = "food",
            note = "晚餐",
            accountName = "支付宝",
            occurredAtMillis = 1_765_000_000_000L,
        )
        assertTrue(updateRes.isSuccess)
        assertEquals(4200L, repo.observeTransactions().first().first().amountCents)

        assertTrue(repo.deleteTransaction(inserted.first().id).isSuccess)
        assertTrue(repo.observeTransactions().first().isEmpty())
    }

    @Test
    fun `reject same-account transfer and invalid amounts`() = runTest {
        val repo = LedgerRepository(FakeLedgerDao())
        val sameAcc = repo.addTransaction(
            type = TransactionType.TRANSFER,
            amountCents = 10000L,
            categoryId = "transfer",
            note = "",
            accountName = "银行卡",
            occurredAtMillis = System.currentTimeMillis(),
            toAccountName = "银行卡",
        )
        assertTrue(sameAcc.isFailure)

        val zeroAmount = repo.addTransaction(
            type = TransactionType.EXPENSE,
            amountCents = 0L,
            categoryId = "food",
            note = "",
            accountName = "现金",
            occurredAtMillis = System.currentTimeMillis(),
        )
        assertTrue(zeroAmount.isFailure)
    }

    @Test
    fun `post recurring rule atomically prevents duplicate posting in same period`() = runTest {
        val dao = FakeLedgerDao()
        val repo = LedgerRepository(dao)
        val ext = LedgerExtendedRepository(dao)

        assertTrue(
            ext.saveRecurringRule(
                existingId = null,
                title = "房租",
                type = TransactionType.EXPENSE,
                amountCents = 250000L,
                categoryId = "housing",
                accountName = "银行卡",
                note = "",
                frequency = RecurringFrequency.MONTHLY,
                dayOfPeriod = 1,
                active = true,
            ).isSuccess
        )

        val rule = ext.observeRecurringRules().first().single()
        val firstPost = repo.postRecurringRule(rule)
        assertTrue(firstPost.isSuccess)
        assertTrue(firstPost.getOrThrow())
        assertEquals(1, repo.observeTransactions().first().size)
        assertEquals(
            LedgerDateUtils.currentPeriodKey(RecurringFrequency.MONTHLY),
            ext.observeRecurringRules().first().single().lastPostedPeriod,
        )

        // Second post in the same period must be rejected atomically
        val secondPost = repo.postRecurringRule(rule)
        assertTrue(secondPost.isSuccess)
        assertFalse(secondPost.getOrThrow())
        assertEquals(1, repo.observeTransactions().first().size)
    }

    @Test
    fun `clear all data wipes all tables cleanly`() = runTest {
        val dao = FakeLedgerDao()
        val repo = LedgerRepository(dao)
        val ext = LedgerExtendedRepository(dao)

        assertTrue(repo.addTransaction(TransactionType.INCOME, 500000L, "salary", "工资", "银行卡", System.currentTimeMillis()).isSuccess)
        assertTrue(repo.saveMonthlyBudget("2026-12", 300000L).isSuccess)
        assertTrue(ext.saveCategoryBudget("2026-12", "food", 100000L).isSuccess)
        assertTrue(ext.saveCustomCategory(null, "咖啡", TransactionType.EXPENSE, "coffee", "#C84D36").isSuccess)
        assertTrue(ext.saveAccount("default_wechat", "微信支付", AccountType.EWALLET, 12345L, "#1E825C").isSuccess)

        assertTrue(repo.clearAllData().isSuccess)
        assertTrue(repo.observeTransactions().first().isEmpty())
        assertTrue(repo.observeBudgets().first().isEmpty())
        assertTrue(ext.observeCategoryBudgets().first().isEmpty())
        assertTrue(ext.observeCustomCategories().first().isEmpty())
        assertTrue(ext.observeAccounts().first().isEmpty())
    }

    @Test
    fun `currency parser and formatter stay exact in cents`() {
        assertEquals(12345L, LedgerFormatters.parseYuanToCents("123.45"))
        assertEquals(-5000L, LedgerFormatters.parseYuanToCents("-50", allowNegative = true))
        assertEquals("¥123.45", LedgerFormatters.formatYuan(12345L))
        assertEquals("+¥123.45", LedgerFormatters.formatYuan(12345L, showSign = true))
    }
}
