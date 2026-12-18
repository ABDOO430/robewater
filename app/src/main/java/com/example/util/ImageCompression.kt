package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object ImageCompression {
    private const val MAX_DIMENSION_PX = 760
    private const val MAX_BASE64_LENGTH = 320_000

    suspend fun compressUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected image."))

                val maxSide = max(bounds.outWidth, bounds.outHeight)
                var sampleSize = 1
                while (maxSide / sampleSize > MAX_DIMENSION_PX * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalStateException("Failed to decode meter photo."))

                val scaled = scaleDownIfNeeded(decoded, MAX_DIMENSION_PX)
                if (scaled !== decoded) decoded.recycle()

                var quality = 72
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    bytes = out.toByteArray()
                    quality -= 10
                } while (Base64.encodeToString(bytes, Base64.NO_WRAP).length > MAX_BASE64_LENGTH && quality >= 25)

                scaled.recycle()
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (encoded.length > MAX_BASE64_LENGTH) {
                    Result.failure(IllegalStateException("Photo is still too large after compression. Please retake closer to the meter."))
                } else {
                    Result.success(encoded)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = max(width, height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}

object Formatters {
    private val dateTimeFormatter = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US)
    private val dateOnlyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val etbFormat = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    fun formatTimestamp(ts: Timestamp?): String {
        val target = ts ?: return "Just now"
        return dateTimeFormatter.format(target.toDate())
    }

    fun todayIso(): String = dateOnlyFormatter.format(java.util.Date())

    fun formatEtb(amount: Double): String = "${etbFormat.format(amount)} ETB"

    fun formatCubicMeters(m3: Double): String =
        String.format(Locale.US, "%.1f m³", m3)
}
