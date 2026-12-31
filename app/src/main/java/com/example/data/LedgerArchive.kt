package com.example.data

import android.graphics.BitmapFactory
import com.example.data.local.MemoryPhotoPaths
import com.example.data.local.TransactionEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal fun List<TransactionEntity>.photoNames(): Set<String> =
    flatMapTo(linkedSetOf()) { MemoryPhotoPaths.decode(it.photoPaths) }

internal const val MAX_JSON_BYTES = 25 * 1024 * 1024

internal fun InputStream.copyBounded(out: OutputStream, limit: Long) {
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val size = read(buffer)
        if (size < 0) return
        total += size
        require(total <= limit) { "文件超出大小限制" }
        out.write(buffer, 0, size)
    }
}

internal fun InputStream.readBounded(limit: Int): ByteArray =
    ByteArrayOutputStream().also { copyBounded(it, limit.toLong()) }.toByteArray()

/** A ZIP holds one ledger.json and the original app-managed JPEGs. Never extract a ZIP path directly. */
internal object LedgerArchive {
    private const val JSON = "ledger.json"
    private const val MAX_PHOTO_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL = 2_000_000_000L

    fun write(snapshot: LedgerBackupSnapshot, directory: File, open: () -> OutputStream) {
        val json = LedgerBackupCodec.encodeJson(snapshot).toByteArray()
        require(json.size <= MAX_JSON_BYTES) { "账本数据超过 25 MB，未导出" }
        val photos = snapshot.transactions.photoNames().map { File(directory, it) }
        require(photos.all { it.isFile && it.length() in 1L..MAX_PHOTO_BYTES.toLong() }) {
            "部分照片缺失或过大，未导出。请检查账单照片后重试"
        }
        require(json.size + photos.sumOf { it.length() + 512 } < MAX_TOTAL - 1024) { "备份超过 2 GB" }
        ZipOutputStream(open().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON))
            zip.write(json)
            zip.closeEntry()
            zip.setLevel(0) // JPEG data is already compressed.
            for (file in photos) {
                val bytes = file.inputStream().use { it.readBounded(MAX_PHOTO_BYTES) }
                checkPhoto(bytes)
                zip.putNextEntry(ZipEntry("photos/${file.name}"))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private fun checkPhoto(bytes: ByteArray) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outMimeType == "image/jpeg" && bounds.outWidth in 1..1440 && bounds.outHeight in 1..1440) {
            "备份中有无效照片"
        }
    }

    private fun ZipFile.readChecked(name: String, limit: Int): ByteArray {
        val entry = requireNotNull(getEntry(name)) { "备份文件缺少账本或照片" }
        require(entry.size in 1L..limit.toLong()) { "备份条目大小异常" }
        val bytes = getInputStream(entry).use { it.readBounded(limit) }
        require(bytes.size.toLong() == entry.size && CRC32().apply { update(bytes) }.value == entry.crc) {
            "备份校验失败"
        }
        return bytes
    }

    fun inspect(input: InputStream, cache: File): Pair<LedgerBackupSnapshot, File?> {
        val stream = input.buffered()
        stream.mark(4)
        val zip = stream.read() == 80 && stream.read() == 75
        stream.reset()
        if (!zip) return LedgerBackupCodec.decodeJson(stream.readBounded(MAX_JSON_BYTES)) to null
        cache.mkdirs()
        val file = File.createTempFile("backup-", ".zip", cache)
        try {
            file.outputStream().use { stream.copyBounded(it, MAX_TOTAL) }
            val snapshot = ZipFile(file).use { archive ->
                val ledger = LedgerBackupCodec.decodeJson(archive.readChecked(JSON, MAX_JSON_BYTES))
                val expected = ledger.transactions.photoNames().mapTo(hashSetOf(JSON)) { "photos/$it" }
                require(archive.size() == expected.size) { "照片数量与账本不一致" }
                var total = 0L
                for (entry in archive.entries()) {
                    require(expected.remove(entry.name) && entry.size > 0) { "备份包含重复或未知文件" }
                    total += entry.size
                    require(entry.size <= (if (entry.name == JSON) MAX_JSON_BYTES else MAX_PHOTO_BYTES) &&
                        total <= MAX_TOTAL) { "备份内容过大" }
                }
                ledger
            }
            return snapshot to file
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }

    // Write fresh names before the single Room transaction. Never overwrite a live photo.
    suspend fun restore(
        file: File,
        directory: File,
        rows: List<TransactionEntity>,
        commit: suspend (List<TransactionEntity>) -> Unit,
    ) {
        val replacements = mutableMapOf<String, String>()
        try {
            ZipFile(file).use { zip ->
                for (old in rows.photoNames()) {
                    val bytes = zip.readChecked("photos/$old", MAX_PHOTO_BYTES)
                    checkPhoto(bytes)
                    directory.mkdirs()
                    val target = File(directory, "mem_${UUID.randomUUID()}.jpg")
                    check(target.createNewFile()) { "无法创建照片文件" }
                    replacements[old] = target.name
                    target.outputStream().use { out ->
                        out.write(bytes)
                        out.fd.sync()
                    }
                }
            }
            commit(rows.map { row ->
                row.copy(photoPaths = MemoryPhotoPaths.encode(MemoryPhotoPaths.decode(row.photoPaths).map(replacements::getValue)))
            })
        } catch (e: Throwable) {
            replacements.values.forEach { File(directory, it).delete() }
            throw e
        }
    }
}
