package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Per-device shop preferences stored in SharedPreferences.
 *
 * - Stores which salesman ("Arshad", "Hamed", "Amjed", "Ahmed") is operating THIS phone
 *   so multiple phones signed into the same shared shop Google account attribute every entry
 *   to the right staff member.
 * - Caches the latest saved shop logo & crop configuration locally so the opening splash screen
 *   and auth screen display the exact adjusted shop logo at 0ms on app launch.
 */
class LocalShopPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _activeSalesman = MutableStateFlow(loadSalesman())
    val activeSalesman: StateFlow<String> = _activeSalesman.asStateFlow()

    private val _cachedSettings = MutableStateFlow(loadCachedSettings())
    val cachedSettings: StateFlow<ShopSettings> = _cachedSettings.asStateFlow()

    private val _dismissedUpdateKey = MutableStateFlow(
        prefs.getString(KEY_DISMISSED_UPDATE, "").orEmpty()
    )
    val dismissedUpdateKey: StateFlow<String> = _dismissedUpdateKey.asStateFlow()

    private fun loadSalesman(): String {
        val saved = prefs.getString(KEY_ACTIVE_SALESMAN, "").orEmpty().trim()
        return if (saved in StaffMembers.ALL) saved else ""
    }

    private fun loadCachedSettings(): ShopSettings {
        val displayName = prefs.getString(KEY_DISPLAY_NAME, BrandDefaults.SHOP_DISPLAY_NAME)
            ?.takeIf { it.isNotBlank() } ?: BrandDefaults.SHOP_DISPLAY_NAME
        val logoShape = prefs.getString(KEY_LOGO_SHAPE, "circle")
            ?.takeIf { it == "circle" || it == "square" } ?: "circle"
        val logoZoom = prefs.getFloat(KEY_LOGO_ZOOM, 1.0f).toDouble().coerceIn(0.8, 2.2)
        val logoPanX = prefs.getFloat(KEY_LOGO_PAN_X, 0f).toDouble().coerceIn(-30.0, 30.0)
        val logoPanY = prefs.getFloat(KEY_LOGO_PAN_Y, 0f).toDouble().coerceIn(-30.0, 30.0)
        val logoBase64 = prefs.getString(KEY_LOGO_BASE64, "").orEmpty()
        return ShopSettings(
            displayName = displayName,
            logoShape = logoShape,
            logoZoom = logoZoom,
            logoPanX = logoPanX,
            logoPanY = logoPanY,
            logoBase64 = logoBase64
        )
    }

    fun setActiveSalesman(name: String) {
        val normalized = name.trim()
        if (normalized !in StaffMembers.ALL) return
        prefs.edit().putString(KEY_ACTIVE_SALESMAN, normalized).apply()
        _activeSalesman.value = normalized
    }

    fun cacheBranding(settings: ShopSettings) {
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, settings.displayName.ifBlank { BrandDefaults.SHOP_DISPLAY_NAME })
            .putString(KEY_LOGO_SHAPE, if (settings.logoShape == "square") "square" else "circle")
            .putFloat(KEY_LOGO_ZOOM, settings.logoZoom.toFloat().coerceIn(0.8f, 2.2f))
            .putFloat(KEY_LOGO_PAN_X, settings.logoPanX.toFloat().coerceIn(-30f, 30f))
            .putFloat(KEY_LOGO_PAN_Y, settings.logoPanY.toFloat().coerceIn(-30f, 30f))
            .putString(KEY_LOGO_BASE64, settings.logoBase64)
            .apply()
        _cachedSettings.value = settings
    }

    fun dismissUpdateBanner(fingerprint: String) {
        val clean = fingerprint.trim()
        prefs.edit().putString(KEY_DISMISSED_UPDATE, clean).apply()
        _dismissedUpdateKey.value = clean
    }

    fun clearDismissedUpdateBanner() {
        prefs.edit().remove(KEY_DISMISSED_UPDATE).apply()
        _dismissedUpdateKey.value = ""
    }

    companion object {
        private const val PREFS_NAME = "everyday_book_agency_local_prefs"
        private const val KEY_ACTIVE_SALESMAN = "active_salesman"
        private const val KEY_DISPLAY_NAME = "cached_display_name"
        private const val KEY_LOGO_SHAPE = "cached_logo_shape"
        private const val KEY_LOGO_ZOOM = "cached_logo_zoom"
        private const val KEY_LOGO_PAN_X = "cached_logo_pan_x"
        private const val KEY_LOGO_PAN_Y = "cached_logo_pan_y"
        private const val KEY_LOGO_BASE64 = "cached_logo_base64"
        private const val KEY_DISMISSED_UPDATE = "dismissed_update_key"
    }
}

