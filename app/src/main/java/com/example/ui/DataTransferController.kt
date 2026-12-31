package com.example.ui

import android.content.ContentResolver
import android.net.Uri
import com.example.data.BackupRestoreMode
import com.example.data.BillImportPreview
import com.example.data.LedgerBackupPreview
import com.example.data.LedgerDataTransferRepository
import com.example.data.MAX_JSON_BYTES
import com.example.data.readBounded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DataTransferUiState(
    val isBusy: Boolean = false,
    val pendingBackup: LedgerBackupPreview? = null,
    val pendingBillImport: BillImportPreview? = null,
)

internal class DataTransferController(
    private val scope: CoroutineScope,
    private val dataTransferRepository: LedgerDataTransferRepository,
    private val _snackbarEvents: MutableSharedFlow<String>,
) {
    private val _transferState = MutableStateFlow(DataTransferUiState())
    val transferState: StateFlow<DataTransferUiState> = _transferState.asStateFlow()

    // ---- Backup, Export & Third-Party CSV Bill Import ----

    fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri) {
        if (_transferState.value.isBusy) return
        scope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.exportBackup {
                checkNotNull(contentResolver.openOutputStream(uri, "wt")) { "无法写入备份" }
            }
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess {
                _snackbarEvents.tryEmit("完整备份已导出（ZIP）")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "导出备份失败")
            }
        }
    }

    fun exportCsvToUri(contentResolver: ContentResolver, uri: Uri) {
        if (_transferState.value.isBusy) return
        scope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.buildTransactionsCsv().mapCatching { csv ->
                writeTextToUri(contentResolver, uri, csv)
            }
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess {
                _snackbarEvents.tryEmit("账单表格已导出（CSV）")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "导出 CSV 失败")
            }
        }
    }

    fun inspectBackupUri(contentResolver: ContentResolver, uri: Uri, fileName: String, onReady: () -> Unit) {
        if (_transferState.value.isBusy) return
        scope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.inspectBackup(fileName) {
                checkNotNull(contentResolver.openInputStream(uri)) { "无法读取备份" }
            }
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess { preview ->
                clearPendingTransfer()
                _transferState.value = _transferState.value.copy(pendingBackup = preview, pendingBillImport = null)
                onReady()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "无法读取备份文件")
            }
        }
    }

    fun confirmRestoreBackup(mode: BackupRestoreMode, onComplete: () -> Unit) {
        val pending = _transferState.value.pendingBackup ?: return
        if (_transferState.value.isBusy) return
        scope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.applyBackup(pending, mode)
            result.onSuccess { report ->
                pending.archive?.delete()
                _transferState.value = _transferState.value.copy(isBusy = false)
                val msg = if (mode == BackupRestoreMode.REPLACE) {
                    "已覆盖恢复 ${report.importedTransactions} 笔账单"
                } else {
                    "已合并导入 ${report.importedTransactions} 笔账单（跳过 ${report.skippedDuplicates} 笔重复）"
                }
                _snackbarEvents.tryEmit(msg)
                onComplete()
            }.onFailure { err ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                _snackbarEvents.tryEmit(err.localizedMessage ?: "恢复备份失败")
            }
        }
    }

    fun inspectBillCsvUri(contentResolver: ContentResolver, uri: Uri, fileName: String, onReady: () -> Unit) {
        if (_transferState.value.isBusy) return
        scope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = runCatching { readBytesFromUri(contentResolver, uri) }
                .fold(
                    onSuccess = { bytes -> dataTransferRepository.previewBillCsv(bytes, fileName) },
                    onFailure = { Result.failure(it) },
                )
            _transferState.value = _transferState.value.copy(isBusy = false)
            result.onSuccess { preview ->
                clearPendingTransfer()
                _transferState.value = _transferState.value.copy(pendingBillImport = preview, pendingBackup = null)
                onReady()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "无法解析该 CSV 账单")
            }
        }
    }

    fun confirmImportBillCsv(fallbackAccountName: String, onComplete: () -> Unit) {
        val pending = _transferState.value.pendingBillImport ?: return
        if (_transferState.value.isBusy) return
        scope.launch {
            _transferState.value = _transferState.value.copy(isBusy = true)
            val result = dataTransferRepository.applyBillImport(pending, fallbackAccountName)
            result.onSuccess { count ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                val msg = if (count > 0) "已导入 $count 笔${pending.source.label}" else "所有账单均已存在，未新增记录"
                _snackbarEvents.tryEmit(msg)
                onComplete()
            }.onFailure { err ->
                _transferState.value = _transferState.value.copy(isBusy = false)
                _snackbarEvents.tryEmit(err.localizedMessage ?: "导入账单失败")
            }
        }
    }

    fun clearPendingTransfer() {
        _transferState.value.pendingBackup?.archive?.delete()
        _transferState.value = _transferState.value.copy(pendingBackup = null, pendingBillImport = null)
    }

    private suspend fun writeTextToUri(resolver: ContentResolver, uri: Uri, content: String) =
        withContext(Dispatchers.IO) {
            resolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("无法写入目标文件")
        }

    private suspend fun readBytesFromUri(resolver: ContentResolver, uri: Uri): ByteArray =
        withContext(Dispatchers.IO) {
            resolver.openInputStream(uri)?.use { input ->
                input.readBounded(MAX_JSON_BYTES)
            } ?: throw IllegalStateException("无法读取所选文件")
        }
}
