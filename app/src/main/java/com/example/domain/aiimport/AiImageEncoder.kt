package com.example.domain.aiimport

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class EncodedAiImage(
    val base64: String,
    val mimeType: String,
    val thumbnail: Bitmap,
    val width: Int,
    val height: Int,
    val sizeKb: Int
)

sealed interface AiImageEncodeResult {
    data class Success(val image: EncodedAiImage) : AiImageEncodeResult
    data object Unreadable : AiImageEncodeResult
    data object TooLarge : AiImageEncodeResult
}

/**
 * Safely decodes, EXIF-rotates, resizes (max 1440 px), and JPEG-compresses
 * a user-selected gallery or camera image off the main thread without
 * extra Gradle dependencies.
 */
object AiImageEncoder {
    private const val MAX_DIMENSION_PX = 1440
    private const val THUMB_MAX_PX = 240
    private const val INITIAL_JPEG_QUALITY = 80
    private const val FALLBACK_JPEG_QUALITY = 65
    private const val SOFT_MAX_BYTES = 1_800_000
    private const val HARD_MAX_BYTES = 2_500_000
    private const val CAMERA_CACHE_DIR = "ai_camera"

    suspend fun encodeUri(context: Context, uri: Uri): AiImageEncodeResult = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        try {
            // 1. Read image bounds only
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext AiImageEncodeResult.Unreadable

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext AiImageEncodeResult.Unreadable
            }

            // 2. Read EXIF orientation safely (API 24+ supports InputStream directly)
            val orientation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    resolver.openInputStream(uri)?.use { stream ->
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } else {
                ExifInterface.ORIENTATION_NORMAL
            }

            // 3. Decode subsampled bitmap to avoid OOM on high-resolution photos
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext AiImageEncodeResult.Unreadable

            // 4. Apply EXIF rotation/flip if needed
            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            // 5. Scale longest side down to max 1440 px
            val scaled = scaleDownIfNeeded(oriented, MAX_DIMENSION_PX)
            if (scaled !== oriented) oriented.recycle()

            // 6. Compress JPEG (80 -> 65 if > 1.8 MB; reject if > 2.5 MB)
            var jpegBytes = compressJpeg(scaled, INITIAL_JPEG_QUALITY)
            if (jpegBytes.size > SOFT_MAX_BYTES) {
                jpegBytes = compressJpeg(scaled, FALLBACK_JPEG_QUALITY)
            }
            if (jpegBytes.size > HARD_MAX_BYTES) {
                scaled.recycle()
                return@withContext AiImageEncodeResult.TooLarge
            }

            val finalWidth = scaled.width
            val finalHeight = scaled.height
            val thumbnail = createThumbnailCopy(scaled, THUMB_MAX_PX)
            scaled.recycle()

            val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            val sizeKb = ((jpegBytes.size + 1023) / 1024).coerceAtLeast(1)

            AiImageEncodeResult.Success(
                EncodedAiImage(
                    base64 = base64,
                    mimeType = "image/jpeg",
                    thumbnail = thumbnail,
                    width = finalWidth,
                    height = finalHeight,
                    sizeKb = sizeKb
                )
            )
        } catch (_: OutOfMemoryError) {
            AiImageEncodeResult.TooLarge
        } catch (_: Exception) {
            AiImageEncodeResult.Unreadable
        }
    }

    /**
     * Scales and JPEG-compresses an in-memory Bitmap (e.g. a PdfRenderer page)
     * off the main thread using the exact same size/quality caps as [encodeUri].
     */
    suspend fun encodeBitmap(source: Bitmap, recycleSource: Boolean = true): AiImageEncodeResult =
        withContext(Dispatchers.IO) {
            try {
                if (source.isRecycled || source.width <= 0 || source.height <= 0) {
                    return@withContext AiImageEncodeResult.Unreadable
                }
                val scaled = scaleDownIfNeeded(source, MAX_DIMENSION_PX)
                if (recycleSource && scaled !== source) {
                    source.recycle()
                }
                var jpegBytes = compressJpeg(scaled, INITIAL_JPEG_QUALITY)
                if (jpegBytes.size > SOFT_MAX_BYTES) {
                    jpegBytes = compressJpeg(scaled, FALLBACK_JPEG_QUALITY)
                }
                if (jpegBytes.size > HARD_MAX_BYTES) {
                    if (recycleSource || scaled !== source) scaled.recycle()
                    return@withContext AiImageEncodeResult.TooLarge
                }
                val finalWidth = scaled.width
                val finalHeight = scaled.height
                val thumbnail = createThumbnailCopy(scaled, THUMB_MAX_PX)
                if (recycleSource || scaled !== source) {
                    scaled.recycle()
                }
                val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                val sizeKb = ((jpegBytes.size + 1023) / 1024).coerceAtLeast(1)
                AiImageEncodeResult.Success(
                    EncodedAiImage(
                        base64 = base64,
                        mimeType = "image/jpeg",
                        thumbnail = thumbnail,
                        width = finalWidth,
                        height = finalHeight,
                        sizeKb = sizeKb
                    )
                )
            } catch (_: OutOfMemoryError) {
                AiImageEncodeResult.TooLarge
            } catch (_: Exception) {
                AiImageEncodeResult.Unreadable
            }
        }

    fun createCameraCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
        return File(dir, "capture_${System.currentTimeMillis()}.jpg")
    }

    fun deleteFileQuietly(file: File?) {
        runCatching {
            if (file != null && file.exists()) {
                file.delete()
            }
        }
    }

    fun cleanupCameraCaptures(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, CAMERA_CACHE_DIR)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
    }

    private fun computeSampleSize(width: Int, height: Int, targetMaxPx: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= targetMaxPx) {
            sample *= 2
            longest /= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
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
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun createThumbnailCopy(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) {
            return bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}