object LogoImageCodec {
    private const val TAG = "LogoImageCodec"
    private const val MAX_DIM_PX = 320
    private const val MAX_BASE64_LENGTH = 140_000

    /**
     * Decodes an image Uri chosen via the zero-permission Android Photo Picker or GetContent,
     * downscales it to a crisp square-bounded bitmap, and compresses it to a compact
     * Base64 string suitable for syncing via Firestore and caching locally.
     */
    suspend fun encodeUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val decoded = decodeBitmapFromUri(context, uri)
                    ?: error("Unable to open selected image. Try picking a PNG or JPG photo.")

                val scale = min(
                    1f,
                    MAX_DIM_PX.toFloat() / max(decoded.width, decoded.height).toFloat()
                )
                val targetW = max(1, (decoded.width * scale).roundToInt())
                val targetH = max(1, (decoded.height * scale).roundToInt())
                val resized = if (targetW != decoded.width || targetH != decoded.height) {
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                try {
                    // Try PNG first to preserve transparent backgrounds for crisp logos
                    val pngStream = ByteArrayOutputStream()
                    resized.compress(Bitmap.CompressFormat.PNG, 100, pngStream)
                    val pngBase64 = Base64.encodeToString(pngStream.toByteArray(), Base64.NO_WRAP)
                    if (pngBase64.length <= MAX_BASE64_LENGTH) {
                        return@runCatching pngBase64
                    }

                    // Fall back to progressively compressed JPEG on a white canvas (so alpha doesn't turn black)
                    val opaqueBitmap = flattenToWhiteBackground(resized)
                    try {
                        var quality = 88
                        var jpegBase64 = ""
                        while (quality >= 35) {
                            val jpegStream = ByteArrayOutputStream()
                            opaqueBitmap.compress(Bitmap.CompressFormat.JPEG, quality, jpegStream)
                            jpegBase64 = Base64.encodeToString(jpegStream.toByteArray(), Base64.NO_WRAP)
                            if (jpegBase64.length <= MAX_BASE64_LENGTH) {
                                return@runCatching jpegBase64
                            }
                            quality -= 12
                        }

                        // Last-resort slightly smaller JPEG if still above limit
                        val smallerW = max(1, (opaqueBitmap.width * 0.7f).roundToInt())
                        val smallerH = max(1, (opaqueBitmap.height * 0.7f).roundToInt())
                        val smaller = Bitmap.createScaledBitmap(opaqueBitmap, smallerW, smallerH, true)
                        try {
                            val smallStream = ByteArrayOutputStream()
                            smaller.compress(Bitmap.CompressFormat.JPEG, 70, smallStream)
                            val smallBase64 = Base64.encodeToString(smallStream.toByteArray(), Base64.NO_WRAP)
                            require(smallBase64.length <= MAX_BASE64_LENGTH) {
                                "Image is too large. Please pick a smaller logo image."
                            }
                            smallBase64
                        } finally {
                            if (smaller !== opaqueBitmap) smaller.recycle()
                        }
                    } finally {
                        if (opaqueBitmap !== resized) opaqueBitmap.recycle()
                    }
                } finally {
                    if (!resized.isRecycled) resized.recycle()
                }
            }
        }

    private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver

        // 1) Primary path on Android 9+ (API 28+): ImageDecoder handles HEIC/WebP/PNG/JPEG + EXIF rotation in 1 pass
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(resolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > 0 && h > 0) {
                        val scale = min(1f, (MAX_DIM_PX * 2).toFloat() / max(w, h).toFloat())
                        if (scale < 1f) {
                            decoder.setTargetSize(
                                max(1, (w * scale).roundToInt()),
                                max(1, (h * scale).roundToInt())
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "ImageDecoder failed for $uri, falling back to single-pass stream decode", e)
            }
        }

        // 2) Fallback: read bytes ONCE (never double-opening content:// streams on MIUI/OEM pickers)
        val bytes = readUriBytesOnce(context, uri) ?: return null
        if (bytes.isEmpty()) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val rawWidth = boundsOpts.outWidth
        val rawHeight = boundsOpts.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null

        var sampleSize = 1
        while (max(rawWidth / sampleSize, rawHeight / sampleSize) > MAX_DIM_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun readUriBytesOnce(context: Context, uri: Uri): ByteArray? {
        val resolver = context.contentResolver
        try {
            resolver.openInputStream(uri)?.use { stream ->
                return stream.readBytes()
            }
        } catch (e: Exception) {
            Log.w(TAG, "openInputStream failed for $uri", e)
        }

        try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.createInputStream().use { stream ->
                    return stream.readBytes()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "openAssetFileDescriptor failed for $uri", e)
        }

        try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { stream ->
                    return stream.readBytes()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "openFileDescriptor failed for $uri", e)
        }

        return null
    }

    private fun flattenToWhiteBackground(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return output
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
