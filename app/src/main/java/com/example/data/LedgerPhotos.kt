package com.example.data

import android.content.Context
import com.example.data.local.LedgerDao
import com.example.data.local.MemoryPhotoPaths
import com.example.data.local.MemoryPhotoStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class LedgerPhotos(
    context: Context,
    private val dao: LedgerDao,
    private val scope: CoroutineScope = cleanupScope,
) {
    private val app = context.applicationContext
    internal val directory = MemoryPhotoStore.photoDir(app)
    internal val cache = File(app.cacheDir, "ledger-previews")

    internal suspend fun <T> locked(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { lock.withLock { block() } }

    internal suspend fun removeUnused(candidates: Collection<String>) {
        if (candidates.isEmpty()) return
        val live = dao.getPhotoReferences().flatMapTo(hashSetOf(), MemoryPhotoPaths::decode)
        MemoryPhotoStore.deletePhotos(app, candidates.filterNot(live::contains))
    }

    fun afterDelete(names: List<String>) {
        if (names.isEmpty()) return
        scope.launch {
            // Keep photos through the undo toast, even if the sheet or activity closes.
            delay(60_000)
            runCatching { locked { removeUnused(names) } }
        }
    }

    fun recoverAfterRestart(startedAt: Long) = scope.launch {
        runCatching {
            locked {
                cache.listFiles()?.filter { it.lastModified() < startedAt }?.forEach { it.delete() }
                val stale = directory.listFiles().orEmpty()
                    .filter { it.isFile && it.lastModified() < startedAt && MemoryPhotoPaths.isSafeFileName(it.name) }
                removeUnused(stale.map { it.name })
            }
        }
    }

    internal suspend fun clear() = MemoryPhotoStore.clearAll(app)

    private companion object {
        val lock = Mutex()
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
