package com.example.data

import com.example.data.local.LedgerDao
import com.example.data.local.MemoryPhotoPaths
import java.io.InputStream
import java.io.OutputStream
import java.io.File
import kotlinx.coroutines.NonCancellable
import com.example.data.local.TransactionEntity
import com.example.data.local.UserProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class LedgerDataTransferRepository(
    private val dao: LedgerDao,
    private val userProfileStore: UserProfileStore,
    private val photos: LedgerPhotos? = null,
) {
    private suspend fun snapshot(): LedgerBackupSnapshot {
        val profile = userProfileStore.profileFlow.first()
        return LedgerBackupSnapshot(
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
            hiddenDefaultAccountIds = profile.hiddenDefaultAccountIds.sorted(),
        )
    }

    suspend fun buildJsonBackup(): Result<String> = runTransfer {
        LedgerBackupCodec.encodeJson(snapshot())
    }

    suspend fun exportBackup(open: () -> OutputStream): Result<Unit> = runTransfer {
        val files = checkNotNull(photos)
        files.locked { LedgerArchive.write(snapshot(), files.directory, open) }
    }

    suspend fun inspectBackup(fileName: String, open: () -> InputStream): Result<LedgerBackupPreview> = runTransfer {
        val files = checkNotNull(photos)
        val (snap, archive) = open().use { LedgerArchive.inspect(it, files.cache) }
        try {
            val ids = dao.getAllTransactionsOnce().mapTo(hashSetOf()) { it.id }
            val duplicates = snap.transactions.count { it.id in ids }
            val missing = if (archive != null) 0 else snap.transactions.photoNames().count { !File(files.directory, it).isFile }
            LedgerBackupPreview(fileName, snap, snap.transactions.size - duplicates, duplicates, archive, missing)
        } catch (e: Throwable) {
            archive?.delete()
            throw e
        }
    }

    suspend fun buildTransactionsCsv(): Result<String> = runTransfer {
        LedgerBackupCodec.exportTransactionsCsv(dao.getAllTransactionsOnce(), dao.getAllCustomCategoriesOnce())
    }

    suspend fun previewJsonBackup(rawBytes: ByteArray, fileName: String): Result<LedgerBackupPreview> = runTransfer {
        val snapshot = LedgerBackupCodec.decodeJson(rawBytes)
        val existingIds = dao.getAllTransactionsOnce().mapTo(HashSet()) { it.id }
        val duplicates = snapshot.transactions.count { it.id in existingIds }
        LedgerBackupPreview(fileName, snapshot, snapshot.transactions.size - duplicates, duplicates)
    }

    suspend fun applyJsonBackup(
        snapshot: LedgerBackupSnapshot,
        mode: BackupRestoreMode,
    ): Result<BackupRestoreReport> = runTransfer { restore(snapshot, mode, null) }

    suspend fun applyBackup(preview: LedgerBackupPreview, mode: BackupRestoreMode): Result<BackupRestoreReport> = runTransfer {
        checkNotNull(photos).locked {
            restore(preview.snapshot, mode, preview.archive)
        }
    }

    private suspend fun restore(snapshot: LedgerBackupSnapshot, mode: BackupRestoreMode, archive: File?): BackupRestoreReport {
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
        val files = photos
        val oldNames = if (mode == BackupRestoreMode.REPLACE && files != null) {
            dao.getPhotoReferences().flatMapTo(hashSetOf(), MemoryPhotoPaths::decode)
        } else emptySet()
        suspend fun commit(rows: List<TransactionEntity>) {
            dao.restoreBackupAtomic(
                replaceExisting = mode == BackupRestoreMode.REPLACE,
                transactions = rows,
                monthlyBudgets = snapshot.monthlyBudgets,
                categoryBudgets = snapshot.categoryBudgets,
                customCategories = snapshot.customCategories,
                accounts = snapshot.accounts,
                recurringRules = snapshot.recurringRules,
                transactionRefunds = refundsToWrite,
            )
        }
        // Avoid cancellation between Room commit and ownership transfer of the new files.
        withContext(NonCancellable) {
            when {
                archive != null -> LedgerArchive.restore(archive, checkNotNull(files).directory, toWrite, ::commit)
                files != null -> commit(toWrite.map { tx ->
                    val available = MemoryPhotoPaths.decode(tx.photoPaths).filter { File(files.directory, it).isFile }
                    tx.copy(photoPaths = MemoryPhotoPaths.encode(available))
                })
                else -> commit(toWrite)
            }
            runCatching { files?.removeUnused(oldNames) }
        }
        if (mode == BackupRestoreMode.REPLACE) {
            runCatching {
                userProfileStore.updateProfile(snapshot.profileDisplayName, snapshot.profileSubtitle)
                val snapshotAccountIds = snapshot.accounts.mapTo(HashSet()) { it.id }
                val effectiveHidden = snapshot.hiddenDefaultAccountIds
                    .filterTo(HashSet()) { it in LedgerCatalog.defaultAccountIds && it !in snapshotAccountIds }
                userProfileStore.updateHiddenDefaultAccountIds(effectiveHidden)
                val activeDefaultNames = LedgerCatalog.defaultAccounts
                    .filter { it.id !in effectiveHidden }
                    .map { it.name }
                val validAccounts = (activeDefaultNames + snapshot.accounts.map { it.name }).toSet()
                val currentLast = userProfileStore.profileFlow.first().lastUsedAccount
                if (currentLast != null && currentLast !in validAccounts) {
                    validAccounts.firstOrNull()?.let { userProfileStore.updateLastUsedAccount(it) }
                }
            }
        } else {
            runCatching {
                val importedAccountIds = snapshot.accounts.mapTo(HashSet()) { it.id }
                val currentHidden = userProfileStore.profileFlow.first().hiddenDefaultAccountIds
                val remainingHidden = currentHidden - importedAccountIds
                if (remainingHidden != currentHidden) {
                    userProfileStore.updateHiddenDefaultAccountIds(remainingHidden)
                }
            }
        }
        return BackupRestoreReport(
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
        val hiddenDefaults = userProfileStore.profileFlow.first().hiddenDefaultAccountIds
        val activeDefaultNames = LedgerCatalog.defaultAccounts
            .filter { it.id !in hiddenDefaults }
            .map { it.name }
        val accountNames = (activeDefaultNames + dao.getAllAccountsOnce().map { it.name })
            .distinct()
            .ifEmpty { LedgerCatalog.accounts }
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
