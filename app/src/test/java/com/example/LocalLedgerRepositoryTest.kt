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
import com.example.data.local.TransactionRefundEntity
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
        private val refundFlow = MutableStateFlow<Map<String, TransactionRefundEntity>>(emptyMap())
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
        override suspend fun updateTransactionAiEcho(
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
        ) {
            txFlow.value[id]?.let { existing ->
                txFlow.value = txFlow.value + (
                    id to existing.copy(
                        aiTitle = aiTitle,
                        aiReply = aiReply,
                        aiQuote = aiQuote,
                        aiQuoteSource = aiQuoteSource,
                        aiQuoteKind = aiQuoteKind,
                        aiFollowUpQuestion = aiFollowUpQuestion,
                        userFollowUpReply = userFollowUpReply,
                        aiFollowUpClosing = aiFollowUpClosing,
                        aiGeneratedAtMillis = aiGeneratedAtMillis,
                        updatedAtMillis = updatedAtMillis,
                    )
                    )
            }
        }
        override suspend fun deleteTransaction(id: String) { txFlow.value = txFlow.value - id }

        override fun observeTransactionRefunds(): Flow<List<TransactionRefundEntity>> =
            refundFlow.map { map ->
                map.values.sortedWith(
                    compareByDescending<TransactionRefundEntity> { it.occurredAtMillis }
                        .thenByDescending { it.createdAtMillis }
                )
            }
        override suspend fun getRefundsForTransactionOnce(parentTransactionId: String) =
            refundFlow.value.values.filter { it.parentTransactionId == parentTransactionId }
        override suspend fun getTransactionRefundById(id: String) = refundFlow.value[id]
        override suspend fun getAllTransactionRefundsOnce() = refundFlow.value.values.toList()
        override suspend fun upsertTransactionRefund(entity: TransactionRefundEntity) {
            refundFlow.value = refundFlow.value + (entity.id to entity)
        }
        override suspend fun upsertTransactionRefunds(entities: List<TransactionRefundEntity>) {
            refundFlow.value = refundFlow.value + entities.associateBy { it.id }
        }
        override suspend fun insertTransactionRefundsIgnore(entities: List<TransactionRefundEntity>) {
            entities.forEach { if (it.id !in refundFlow.value) refundFlow.value = refundFlow.value + (it.id to it) }
        }
        override suspend fun deleteTransactionRefund(id: String) { refundFlow.value = refundFlow.value - id }
        override suspend fun deleteRefundsForTransaction(parentTransactionId: String) {
            refundFlow.value = refundFlow.value.filterValues { it.parentTransactionId != parentTransactionId }
        }
        override suspend fun deleteAllTransactionRefunds() { refundFlow.value = emptyMap() }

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

        override suspend fun getPhotoReferences() = txFlow.value.values.map { it.photoPaths }
        override suspend fun getAllTransactionsOnce() = txFlow.value.values.toList()
        override suspend fun getAllMonthlyBudgetsOnce() = budgetFlow.value.values.toList()
        override suspend fun getAllCategoryBudgetsOnce() = catBudgetFlow.value.values.toList()
        override suspend fun getAllCustomCategoriesOnce() = customCatFlow.value.values.toList()
        override suspend fun getAllAccountsOnce() = accountFlow.value.values.toList()
        override suspend fun getAllRecurringRulesOnce() = ruleFlow.value.values.toList()

        override suspend fun upsertTransactions(entities: List<TransactionEntity>) {
            txFlow.value = txFlow.value + entities.associateBy { it.id }
        }
        override suspend fun upsertMonthlyBudgets(entities: List<MonthlyBudgetEntity>) {
            budgetFlow.value = budgetFlow.value + entities.associateBy { it.yearMonth }
        }
        override suspend fun upsertCategoryBudgets(entities: List<CategoryBudgetEntity>) {
            catBudgetFlow.value = catBudgetFlow.value + entities.associateBy { it.id }
        }
        override suspend fun upsertCustomCategories(entities: List<CustomCategoryEntity>) {
            customCatFlow.value = customCatFlow.value + entities.associateBy { it.id }
        }
        override suspend fun upsertAccounts(entities: List<AccountEntity>) {
            accountFlow.value = accountFlow.value + entities.associateBy { it.id }
        }
        override suspend fun upsertRecurringRules(entities: List<RecurringRuleEntity>) {
            ruleFlow.value = ruleFlow.value + entities.associateBy { it.id }
        }
        override suspend fun insertTransactionsIgnore(entities: List<TransactionEntity>) {
            entities.forEach { if (it.id !in txFlow.value) txFlow.value = txFlow.value + (it.id to it) }
        }
        override suspend fun insertMonthlyBudgetsIgnore(entities: List<MonthlyBudgetEntity>) {
            entities.forEach { if (it.yearMonth !in budgetFlow.value) budgetFlow.value = budgetFlow.value + (it.yearMonth to it) }
        }
        override suspend fun insertCategoryBudgetsIgnore(entities: List<CategoryBudgetEntity>) {
            entities.forEach { if (it.id !in catBudgetFlow.value) catBudgetFlow.value = catBudgetFlow.value + (it.id to it) }
        }
        override suspend fun insertCustomCategoriesIgnore(entities: List<CustomCategoryEntity>) {
            entities.forEach { if (it.id !in customCatFlow.value) customCatFlow.value = customCatFlow.value + (it.id to it) }
        }
        override suspend fun insertAccountsIgnore(entities: List<AccountEntity>) {
            entities.forEach { if (it.id !in accountFlow.value) accountFlow.value = accountFlow.value + (it.id to it) }
        }
        override suspend fun insertRecurringRulesIgnore(entities: List<RecurringRuleEntity>) {
            entities.forEach { if (it.id !in ruleFlow.value) ruleFlow.value = ruleFlow.value + (it.id to it) }
        }
        override suspend fun reassignTransactionCategory(deletedCategoryId: String, fallbackCategoryId: String, updatedAtMillis: Long) {
            txFlow.value = txFlow.value.mapValues { (_, v) ->
                if (v.categoryId == deletedCategoryId) v.copy(categoryId = fallbackCategoryId, updatedAtMillis = updatedAtMillis) else v
            }
        }
        override suspend fun reassignRecurringRuleCategory(deletedCategoryId: String, fallbackCategoryId: String, updatedAtMillis: Long) {
            ruleFlow.value = ruleFlow.value.mapValues { (_, v) ->
                if (v.categoryId == deletedCategoryId) v.copy(categoryId = fallbackCategoryId, updatedAtMillis = updatedAtMillis) else v
            }
        }
        override suspend fun deleteCategoryBudgetsByCategory(deletedCategoryId: String) {
            catBudgetFlow.value = catBudgetFlow.value.filterValues { it.categoryId != deletedCategoryId }
        }
        override suspend fun renameTransactionSourceAccount(oldName: String, newName: String, updatedAtMillis: Long) {
            txFlow.value = txFlow.value.mapValues { (_, v) ->
                if (v.accountName == oldName) v.copy(accountName = newName, updatedAtMillis = updatedAtMillis) else v
            }
        }
        override suspend fun renameTransactionTargetAccount(oldName: String, newName: String, updatedAtMillis: Long) {
            txFlow.value = txFlow.value.mapValues { (_, v) ->
                if (v.toAccountName == oldName) v.copy(toAccountName = newName, updatedAtMillis = updatedAtMillis) else v
            }
        }
        override suspend fun renameRecurringRuleAccount(oldName: String, newName: String, updatedAtMillis: Long) {
            ruleFlow.value = ruleFlow.value.mapValues { (_, v) ->
                if (v.accountName == oldName) v.copy(accountName = newName, updatedAtMillis = updatedAtMillis) else v
            }
        }
        override suspend fun renameRefundAccount(oldName: String, newName: String, updatedAtMillis: Long) {
            refundFlow.value = refundFlow.value.mapValues { (_, v) ->
                if (v.accountName == oldName) v.copy(accountName = newName, updatedAtMillis = updatedAtMillis) else v
            }
        }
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

    @Test
    fun `recurring billing dates clamp end of month and calculate days until next billing`() {
        val cal = java.util.Calendar.getInstance()
        // 2026-02-28 15:00 local time
        cal.clear()
        cal.set(2026, java.util.Calendar.FEBRUARY, 28, 15, 0, 0)
        val feb28Afternoon = cal.timeInMillis
        val clamped = LedgerDateUtils.scheduledMillisForCurrentPeriod(RecurringFrequency.MONTHLY, 31, feb28Afternoon)
        assertEquals("2026-02-28", LedgerDateUtils.dayKey(clamped))
        assertTrue(clamped <= feb28Afternoon)

        // Never returns future time if billing day is today before 09:00
        cal.clear()
        cal.set(2026, java.util.Calendar.MARCH, 5, 7, 30, 0)
        val mar5Morning = cal.timeInMillis
        val sameDayClamped = LedgerDateUtils.scheduledMillisForCurrentPeriod(RecurringFrequency.MONTHLY, 5, mar5Morning)
        assertEquals(mar5Morning, sameDayClamped)

        // daysUntilNextBilling: upcoming, due today, already posted (next month)
        val ruleFuture = com.example.data.RecurringRuleRecord(id = "r1", frequency = "MONTHLY", dayOfPeriod = 10L, lastPostedPeriod = "")
        assertEquals(5, LedgerDateUtils.daysUntilNextBilling(ruleFuture, mar5Morning))

        val ruleDue = ruleFuture.copy(dayOfPeriod = 5L)
        assertEquals(0, LedgerDateUtils.daysUntilNextBilling(ruleDue, mar5Morning))

        val rulePosted = ruleFuture.copy(dayOfPeriod = 5L, lastPostedPeriod = "2026-03")
        assertEquals(31, LedgerDateUtils.daysUntilNextBilling(rulePosted, mar5Morning))

        assertEquals(10000L, LedgerDateUtils.monthlyEquivalentCents(ruleFuture.copy(amountCents = 10000L)))
        assertEquals(4333L, LedgerDateUtils.monthlyEquivalentCents(ruleFuture.copy(frequency = "WEEKLY", amountCents = 1000L)))
    }

    @Test
    fun `transaction refunds enforce bounds, block invalid parent edits, cascade delete and restore idempotently`() = runTest {
        val dao = FakeLedgerDao()
        val repo = LedgerRepository(dao)
        val now = 1_766_700_000_000L

        assertTrue(repo.addTransaction(TransactionType.EXPENSE, 30000L, "food", "聚餐", "支付宝", now).isSuccess)
        assertTrue(repo.addTransaction(TransactionType.INCOME, 50000L, "salary", "工资", "银行卡", now).isSuccess)
        val all = repo.observeTransactions().first()
        val expense = all.first { it.resolvedType() == TransactionType.EXPENSE }
        val income = all.first { it.resolvedType() == TransactionType.INCOME }

        // Non-expense parent rejected
        assertTrue(repo.addTransactionRefund(income.id, com.example.data.RefundKind.REFUND, 1000L, "银行卡", "", now).isFailure)
        // Zero and over-refund rejected
        assertTrue(repo.addTransactionRefund(expense.id, com.example.data.RefundKind.REFUND, 0L, "支付宝", "", now).isFailure)
        assertTrue(repo.addTransactionRefund(expense.id, com.example.data.RefundKind.REFUND, 30001L, "支付宝", "", now).isFailure)

        // Partial refund + AA split to another account succeed
        val r1 = repo.addTransactionRefund(expense.id, com.example.data.RefundKind.REFUND, 5000L, "支付宝", "券退", now).getOrThrow()
        val r2 = repo.addTransactionRefund(expense.id, com.example.data.RefundKind.AA_SPLIT, 10000L, "微信支付", "小明", now).getOrThrow()
        // Exceeding remaining (15000L) rejected
        assertTrue(repo.addTransactionRefund(expense.id, com.example.data.RefundKind.AA_SPLIT, 15001L, "微信支付", "", now).isFailure)

        // Parent cannot shrink below refunded sum or change type while refunds exist
        assertTrue(repo.updateTransaction(expense.id, TransactionType.EXPENSE, 14999L, "food", "聚餐", "支付宝", now).isFailure)
        assertTrue(repo.updateTransaction(expense.id, TransactionType.INCOME, 30000L, "salary", "聚餐", "支付宝", now).isFailure)
        assertTrue(repo.updateTransaction(expense.id, TransactionType.EXPENSE, 20000L, "food", "聚餐", "支付宝", now).isSuccess)

        // Atomic delete removes parent and child refunds; restore brings both back idempotently
        val hydrated = expense.copy(amountCents = 20000L, refundedCents = 15000L, refunds = listOf(r1, r2))
        repo.deleteTransaction(expense.id).getOrThrow()
        assertTrue(repo.observeTransactionRefunds().first().isEmpty())
        assertTrue(repo.restoreTransaction(hydrated).getOrThrow())
        assertFalse(repo.restoreTransaction(hydrated).getOrThrow())
        assertEquals(2, repo.observeTransactionRefunds().first().size)

        // Badge formatting
        assertEquals("冲抵 ¥150.00", hydrated.refundSummaryBadge())
        assertEquals("全额退款", expense.copy(refundedCents = 30000L, refunds = listOf(r1.copy(amountCents = 30000L))).refundSummaryBadge())
        assertEquals("已报销 ¥50.00", expense.copy(refundedCents = 5000L, refunds = listOf(r1.copy(kind = com.example.data.RefundKind.REIMBURSEMENT.name))).refundSummaryBadge())
        assertEquals("AA ¥100.00", expense.copy(refundedCents = 10000L, refunds = listOf(r2)).refundSummaryBadge())
    }

    @Test
    fun `memory paths sanitize, deduplicate and cap at three photos`() {
        val raw = "mem_1.jpg\n../evil.jpg\nfolder/a.jpg\nmem_1.jpg\nmem_2.jpg\nmem_3.jpg\nmem_4.jpg"
        val decoded = com.example.data.local.MemoryPhotoPaths.decode(raw)
        assertEquals(listOf("mem_1.jpg", "mem_2.jpg", "mem_3.jpg"), decoded)
        assertEquals("mem_1.jpg\nmem_2.jpg\nmem_3.jpg", com.example.data.local.MemoryPhotoPaths.encode(decoded + "bad..name.jpg"))
        assertTrue(com.example.data.local.MemoryPhotoPaths.decode("   ").isEmpty())
    }

    @Test
    fun `formatMemoryMoment covers all day segments without middle dots`() {
        val cases = listOf(
            2 to "深夜",
            6 to "清晨",
            10 to "上午",
            12 to "中午",
            15 to "午后",
            18 to "傍晚",
            22 to "夜晚",
        )
        val cal = java.util.Calendar.getInstance()
        cases.forEach { (hour, expected) ->
            cal.clear()
            cal.set(2026, java.util.Calendar.MAY, 17, hour, 24, 0)
            val label = LedgerDateUtils.formatMemoryMoment(cal.timeInMillis)
            assertEquals("2026年5月17日 $expected", label)
            assertFalse(label.contains('·'))
        }
    }

    @Test
    fun `repository persists updates truncates and restores memory notes and photos`() = runTest {
        val dao = FakeLedgerDao()
        val repo = LedgerRepository(dao)
        val now = 1_766_700_000_000L
        val longStory = "光".repeat(1200)
        val photos = listOf("mem_a.jpg", "mem_b.jpg", "../bad.jpg", "mem_c.jpg", "mem_d.jpg")

        assertTrue(
            repo.addTransaction(
                type = TransactionType.EXPENSE,
                amountCents = 12800L,
                categoryId = "food",
                note = "朋友聚餐",
                accountName = "微信支付",
                occurredAtMillis = now,
                memoryNote = longStory,
                photoFileNames = photos,
            ).isSuccess,
        )
        val saved = repo.observeTransactions().first().single()
        assertTrue(saved.hasMemory)
        assertEquals(1000, saved.memoryNote.length)
        assertEquals(listOf("mem_a.jpg", "mem_b.jpg", "mem_c.jpg"), saved.photoFileNames)

        // Short remark alone does not qualify as a memory
        assertTrue(repo.addTransaction(TransactionType.EXPENSE, 500L, "food", "矿泉水", "支付宝", now).isSuccess)
        val plain = repo.observeTransactions().first().first { it.note == "矿泉水" }
        assertFalse(plain.hasMemory)

        // Delete & restore preserves memory fields
        repo.deleteTransaction(saved.id).getOrThrow()
        assertTrue(repo.restoreTransaction(saved).getOrThrow())
        val restored = repo.observeTransactions().first().first { it.id == saved.id }
        assertEquals(saved.memoryNote, restored.memoryNote)
        assertEquals(saved.photoFileNames, restored.photoFileNames)
    }

    @Test
    fun `repository saves updates and restores AI postcard echo fields`() = runTest {
        val dao = FakeLedgerDao()
        val repo = LedgerRepository(dao)
        val now = 1_766_700_000_000L
        val txId = repo.addTransactionReturningId(
            type = TransactionType.EXPENSE,
            amountCents = 4800L,
            categoryId = "food",
            note = "下午茶",
            accountName = "微信支付",
            occurredAtMillis = now,
            memoryNote = "雨天窗边焦糖吐司太香了",
        ).getOrThrow()
        val echo = com.example.data.TransactionAiEcho(
            title = "雨天窗边的焦糖吐司",
            reply = "外脆内软的吐司配着窗外小雨，这一刻太惬意了。",
            quote = "且将新火试新茶，诗酒趁年华。",
            quoteSource = "苏轼《望江南》",
            quoteKind = "POEM",
            followUpQuestion = "这家店是在公司附近吗？",
            userFollowUpReply = "就在巷子拐角！",
            followUpClosing = "宝藏小店收进口袋啦。",
            generatedAtMillis = now + 1000L,
        )
        repo.saveTransactionAiEcho(txId, echo).getOrThrow()
        val updated = repo.observeTransactions().first().single()
        assertTrue(updated.aiEcho.hasEcho)
        assertFalse(updated.aiEcho.hasPendingFollowUp)
        assertEquals("雨天窗边的焦糖吐司", updated.aiEcho.title)
        assertEquals(com.example.data.AiQuoteKind.POEM, updated.aiEcho.resolvedQuoteKind())

        // Editing bill while keeping memory preserves AI echo
        repo.updateTransaction(txId, TransactionType.EXPENSE, 5000L, "food", "下午茶", "微信支付", now, memoryNote = "雨天窗边焦糖吐司太香了").getOrThrow()
        assertEquals("雨天窗边的焦糖吐司", repo.observeTransactions().first().single().aiEcho.title)
    }
}
