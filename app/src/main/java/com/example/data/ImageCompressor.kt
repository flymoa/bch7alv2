package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedImageResult(
    val localFile: File,
    val bitmap: Bitmap,
    val originalBytes: Long,
    val compressedBytes: Long,
    val width: Int,
    val height: Int,
    val qualityUsed: Int,
) {
    val savingsPercent: Int
        get() = if (originalBytes > 0L) {
            (((originalBytes - compressedBytes).toDouble() / originalBytes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 99)
        } else 0
}

object ImageCompressor {
    private const val MAX_LONG_EDGE_PX = 1600
    private const val TARGET_MAX_BYTES = 450 * 1024L
    private val QUALITY_STEPS = intArrayOf(82, 74, 66, 58)

    fun createCameraCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        return File(dir, "capture_${UUID.randomUUID()}.jpg")
    }

    fun deleteLocalFileSafely(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val file = File(path)
            if (file.exists()) file.delete()
        } catch (_: Exception) {
            // Non-fatal cleanup
        }
    }

    suspend fun compressAndSaveReceiptImage(
        context: Context,
        sourceUri: Uri,
    ): Result<CompressedImageResult> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val rawBytes = resolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Impossible de lire l'image sélectionnée."))

            val reportedSize = queryFileSize(context, sourceUri)
            val originalBytes = max(rawBytes.size.toLong(), reportedSize)

            // 1. Decode bounds only
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Format d'image non pris en charge."))
            }

            // 2. Compute sample size to stay close to MAX_LONG_EDGE_PX without exhausting memory
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_LONG_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@withContext Result.failure(IllegalStateException("Échec du décodage de l'image."))

            // 3. Apply EXIF orientation so rotated phone shots are upright for OCR
            val orientation = readExifOrientation(rawBytes)
            val oriented = rotateIfNeeded(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            // 4. Downscale long edge smoothly to MAX_LONG_EDGE_PX (preserves Arabic script clarity)
            val scaled = scaleDownIfNeeded(oriented, MAX_LONG_EDGE_PX)
            if (scaled !== oriented) oriented.recycle()

            // 5. Adaptive JPEG compression keeping OCR crisp and upload fast
            var bestBytes = ByteArray(0)
            var usedQuality = QUALITY_STEPS.first()
            for (q in QUALITY_STEPS) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                bestBytes = out.toByteArray()
                usedQuality = q
                if (bestBytes.size <= TARGET_MAX_BYTES) break
            }

            // 6. Save into app-private filesDir/receipts
            val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
            val destFile = File(receiptsDir, "rcpt_${UUID.randomUUID()}.jpg")
            FileOutputStream(destFile).use { fos ->
                fos.write(bestBytes)
                fos.flush()
            }

            Result.success(
                CompressedImageResult(
                    localFile = destFile,
                    bitmap = scaled,
                    originalBytes = originalBytes,
                    compressedBytes = bestBytes.size.toLong(),
                    width = scaled.width,
                    height = scaled.height,
                    qualityUsed = usedQuality,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) / 2 >= maxDim) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    private fun readExifOrientation(bytes: ByteArray): Int {
        return try {
            ByteArrayInputStream(bytes).use { stream ->
                val exif = ExifInterface(stream)
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
