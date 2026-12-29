package com.example.data

import com.example.data.local.LedgerDao
import com.example.data.local.TransactionEntity
import com.example.data.local.UserProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class LedgerDataTransferRepository(
    private val dao: LedgerDao,
    private val userProfileStore: UserProfileStore,
) {
    suspend fun buildJsonBackup(): Result<String> = runTransfer {
        val profile = userProfileStore.profileFlow.first()
        val snapshot = LedgerBackupSnapshot(
            exportedAtMillis = System.currentTimeMillis(),
            profileDisplayName = profile.displayName,
            profileSubtitle = profile.subtitle,
            transactions = dao.getAllTransactionsOnce(),
            monthlyBudgets = dao.getAllMonthlyBudgetsOnce(),
            categoryBudgets = dao.getAllCategoryBudgetsOnce(),
            customCategories = dao.getAllCustomCategoriesOnce(),
            accounts = dao.getAllAccountsOnce(),
            recurringRules = dao.getAllRecurringRulesOnce(),
            transactionRefunds = dao.getAllTransactionRefundsOnce(),
        )
        LedgerBackupCodec.encodeJson(snapshot)
    }

    suspend fun buildTransactionsCsv(): Result<String> = runTransfer {
        LedgerBackupCodec.exportTransactionsCsv(dao.getAllTransactionsOnce(), dao.getAllCustomCategoriesOnce())
    }

    suspend fun previewJsonBackup(rawBytes: ByteArray, fileName: String): Result<JsonBackupPreview> = runTransfer {
        val snapshot = LedgerBackupCodec.decodeJson(rawBytes)
        val existingIds = dao.getAllTransactionsOnce().mapTo(HashSet()) { it.id }
        val duplicates = snapshot.transactions.count { it.id in existingIds }
        JsonBackupPreview(fileName, snapshot, snapshot.transactions.size - duplicates, duplicates)
    }

    suspend fun applyJsonBackup(
        snapshot: LedgerBackupSnapshot,
        mode: BackupRestoreMode,
    ): Result<BackupRestoreReport> = runTransfer {
        val existingIds = if (mode == BackupRestoreMode.MERGE) {
            dao.getAllTransactionsOnce().mapTo(HashSet()) { it.id }
        } else {
            emptySet()
        }
        val toWrite = if (mode == BackupRestoreMode.MERGE) {
            snapshot.transactions.filter { it.id !in existingIds }
        } else {
            snapshot.transactions
        }
        val existingRefundIds = if (mode == BackupRestoreMode.MERGE) {
            dao.getAllTransactionRefundsOnce().mapTo(HashSet()) { it.id }
        } else {
            emptySet()
        }
        val refundsToWrite = if (mode == BackupRestoreMode.MERGE) {
            snapshot.transactionRefunds.filter { it.id !in existingRefundIds }
        } else {
            snapshot.transactionRefunds
        }
        dao.restoreBackupAtomic(
            replaceExisting = mode == BackupRestoreMode.REPLACE,
            transactions = toWrite,
            monthlyBudgets = snapshot.monthlyBudgets,
            categoryBudgets = snapshot.categoryBudgets,
            customCategories = snapshot.customCategories,
            accounts = snapshot.accounts,
            recurringRules = snapshot.recurringRules,
            transactionRefunds = refundsToWrite,
        )
        if (mode == BackupRestoreMode.REPLACE) {
            runCatching {
                userProfileStore.updateProfile(snapshot.profileDisplayName, snapshot.profileSubtitle)
                val validAccounts = (LedgerCatalog.accounts + snapshot.accounts.map { it.name }).toSet()
                val currentLast = userProfileStore.profileFlow.first().lastUsedAccount
                if (currentLast != null && currentLast !in validAccounts) {
                    userProfileStore.updateLastUsedAccount(validAccounts.first())
                }
            }
        }
        BackupRestoreReport(
            importedTransactions = toWrite.size,
            skippedDuplicates = snapshot.transactions.size - toWrite.size,
            accountsCount = snapshot.accounts.size,
            budgetsCount = snapshot.monthlyBudgets.size + snapshot.categoryBudgets.size,
            customCategoriesCount = snapshot.customCategories.size,
            recurringRulesCount = snapshot.recurringRules.size,
            mode = mode,
        )
    }

    suspend fun previewBillCsv(rawBytes: ByteArray, fileName: String): Result<BillImportPreview> = runTransfer {
        val existingTx = dao.getAllTransactionsOnce()
        val customCats = dao.getAllCustomCategoriesOnce().map { it.toRecord().toLedgerCategory() }
        val accountNames = (LedgerCatalog.accounts + dao.getAllAccountsOnce().map { it.name }).distinct()
        BillCsvImporter.parse(rawBytes, fileName, existingTx, customCats, accountNames)
    }

    suspend fun applyBillImport(preview: BillImportPreview, fallbackAccountName: String): Result<Int> = runTransfer {
        val safeFallback = fallbackAccountName.trim().ifEmpty { preview.defaultAccountName }.take(30)
        val now = System.currentTimeMillis()
        val entities = preview.newItems.map { item ->
            val account = item.detectedAccountName?.takeIf { it.isNotBlank() } ?: safeFallback
            val safeTo = if (item.type == TransactionType.TRANSFER) {
                item.toAccountName?.takeIf { it.isNotBlank() && it != account }
            } else null
            val effectiveType = if (item.type == TransactionType.TRANSFER && safeTo == null) {
                TransactionType.EXPENSE
            } else item.type
            TransactionEntity(
                id = item.id,
                type = effectiveType.name,
                amountCents = item.amountCents,
                categoryId = if (effectiveType == TransactionType.TRANSFER) "transfer" else item.categoryId,
                note = item.note.trim().take(120),
                accountName = account,
                toAccountName = safeTo,
                occurredAtMillis = item.occurredAtMillis,
                yearMonth = item.yearMonth,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        }
        if (entities.isNotEmpty()) dao.upsertTransactions(entities)
        entities.size
    }

    private suspend inline fun <T> runTransfer(crossinline block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
