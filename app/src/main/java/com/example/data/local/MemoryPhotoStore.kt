package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MemoryPhotoPaths {
    const val MAX_PHOTOS = 3
    private val SAFE_NAME_REGEX = Regex("^[a-zA-Z0-9._-]{1,80}$")

    fun isSafeFileName(name: String): Boolean =
        name != "." && SAFE_NAME_REGEX.matches(name) && !name.contains("..")

    fun decode(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { isSafeFileName(it) }
            .distinct()
            .take(MAX_PHOTOS)
            .toList()
    }

    fun encode(fileNames: List<String>): String =
        fileNames.asSequence()
            .map { it.trim() }
            .filter { isSafeFileName(it) }
            .distinct()
            .take(MAX_PHOTOS)
            .joinToString("\n")
}

object MemoryPhotoStore {
    private const val DIR_NAME = "tx_memories"
    private const val MAX_IMPORT_EDGE_PX = 1440
    private const val JPEG_QUALITY = 84
    private const val MAX_CACHE_KB = 20 * 1024

    private val bitmapCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    internal fun photoDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME)

    private fun cacheKey(fileName: String, maxDimPx: Int): String = "$fileName:$maxDimPx"

    suspend fun importFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        runCatching {
            val orientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = resolver.openInputStream(uri) ?: return@runCatching null
            // Bounds-only decoding returns null even for a valid photo. Check the dimensions below.
            boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMPORT_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val transformed = normalizeBitmap(decoded, orientation, MAX_IMPORT_EDGE_PX)
            if (transformed !== decoded) decoded.recycle()

            val dir = photoDir(appContext).apply { mkdirs() }
            val finalName = "mem_${UUID.randomUUID().toString().replace("-", "").take(16)}.jpg"
            val tmpFile = File(dir, "$finalName.tmp")
            val finalFile = File(dir, finalName)
            try {
                FileOutputStream(tmpFile).use { out ->
                    check(transformed.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                        "JPEG compress failed"
                    }
                    out.flush()
                }
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                finalName
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
                transformed.recycle()
            }
        }.getOrNull()
    }

    suspend fun loadImageBitmap(
        context: Context,
        fileName: String,
        maxDimPx: Int,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!MemoryPhotoPaths.isSafeFileName(fileName)) return@withContext null
        val targetDim = maxDimPx.coerceIn(64, 2048)
        val key = cacheKey(fileName, targetDim)
        synchronized(bitmapCache) { bitmapCache.get(key) }?.let { return@withContext it.asImageBitmap() }

        val file = File(photoDir(context), fileName)
        if (!file.isFile) return@withContext null
        val bitmap = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetDim)
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull() ?: return@withContext null

        synchronized(bitmapCache) { bitmapCache.put(key, bitmap) }
        bitmap.asImageBitmap()
    }

    suspend fun deletePhotos(context: Context, fileNames: Collection<String>) = withContext(Dispatchers.IO) {
        if (fileNames.isEmpty()) return@withContext
        val dir = photoDir(context)
        val safeNames = fileNames.filter { MemoryPhotoPaths.isSafeFileName(it) }.toSet()
        if (safeNames.isEmpty()) return@withContext
        safeNames.forEach { name ->
            runCatching { File(dir, name).delete() }
        }
        synchronized(bitmapCache) {
            val keysToRemove = bitmapCache.snapshot().keys.filter { key ->
                val prefix = key.substringBefore(':')
                prefix in safeNames
            }
            keysToRemove.forEach { bitmapCache.remove(it) }
        }
    }

    suspend fun clearAll(context: Context) = withContext(Dispatchers.IO) {
        val dir = photoDir(context)
        if (dir.isDirectory) {
            dir.listFiles()?.forEach { file ->
                runCatching { file.delete() }
            }
        }
        synchronized(bitmapCache) { bitmapCache.evictAll() }
    }

    suspend fun loadCompressedBase64Jpeg(
        context: Context,
        fileName: String,
        maxEdgePx: Int = 768,
        quality: Int = 72,
    ): String? = withContext(Dispatchers.IO) {
        if (!MemoryPhotoPaths.isSafeFileName(fileName)) return@withContext null
        val file = File(photoDir(context), fileName)
        if (!file.isFile) return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            val resized = normalizeBitmap(decoded, ExifInterface.ORIENTATION_NORMAL, maxEdgePx)
            if (resized !== decoded) decoded.recycle()
            try {
                val out = ByteArrayOutputStream()
                check(resized.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 92), out)) {
                    "Base64 JPEG compress failed"
                }
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } finally {
                resized.recycle()
            }
        }.getOrNull()
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val maxDim = maxOf(width, height)
        while ((maxDim / (sample * 2)) >= maxEdge) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun normalizeBitmap(source: Bitmap, orientation: Int, maxEdge: Int): Bitmap {
        val matrix = Matrix()
        val maxDim = maxOf(source.width, source.height)
        if (maxDim > maxEdge) {
            val scale = maxEdge.toFloat() / maxDim.toFloat()
            matrix.postScale(scale, scale)
        }
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        if (matrix.isIdentity) return source
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
}
