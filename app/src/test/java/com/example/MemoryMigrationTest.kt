package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LedgerDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryMigrationTest {

    @Test
    fun `MIGRATION_3_4 preserves existing v3 transactions and passes full Room schema validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_3_4_test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { raw ->
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `note` TEXT NOT NULL, `accountName` TEXT NOT NULL, `toAccountName` TEXT, `occurredAtMillis` INTEGER NOT NULL, `yearMonth` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_yearMonth` ON `transactions` (`yearMonth`)")
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_occurredAtMillis` ON `transactions` (`occurredAtMillis`)")
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS `transaction_refunds` (`id` TEXT NOT NULL, `parentTransactionId` TEXT NOT NULL, `kind` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `accountName` TEXT NOT NULL, `note` TEXT NOT NULL, `occurredAtMillis` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_refunds_parentTransactionId` ON `transaction_refunds` (`parentTransactionId`)")
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_refunds_occurredAtMillis` ON `transaction_refunds` (`occurredAtMillis`)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `monthly_budgets` (`yearMonth` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`yearMonth`))")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `category_budgets` (`id` TEXT NOT NULL, `yearMonth` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_category_budgets_yearMonth` ON `category_budgets` (`yearMonth`)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `custom_categories` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `accountType` TEXT NOT NULL, `initialBalanceCents` INTEGER NOT NULL, `colorHex` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `recurring_rules` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `accountName` TEXT NOT NULL, `note` TEXT NOT NULL, `frequency` TEXT NOT NULL, `dayOfPeriod` INTEGER NOT NULL, `active` INTEGER NOT NULL, `autoPost` INTEGER NOT NULL DEFAULT 1, `lastPostedPeriod` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            raw.execSQL(
                "INSERT INTO `transactions` VALUES ('tx_legacy', 'EXPENSE', 18901, 'food', '旧账单备注', '微信支付', NULL, 1766700000000, '2025-12', 1766700000000, 1766700000000)",
            )
            raw.version = 3
        }

        val migratedDb = Room.databaseBuilder(context, LedgerDatabase::class.java, dbName)
            .addMigrations(
                LedgerDatabase.MIGRATION_1_2,
                LedgerDatabase.MIGRATION_2_3,
                LedgerDatabase.MIGRATION_3_4,
                LedgerDatabase.MIGRATION_4_5,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val txs = migratedDb.ledgerDao().observeTransactions().first()
            assertEquals(1, txs.size)
            val tx = txs.single()
            assertEquals("tx_legacy", tx.id)
            assertEquals(18901L, tx.amountCents)
            assertEquals("旧账单备注", tx.note)
            assertEquals("", tx.memoryNote)
            assertEquals("", tx.photoPaths)
            assertEquals("", tx.aiTitle)
            assertEquals("", tx.aiReply)
            assertEquals("", tx.aiQuote)
            assertEquals(0L, tx.aiGeneratedAtMillis)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }
}
