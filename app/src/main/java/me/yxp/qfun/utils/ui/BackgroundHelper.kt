package me.yxp.qfun.utils.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.edit
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.HostInfo
import java.io.File
import java.io.FileOutputStream

/**
 * Persists UI backdrop preference (default liquid-glass wallpaper, animated aurora, or custom photo)
 * across both the QQ host process and standalone QFun MainActivity process.
 */
object BackgroundHelper {
    private const val KEY_BG_MODE = "ui_background_mode"
    private const val HOST_BG_SUBDIR = "global/ui"
    private const val STANDALONE_BG_SUBDIR = "ui"
    private const val CUSTOM_BG_FILE_NAME = "custom_bg.jpg"
    private const val MAX_EDGE_PX = 1600
    private const val JPEG_QUALITY = 88

    const val MODE_WALLPAPER = 0
    const val MODE_AURORA = 1
    const val MODE_CUSTOM = 2

    @Volatile
    private var cachedKey: String? = null

    @Volatile
    private var cachedBitmap: Bitmap? = null

    private fun candidateFiles(context: Context?): List<File> {
        val result = mutableListOf<File>()
        if (HostInfo.isInHostProcess) {
            val base = HostInfo.moduleDataPath
            if (base.isNotBlank()) {
                result.add(File(File(base, HOST_BG_SUBDIR), CUSTOM_BG_FILE_NAME))
            }
        }
        context?.applicationContext?.filesDir?.let { dir ->
            val internal = File(File(dir, STANDALONE_BG_SUBDIR), CUSTOM_BG_FILE_NAME)
            if (result.none { it.absolutePath == internal.absolutePath }) {
                result.add(internal)
            }
        }
        return result
    }

    private fun resolveExistingCustomFile(context: Context?): File? {
        return candidateFiles(context).firstOrNull { it.exists() && it.length() > 0L }
    }

    fun getBackgroundMode(context: Context? = null): Int {
        val raw = UiPreferences.resolve(context)?.getInt(KEY_BG_MODE, MODE_WALLPAPER) ?: MODE_WALLPAPER
        return when (raw) {
            MODE_WALLPAPER, MODE_AURORA, MODE_CUSTOM -> raw
            else -> MODE_WALLPAPER
        }
    }

    fun setBackgroundMode(mode: Int, context: Context? = null) {
        val normalized = when (mode) {
            MODE_AURORA, MODE_CUSTOM -> mode
            else -> MODE_WALLPAPER
        }
        UiPreferences.resolve(context)?.edit { putInt(KEY_BG_MODE, normalized) }
    }

    fun hasCustomBackground(context: Context? = null): Boolean {
        return resolveExistingCustomFile(context) != null
    }

    fun getCachedCustomBitmap(context: Context? = null): Bitmap? {
        val file = resolveExistingCustomFile(context) ?: return null
        val key = "${file.absolutePath}:${file.lastModified()}:${file.length()}"
        return if (cachedKey == key) cachedBitmap else null
    }

    fun loadCustomBackgroundBitmap(context: Context? = null): Bitmap? {
        val file = resolveExistingCustomFile(context) ?: run {
            clearCache()
            return null
        }
        val key = "${file.absolutePath}:${file.lastModified()}:${file.length()}"
        cachedBitmap?.let { existing ->
            if (cachedKey == key && !existing.isRecycled) return existing
        }

        val decoded = runCatching { decodeSampledFile(file) }.getOrNull()
        if (decoded != null) {
            cachedKey = key
            cachedBitmap = decoded
        }
        return decoded
    }

    fun saveCustomBackgroundFromFd(
        context: Context,
        pfd: ParcelFileDescriptor?,
        fallbackUri: Uri
    ): Result<Bitmap> {
        val targets = candidateFiles(context)
        if (targets.isEmpty()) {
            pfd?.let {
                try {
                    it.close()
                } catch (_: Throwable) {
                }
            }
            return Result.failure(IllegalStateException("无可用存储目录"))
        }

        val rawTemp = File(context.cacheDir, "qfun_custom_bg_raw_${System.currentTimeMillis()}.tmp")
        return try {
            val input = if (pfd != null) {
                ParcelFileDescriptor.AutoCloseInputStream(pfd)
            } else {
                context.contentResolver.openInputStream(fallbackUri)
            } ?: throw IllegalStateException("无法读取所选图片")

            var copiedBytes = 0L
            input.use { src ->
                FileOutputStream(rawTemp).use { dst ->
                    copiedBytes = src.copyTo(dst)
                }
            }
            if (copiedBytes <= 0L || !rawTemp.exists() || rawTemp.length() <= 0L) {
                throw IllegalStateException("所选图片内容为空")
            }

            val decoded = decodeRawImageFile(rawTemp)
                ?: throw IllegalStateException("不支持的图片格式")
            val finalBitmap = scaleDownIfNeeded(decoded)

            var savedFile: File? = null
            var lastWriteError: Throwable? = null
            for (target in targets) {
                try {
                    target.parentFile?.let { parent ->
                        if (!parent.exists()) parent.mkdirs()
                    }
                    val tempFile = File(target.parentFile, "$CUSTOM_BG_FILE_NAME.tmp")
                    FileOutputStream(tempFile).use { out ->
                        if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                            throw IllegalStateException("图片压缩失败")
                        }
                    }
                    if (target.exists()) target.delete()
                    if (!tempFile.renameTo(target)) {
                        tempFile.copyTo(target, overwrite = true)
                        tempFile.delete()
                    }
                    if (target.exists() && target.length() > 0L) {
                        savedFile = target
                        break
                    }
                } catch (e: Throwable) {
                    lastWriteError = e
                }
            }

            val finalTarget = savedFile
                ?: throw (lastWriteError ?: IllegalStateException("保存背景图片失败"))

            cachedKey = "${finalTarget.absolutePath}:${finalTarget.lastModified()}:${finalTarget.length()}"
            cachedBitmap = finalBitmap
            setBackgroundMode(MODE_CUSTOM, context)
            Result.success(finalBitmap)
        } catch (e: Throwable) {
            try {
                LogUtils.e("BackgroundHelper", e)
            } catch (_: Throwable) {
            }
            Result.failure(e)
        } finally {
            try {
                if (rawTemp.exists()) rawTemp.delete()
            } catch (_: Throwable) {
            }
        }
    }

    private fun clearCache() {
        cachedKey = null
        cachedBitmap = null
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sampleSize = 1
        while (width / sampleSize > maxEdge * 2 || height / sampleSize > maxEdge * 2) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= MAX_EDGE_PX) return bitmap
        val scale = MAX_EDGE_PX.toFloat() / maxDim.toFloat()
        val newW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun decodeRawImageFile(file: File): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val maxDim = maxOf(w, h)
                    if (maxDim > MAX_EDGE_PX) {
                        val scale = MAX_EDGE_PX.toFloat() / maxDim.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return decodeSampledFile(file)
    }

    private fun decodeSampledFile(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)?.let(::scaleDownIfNeeded)
    }
}
