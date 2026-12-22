package com.retroemulator.launcher.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import com.retroemulator.launcher.R
import java.io.File
import java.util.concurrent.Executors

/**
 * Memory-conscious cover loader tuned for 1 GB RAM TV Boxes (~390 MB free).
 * - Strictly caps bitmap cache at 6 MB
 * - Downsamples large covers to max 480x480
 * - Uses RGB_565 (half the RAM of ARGB_8888)
 * - Evicts all cached covers as soon as a game launches
 */
class CoverLoader {

    companion object {
        private const val MAX_CACHE_KB = 6 * 1024 // 6 MB hard cap
        private const val MAX_DIMENSION_PX = 480
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun load(imageView: ImageView, coverFile: File?) {
        if (coverFile == null || !coverFile.exists()) {
            imageView.tag = null
            imageView.setImageResource(R.drawable.ic_gamepad_placeholder)
            return
        }

        val key = coverFile.absolutePath
        imageView.tag = key

        val cached = cache.get(key)
        if (cached != null && !cached.isRecycled) {
            imageView.setImageBitmap(cached)
            return
        }

        imageView.setImageResource(R.drawable.ic_gamepad_placeholder)
        executor.execute {
            val decoded = decodeSampledBitmap(coverFile) ?: return@execute
            cache.put(key, decoded)
            mainHandler.post {
                if (imageView.tag == key) {
                    imageView.setImageBitmap(decoded)
                }
            }
        }
    }

    fun clearMemory() {
        cache.evictAll()
    }

    fun shutdown() {
        clearMemory()
        executor.shutdownNow()
    }

    private fun decodeSampledBitmap(file: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (
                (bounds.outWidth / sampleSize) > MAX_DIMENSION_PX ||
                (bounds.outHeight / sampleSize) > MAX_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        } catch (_: OutOfMemoryError) {
            cache.evictAll()
            null
        } catch (_: Exception) {
            null
        }
    }
}
