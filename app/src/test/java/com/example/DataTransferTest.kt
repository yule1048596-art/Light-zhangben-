package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccountType
import com.example.data.BackupRestoreMode
import com.example.data.BillCsvImporter
import com.example.data.BillSource
import com.example.data.LedgerBackupCodec
import com.example.data.LedgerBackupSnapshot
import com.example.data.LedgerCategory
import com.example.data.LedgerDataTransferRepository
import com.example.data.RefundKind
import com.example.data.TransactionType
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryBudgetEntity
import com.example.data.local.CustomCategoryEntity
import com.example.data.local.LedgerDatabase
import com.example.data.local.LocalUserProfile
import com.example.data.local.MonthlyBudgetEntity
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.ThemeMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionRefundEntity
import com.example.data.local.UserProfileStore
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.Charset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataTransferTest {

    private class InMemoryProfileStore : UserProfileStore {
        private val flow = MutableStateFlow(LocalUserProfile())
        override val profileFlow: Flow<LocalUserProfile> = flow
        override suspend fun updateProfile(displayName: String, subtitle: String) {
            flow.value = flow.value.copy(displayName = displayName, subtitle = subtitle)
        }
        override suspend fun updateLastUsedAccount(accountName: String) {
            flow.value = flow.value.copy(lastUsedAccount = accountName)
        }
        override suspend fun updateThemeMode(mode: ThemeMode) { flow.value = flow.value.copy(themeMode = mode) }
        override suspend fun updatePureBlackDark(enabled: Boolean) { flow.value = flow.value.copy(pureBlackDark = enabled) }
        override suspend fun resetPreferences() { flow.value = LocalUserProfile() }
    }

    private lateinit var db: LedgerDatabase
    private lateinit var profileStore: InMemoryProfileStore
    private lateinit var transferRepo: LedgerDataTransferRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LedgerDatabase::class.java,
        ).allowMainThreadQueries().build()
        profileStore = InMemoryProfileStore()
        transferRepo = LedgerDataTransferRepository(db.ledgerDao(), profileStore)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `json backup encodes decodes and restores with merge and replace modes`() = runTest {
        val dao = db.ledgerDao()
        val now = 1_766_700_000_000L
        dao.upsertTransaction(
            TransactionEntity("tx_1", "EXPENSE", 2850L, "food", "牛肉面", "微信支付", null, now, "2025-12", now, now),
        )
        dao.upsertTransaction(
            TransactionEntity("tx_2", "TRANSFER", 50000L, "transfer", "还信用卡", "银行卡", "信用卡", now + 60_000L, "2025-12", now, now),
        )
        dao.upsertMonthlyBudget(MonthlyBudgetEntity("2025-12", 300000L, now, now))
        dao.upsertCategoryBudget(CategoryBudgetEntity("2025-12_food", "2025-12", "food", 120000L, now, now))
        dao.upsertCustomCategory(CustomCategoryEntity("cat_coffee", "精品咖啡", "EXPENSE", "coffee", "#2B6A5A", now, now))
        dao.upsertAccount(AccountEntity("acc_1", "招行储蓄卡", AccountType.BANK.name, 1000000L, "#145A4A", now, now))
        dao.upsertRecurringRule(
            RecurringRuleEntity("rule_1", "房租", "EXPENSE", 280000L, "housing", "银行卡", "", "MONTHLY", 1L, true, true, "", now, now),
        )
        profileStore.updateProfile("我的轻账本", "测试签名")

        val json = transferRepo.buildJsonBackup().getOrThrow()
        val decoded = LedgerBackupCodec.decodeJson(json.toByteArray(Charsets.UTF_8))
        assertEquals("我的轻账本", decoded.profileDisplayName)
        assertEquals(2, decoded.transactions.size)
        assertNull(decoded.transactions.first { it.id == "tx_1" }.toAccountName)
        assertEquals("信用卡", decoded.transactions.first { it.id == "tx_2" }.toAccountName)
        assertEquals(1, decoded.monthlyBudgets.size)
        assertEquals(1, decoded.categoryBudgets.size)
        assertEquals(1, decoded.customCategories.size)
        assertEquals(1, decoded.accounts.size)
        assertEquals(1, decoded.recurringRules.size)

        // Add one local-only tx then MERGE the earlier snapshot: should keep tx_local & skip tx_1/tx_2 duplicates
        dao.upsertTransaction(
            TransactionEntity("tx_local", "INCOME", 10000L, "salary", "补贴", "银行卡", null, now + 120_000L, "2025-12", now, now),
        )
        val preview = transferRepo.previewJsonBackup(json.toByteArray(), "backup.json").getOrThrow()
        assertEquals(0, preview.newTransactionCount)
        assertEquals(2, preview.duplicateTransactionCount)

        val mergeReport = transferRepo.applyJsonBackup(preview.snapshot, BackupRestoreMode.MERGE).getOrThrow()
        assertEquals(0, mergeReport.importedTransactions)
        assertEquals(3, dao.getAllTransactionsOnce().size)

        // REPLACE should wipe tx_local and restore exact 2 backup transactions
        val replaceReport = transferRepo.applyJsonBackup(preview.snapshot, BackupRestoreMode.REPLACE).getOrThrow()
        assertEquals(2, replaceReport.importedTransactions)
        assertEquals(2, dao.getAllTransactionsOnce().size)
    }

    @Test
    fun `wechat pay csv parses categories accounts neutral filtering and deduplicates`() = runTest {
        val wechatCsv = """
            微信支付账单明细,,,,,,,,
            昵称：[测试用户],,,,,,,,
            起始时间：[2026-12-01 00:00:00] 终止时间：[2026-12-31 23:59:59],,,,,,,,
            ----------------------微信支付账单明细列表--------------------,,,,,,,,
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-20 09:15:30,商户消费,瑞幸咖啡,"生椰拿铁, 大杯",支出,¥18.50,零钱,支付成功,4200001001	,M001	,/
            2026-12-20 18:30:00,商户消费,滴滴出行,快车行程,支出,¥32.00,招商银行信用卡(8888),支付成功,4200001002	,M002	,/
            2026-12-21 10:00:00,零钱提现,零钱提现,/,/,¥100.00,零钱,已到账,4200001003	,M003	,/
            2026-12-21 11:00:00,商户消费,某商城,测试商品,支出,¥50.00,零钱,已全额退款,4200001004	,M004	,/
            2026-12-22 12:00:00,微信红包,好友,微信红包,收入,¥66.00,/,已存入零钱,4200001005	,M005	,/
        """.trimIndent()

        val preview1 = transferRepo.previewBillCsv(wechatCsv.toByteArray(Charsets.UTF_8), "微信支付账单.csv").getOrThrow()
        assertEquals(BillSource.WECHAT_PAY, preview1.source)
        assertEquals(3, preview1.newItems.size)
        assertEquals(0, preview1.duplicateCount)
        assertEquals(1, preview1.skippedNeutralCount)
        assertEquals(1, preview1.skippedStatusCount)

        val coffee = preview1.newItems.first { it.id == "wx_4200001001" }
        assertEquals("food", coffee.categoryId)
        assertEquals(1850L, coffee.amountCents)
        assertEquals("微信支付", coffee.detectedAccountName)
        assertTrue(coffee.note.contains("生椰拿铁, 大杯"))

        val didi = preview1.newItems.first { it.id == "wx_4200001002" }
        assertEquals("transport", didi.categoryId)
        assertEquals("信用卡", didi.detectedAccountName)

        val redPacket = preview1.newItems.first { it.id == "wx_4200001005" }
        assertEquals(TransactionType.INCOME, redPacket.type)
        assertEquals("gift", redPacket.categoryId)

        val imported = transferRepo.applyBillImport(preview1, "微信支付").getOrThrow()
        assertEquals(3, imported)

        // Re-importing the exact same CSV should deduplicate all 3 items!
        val preview2 = transferRepo.previewBillCsv(wechatCsv.toByteArray(Charsets.UTF_8), "微信支付账单.csv").getOrThrow()
        assertEquals(0, preview2.newItems.size)
        assertEquals(3, preview2.duplicateCount)
    }

    @Test
    fun `alipay gb18030 csv decodes cleanly and matches custom categories`() = runTest {
        val dao = db.ledgerDao()
        val now = 1_766_700_000_000L
        dao.upsertCustomCategory(CustomCategoryEntity("cat_pets", "猫粮宠物", "EXPENSE", "pets", "#D45B43", now, now))

        val alipayCsv = """
            ------------------------------------------------------------------------------------
            支付宝交易记录明细查询
            导出时间:[2026-12-26 20:00:00]
            ------------------------------------------------------------------------------------
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-12-23 14:20:00,日用百货,萌宠旗舰店,pet@alipay.com,进口猫粮宠物主粮,支出,128.00,花呗,交易成功,202612230001	,S001	,
            2026-12-24 08:10:00,交通出行,杭州地铁,metro@alipay.com,地铁乘车,支出,4.00,余额宝,交易成功,202612240002	,S002	,
            2026-12-24 09:00:00,投资理财,余额宝,yeb@alipay.com,余额宝转入,不计收支,500.00,招商银行储蓄卡,交易成功,202612240003	,S003	,
            2026-12-24 10:00:00,餐饮美食,某店铺,shop@alipay.com,未付款订单,支出,25.00,余额,交易关闭,202612240004	,S004	,
        """.trimIndent()

        val gbBytes = alipayCsv.toByteArray(Charset.forName("GB18030"))
        val preview = transferRepo.previewBillCsv(gbBytes, "alipay_record.csv").getOrThrow()
        assertEquals(BillSource.ALIPAY, preview.source)
        assertEquals(2, preview.newItems.size)
        assertEquals(1, preview.skippedNeutralCount)
        assertEquals(1, preview.skippedStatusCount)

        val petItem = preview.newItems.first { it.id == "ali_202612230001" }
        assertEquals("cat_pets", petItem.categoryId)
        assertEquals("信用卡", petItem.detectedAccountName)

        val metroItem = preview.newItems.first { it.id == "ali_202612240002" }
        assertEquals("transport", metroItem.categoryId)
        assertEquals("支付宝", metroItem.detectedAccountName)
    }

    @Test
    fun `csv export includes utf8 bom escapes quotes and deduplicates on re-import`() = runTest {
        val dao = db.ledgerDao()
        val now = 1_766_700_000_000L
        dao.upsertTransaction(
            TransactionEntity("tx_csv_1", "EXPENSE", 4590L, "food", "火锅, \"双人套餐\"", "微信支付", null, now, "2025-12", now, now),
        )
        val csv = transferRepo.buildTransactionsCsv().getOrThrow()
        assertTrue(csv.startsWith("\uFEFF交易时间,收/支,分类,金额(元),账户,转入账户,备注,账单ID"))
        assertTrue(csv.contains("\"火锅, \"\"双人套餐\"\"\""))

        val reimport = transferRepo.previewBillCsv(csv.toByteArray(Charsets.UTF_8), "qingledger_bills.csv").getOrThrow()
        assertEquals(BillSource.QING_LEDGER, reimport.source)
        assertEquals(0, reimport.newItems.size)
        assertEquals(1, reimport.duplicateCount)
    }

    @Test
    fun `regression - merge preserves newer local rules, delete category migrates, rename cascades, restore preserves id`() = runTest {
        val dao = db.ledgerDao()
        val repo = com.example.data.LedgerRepository(dao)
        val ext = com.example.data.LedgerExtendedRepository(dao)
        val now = 1_766_700_000_000L

        // 1. JSON MERGE must NOT overwrite local newer budget or regress recurring rule lastPostedPeriod
        dao.upsertMonthlyBudget(MonthlyBudgetEntity("2026-12", 500000L, now, now))
        dao.upsertRecurringRule(
            RecurringRuleEntity("r1", "房租", "EXPENSE", 300000L, "housing", "银行卡", "", "MONTHLY", 1L, true, true, "2026-12", now, now),
        )
        val olderBackup = LedgerBackupSnapshot(
            monthlyBudgets = listOf(MonthlyBudgetEntity("2026-12", 100000L, now, now)),
            recurringRules = listOf(
                RecurringRuleEntity("r1", "房租", "EXPENSE", 300000L, "housing", "银行卡", "", "MONTHLY", 1L, true, true, "2026-11", now, now),
            ),
        )
        transferRepo.applyJsonBackup(olderBackup, BackupRestoreMode.MERGE).getOrThrow()
        assertEquals(500000L, dao.getMonthlyBudget("2026-12")?.limitCents)
        assertEquals("2026-12", dao.getRecurringRuleById("r1")?.lastPostedPeriod)

        // 2. Delete custom category atomically migrates transactions and removes category budget
        dao.upsertCustomCategory(CustomCategoryEntity("custom_tea", "茶饮", "EXPENSE", "coffee", "#145A4A", now, now))
        dao.upsertTransaction(TransactionEntity("tx_tea", "EXPENSE", 1800L, "custom_tea", "奶茶", "微信支付", null, now, "2025-12", now, now))
        dao.upsertCategoryBudget(CategoryBudgetEntity("2025-12_custom_tea", "2025-12", "custom_tea", 20000L, now, now))
        ext.deleteCustomCategory("custom_tea").getOrThrow()
        assertEquals("other_expense", dao.getTransactionById("tx_tea")?.categoryId)
        assertNull(dao.getCategoryBudgetById("2025-12_custom_tea"))

        // 3. Account rename cascades to transactions and recurring rules
        ext.saveAccount("default_wechat", "微信零钱", AccountType.EWALLET, 0L, "#1E825C").getOrThrow()
        assertEquals("微信零钱", dao.getTransactionById("tx_tea")?.accountName)

        // 4. Undo restore preserves original ID and is idempotent
        val original = dao.getTransactionById("tx_tea")!!.toRecord()
        repo.deleteTransaction("tx_tea").getOrThrow()
        assertNull(dao.getTransactionById("tx_tea"))
        assertTrue(repo.restoreTransaction(original).getOrThrow())
        assertEquals(false, repo.restoreTransaction(original).getOrThrow())
        assertEquals("tx_tea", dao.getTransactionById("tx_tea")?.id)

        // 5. Same-minute distinct WeChat order IDs must NOT false-positive deduplicate
        val twoSameMinute = """
            微信支付账单明细,,,,,,,,
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-26 10:00:10,商户消费,瑞幸咖啡,拿铁,支出,¥15.00,零钱,支付成功,WX9001,M1,/
            2026-12-26 10:00:45,商户消费,瑞幸咖啡,拿铁,支出,¥15.00,零钱,支付成功,WX9002,M2,/
        """.trimIndent()
        val preview = transferRepo.previewBillCsv(twoSameMinute.toByteArray(), "wx.csv").getOrThrow()
        assertEquals(2, preview.newItems.size)
        assertEquals(0, preview.duplicateCount)

        // 6. Formula injection cell is escaped in CSV export
        dao.upsertTransaction(TransactionEntity("tx_formula", "EXPENSE", 100L, "food", "=HYPERLINK(\"http://x\")", "微信零钱", null, now, "2025-12", now, now))
        val exportedCsv = transferRepo.buildTransactionsCsv().getOrThrow()
        assertTrue(exportedCsv.contains("'=HYPERLINK"))

        // 7. Invalid yearMonth 2025-99 is rejected
        assertTrue(repo.saveMonthlyBudget("2025-99", 10000L).isFailure)
    }

    @Test
    fun `backup codec preserves autoPost false and defaults missing autoPost to true`() {
        val now = 1_766_700_000_000L
        val snapshot = LedgerBackupSnapshot(
            recurringRules = listOf(
                RecurringRuleEntity("r_manual", "宽带", "EXPENSE", 9900L, "housing", "支付宝", "", "MONTHLY", 15L, true, false, "", now, now),
            ),
        )
        val encoded = com.example.data.LedgerBackupCodec.encodeJson(snapshot)
        val decoded = com.example.data.LedgerBackupCodec.decodeJson(encoded.toByteArray(Charsets.UTF_8))
        assertEquals(false, decoded.recurringRules.single().autoPost)

        val legacyJson = """
            {"schemaVersion":1,"transactions":[],"monthlyBudgets":[],"categoryBudgets":[],"customCategories":[],"accounts":[],
             "recurringRules":[{"id":"r_legacy","title":"房租","type":"EXPENSE","amountCents":200000,"categoryId":"housing","accountName":"银行卡","note":"","frequency":"MONTHLY","dayOfPeriod":1,"active":true,"lastPostedPeriod":"","createdAtMillis":$now,"updatedAtMillis":$now}]}
        """.trimIndent()
        val legacyDecoded = com.example.data.LedgerBackupCodec.decodeJson(legacyJson.toByteArray(Charsets.UTF_8))
        assertEquals(true, legacyDecoded.recurringRules.single().autoPost)
    }

    @Test
    fun `room migration 1 to 2 adds autoPost defaulting to 1 without losing data`() = runTest {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "migration_test_1_2.db"
        context.deleteDatabase(dbName)
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `note` TEXT NOT NULL, `accountName` TEXT NOT NULL, `toAccountName` TEXT, `occurredAtMillis` INTEGER NOT NULL, `yearMonth` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `recurring_rules` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `accountName` TEXT NOT NULL, `note` TEXT NOT NULL, `frequency` TEXT NOT NULL, `dayOfPeriod` INTEGER NOT NULL, `active` INTEGER NOT NULL, `lastPostedPeriod` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "INSERT INTO recurring_rules VALUES ('r1','房租','EXPENSE',250000,'housing','银行卡','','MONTHLY',1,1,'',1000,1000)",
                        )
                        db.execSQL(
                            "INSERT INTO transactions VALUES ('t1','EXPENSE',1500,'food','早餐','支付宝',NULL,1000,'2026-12',1000,1000)",
                        )
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        val sqlDb = helper.writableDatabase
        LedgerDatabase.MIGRATION_1_2.migrate(sqlDb)
        sqlDb.query("SELECT autoPost FROM recurring_rules WHERE id='r1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        sqlDb.query("SELECT amountCents FROM transactions WHERE id='t1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1500L, c.getLong(0))
        }
        sqlDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `room migration 2 to 3 creates transaction_refunds table and passes strict schema check`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "migration_test_2_3.db"
        context.deleteDatabase(dbName)
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `note` TEXT NOT NULL, `accountName` TEXT NOT NULL, `toAccountName` TEXT, `occurredAtMillis` INTEGER NOT NULL, `yearMonth` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_yearMonth` ON `transactions` (`yearMonth`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_occurredAtMillis` ON `transactions` (`occurredAtMillis`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `monthly_budgets` (`yearMonth` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`yearMonth`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `category_budgets` (`id` TEXT NOT NULL, `yearMonth` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_category_budgets_yearMonth` ON `category_budgets` (`yearMonth`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_categories` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `accountType` TEXT NOT NULL, `initialBalanceCents` INTEGER NOT NULL, `colorHex` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `recurring_rules` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `accountName` TEXT NOT NULL, `note` TEXT NOT NULL, `frequency` TEXT NOT NULL, `dayOfPeriod` INTEGER NOT NULL, `active` INTEGER NOT NULL, `autoPost` INTEGER NOT NULL, `lastPostedPeriod` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO transactions VALUES ('t_real','EXPENSE',15460,'food','晚餐','支付宝',NULL,1766700000000,'2025-12',1000,1000)")
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, LedgerDatabase::class.java, dbName)
            .addMigrations(LedgerDatabase.MIGRATION_1_2, LedgerDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = upgraded.ledgerDao()
            assertEquals(15460L, dao.getTransactionById("t_real")?.amountCents)
            dao.upsertTransactionRefund(TransactionRefundEntity("ref_1", "t_real", "AA_SPLIT", 5000L, "微信支付", "朋友AA", 1766700060000L, 1000L, 1000L))
            assertEquals(1, dao.getRefundsForTransactionOnce("t_real").size)
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `json backup round-trips transaction refunds and renames refund account on cascade`() = runTest {
        val dao = db.ledgerDao()
        val ext = com.example.data.LedgerExtendedRepository(dao)
        val now = 1_766_700_000_000L
        dao.upsertTransaction(TransactionEntity("tx_d", "EXPENSE", 30000L, "food", "聚餐", "支付宝", null, now, "2025-12", now, now))
        dao.upsertTransactionRefund(TransactionRefundEntity("rf_1", "tx_d", "AA_SPLIT", 10000L, "微信支付", "小明", now + 1000, now, now))

        val json = transferRepo.buildJsonBackup().getOrThrow()
        val decoded = LedgerBackupCodec.decodeJson(json.toByteArray(Charsets.UTF_8))
        assertEquals(1, decoded.transactionRefunds.size)
        assertEquals("AA_SPLIT", decoded.transactionRefunds.single().kind)

        val legacyJson = """{"schemaVersion":1,"transactions":[],"monthlyBudgets":[],"categoryBudgets":[],"customCategories":[],"accounts":[],"recurringRules":[]}"""
        assertTrue(LedgerBackupCodec.decodeJson(legacyJson.toByteArray(Charsets.UTF_8)).transactionRefunds.isEmpty())

        transferRepo.applyJsonBackup(decoded, BackupRestoreMode.REPLACE).getOrThrow()
        assertEquals(1, dao.getAllTransactionRefundsOnce().size)

        // Account rename cascades to transaction_refunds.accountName
        ext.saveAccount("default_wechat", "微信零钱", AccountType.EWALLET, 0L, "#1E825C").getOrThrow()
        assertEquals("微信零钱", dao.getTransactionRefundById("rf_1")?.accountName)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `viewmodel accounting invariants hold for partial aa refund and full refund`() = kotlinx.coroutines.runBlocking {
        kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.Dispatchers.Unconfined)
        try {
            val dao = db.ledgerDao()
            val repo = com.example.data.LedgerRepository(dao)
            val ext = com.example.data.LedgerExtendedRepository(dao)
            val vm = com.example.ui.LedgerViewModel(repo, ext, profileStore)
            val now = System.currentTimeMillis()
            val ym = com.example.data.LedgerDateUtils.yearMonthFromMillis(now)

            // Paid ¥300 food via Alipay; AA ¥100 to WeChat; refund ¥50 to Alipay -> net food ¥150, Alipay -250, WeChat +100
            dao.upsertTransaction(TransactionEntity("tx_dinner", "EXPENSE", 30000L, "food", "聚餐", "支付宝", null, now, ym, now, now))
            dao.upsertTransactionRefund(TransactionRefundEntity("rf_aa", "tx_dinner", RefundKind.AA_SPLIT.name, 10000L, "微信支付", "小明", now, now, now))
            dao.upsertTransactionRefund(TransactionRefundEntity("rf_part", "tx_dinner", RefundKind.REFUND.name, 5000L, "支付宝", "券退", now, now, now))
            dao.upsertCategoryBudget(CategoryBudgetEntity("${ym}_food", ym, "food", 20000L, now, now))

            // Full refund on another day/category: shopping ¥80 refunded ¥80 -> omitted from categoryStats and net = 0
            dao.upsertTransaction(TransactionEntity("tx_shop", "EXPENSE", 8000L, "shopping", "退货", "银行卡", null, now, ym, now, now))
            dao.upsertTransactionRefund(TransactionRefundEntity("rf_shop", "tx_shop", RefundKind.REFUND.name, 8000L, "银行卡", "全额退", now, now, now))

            val state = kotlinx.coroutines.withTimeout(5_000L) {
                vm.dashboardState.first { !it.isLoading && it.transactionsById.size == 2 }
            }
            assertEquals(15000L, state.monthlyExpenseCents)
            assertEquals(0L, state.monthlyIncomeCents)
            assertEquals(-25000L, state.accountSummaries.first { it.name == "支付宝" }.currentBalanceCents)
            assertEquals(10000L, state.accountSummaries.first { it.name == "微信支付" }.currentBalanceCents)
            assertEquals(0L, state.accountSummaries.first { it.name == "银行卡" }.currentBalanceCents)
            assertEquals(-15000L, state.netWorthCents)
            assertEquals(15000L, state.categoryBudgets.single { it.category.id == "food" }.spentCents)
            assertEquals(listOf("food"), state.categoryStats.map { it.category.id })

            vm.updateSearchQuery("AA")
            val searchedState = kotlinx.coroutines.withTimeout(5_000L) {
                vm.dashboardState.first { it.searchQuery == "AA" && !it.isLoading }
            }
            val searched = searchedState.dailyGroups.flatMap { it.items }
            assertEquals(listOf("tx_dinner"), searched.map { it.id })
        } finally {
            kotlinx.coroutines.Dispatchers.resetMain()
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `setting current balance back-calculates initialBalance without double-subtracting history`() = kotlinx.coroutines.runBlocking {
        kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.Dispatchers.Unconfined)
        try {
            val dao = db.ledgerDao()
            val repo = com.example.data.LedgerRepository(dao)
            val ext = com.example.data.LedgerExtendedRepository(dao)
            val vm = com.example.ui.LedgerViewModel(repo, ext, profileStore)
            val now = System.currentTimeMillis()
            val ym = com.example.data.LedgerDateUtils.yearMonthFromMillis(now)

            // Existing history: ¥154.60 Alipay expense with ¥50 AA split returned to WeChat
            dao.upsertTransaction(TransactionEntity("tx_hist", "EXPENSE", 15460L, "food", "聚餐", "支付宝", null, now, ym, now, now))
            dao.upsertTransactionRefund(TransactionRefundEntity("rf_wx", "tx_hist", RefundKind.AA_SPLIT.name, 5000L, "微信支付", "朋友AA", now, now, now))

            // 1. Set Alipay current balance to ¥1,000.00 -> initialBalanceCents = 100000 - (-15460) = 115460
            ext.saveAccountByCurrentBalance("default_alipay", "支付宝", AccountType.EWALLET, 100000L, "#2D768F").getOrThrow()
            assertEquals(115460L, dao.getAccountById("default_alipay")?.initialBalanceCents)

            // 2. Set WeChat current balance to ¥500.00 -> initialBalanceCents = 50000 - (+5000) = 45000
            ext.saveAccountByCurrentBalance("default_wechat", "微信支付", AccountType.EWALLET, 50000L, "#1E825C").getOrThrow()
            assertEquals(45000L, dao.getAccountById("default_wechat")?.initialBalanceCents)

            // 3. Credit card negative balance (-¥320.50)
            ext.saveAccountByCurrentBalance("default_credit", "信用卡", AccountType.CREDIT, -32050L, "#D45B43").getOrThrow()
            assertEquals(-32050L, dao.getAccountById("default_credit")?.initialBalanceCents)

            val s1 = kotlinx.coroutines.withTimeout(5_000L) {
                vm.dashboardState.first {
                    !it.isLoading && it.accountSummaries.any { a -> a.name == "支付宝" && a.currentBalanceCents == 100000L }
                }
            }
            assertEquals(100000L, s1.accountSummaries.first { it.name == "支付宝" }.currentBalanceCents)
            assertEquals(50000L, s1.accountSummaries.first { it.name == "微信支付" }.currentBalanceCents)
            assertEquals(-32050L, s1.accountSummaries.first { it.name == "信用卡" }.currentBalanceCents)
            assertEquals(10460L, s1.monthlyExpenseCents) // 154.60 - 50.00 AA, zero pollution!

            // 4. Subsequent -¥15.00 expense reduces Alipay to ¥985.00
            repo.addTransaction(TransactionType.EXPENSE, 1500L, "food", "早餐", "支付宝", now).getOrThrow()
            val s2 = kotlinx.coroutines.withTimeout(5_000L) {
                vm.dashboardState.first {
                    !it.isLoading && it.accountSummaries.any { a -> a.name == "支付宝" && a.currentBalanceCents == 98500L }
                }
            }
            assertEquals(98500L, s2.accountSummaries.first { it.name == "支付宝" }.currentBalanceCents)

            // 5. Rename Alipay -> 我的支付宝 while calibrating current balance to ¥2,000.00
            ext.saveAccountByCurrentBalance("default_alipay", "我的支付宝", AccountType.EWALLET, 200000L, "#2D768F").getOrThrow()
            assertEquals(216960L, dao.getAccountById("default_alipay")?.initialBalanceCents) // 200000 - (-15460 - 1500)
            val s3 = kotlinx.coroutines.withTimeout(5_000L) {
                vm.dashboardState.first {
                    !it.isLoading && it.accountSummaries.any { a -> a.name == "我的支付宝" && a.currentBalanceCents == 200000L }
                }
            }
            assertEquals(200000L, s3.accountSummaries.first { it.name == "我的支付宝" }.currentBalanceCents)
        } finally {
            kotlinx.coroutines.Dispatchers.resetMain()
        }
    }
}
