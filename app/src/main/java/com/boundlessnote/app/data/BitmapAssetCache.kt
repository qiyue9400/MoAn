package com.boundlessnote.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.boundlessnote.app.kaogong.KaogongPdfPageProvider
import java.io.File
import java.util.Collections
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/**
 * Memory-bounded LRU cache for imported image bitmaps and on-demand bundled Kaogong PDF pages.
 *
 * For `kaogong_pdf://` virtual paths:
 * - [getBitmap] returns immediately from cache, or triggers async off-UI rendering and notifies
 *   listeners once ready so canvas scrolling stays smooth at 60/120Hz.
 * - [getBitmapSync] renders synchronously (used by background thumbnail / PNG / PDF exporters).
 */
class BitmapAssetCache(
    private val repository: NoteRepository,
    private val pdfPageProvider: KaogongPdfPageProvider? = null
) {

    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 6L).toInt().coerceIn(24 * 1024, 144 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val pdfExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "kaogong-pdf-render").apply { isDaemon = true }
    }
    private val inFlightKeys = Collections.synchronizedSet(HashSet<String>())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun addOnAssetLoadedListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeOnAssetLoadedListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun getBitmap(noteId: String, assetPath: String): Bitmap? {
        if (KaogongPdfPageProvider.isKaogongPdfUri(assetPath)) {
            val cacheKey = "pdf::$assetPath"
            cache.get(cacheKey)?.let { if (!it.isRecycled) return it }
            scheduleAsyncPdfRender(cacheKey, assetPath)
            return null
        }

        val cacheKey = "$noteId::$assetPath"
        cache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        val file = runCatching { repository.resolveAssetFile(noteId, assetPath) }.getOrNull() ?: return null
        if (!file.exists()) return null

        val decoded = decodeSampled(file, maxDim = 2048) ?: return null
        cache.put(cacheKey, decoded)
        return decoded
    }

    fun getBitmapSync(noteId: String, assetPath: String, pdfTargetWidthPx: Int = 1588): Bitmap? {
        if (KaogongPdfPageProvider.isKaogongPdfUri(assetPath)) {
            val cacheKey = "pdf::$assetPath"
            cache.get(cacheKey)?.let { if (!it.isRecycled) return it }
            val rendered = pdfPageProvider?.renderPage(assetPath, targetWidthPx = pdfTargetWidthPx) ?: return null
            cache.put(cacheKey, rendered)
            return rendered
        }
        return getBitmap(noteId, assetPath)
    }

    fun prefetchPdfPages(assetPaths: List<String>) {
        if (pdfPageProvider == null) return
        for (assetPath in assetPaths) {
            if (!KaogongPdfPageProvider.isKaogongPdfUri(assetPath)) continue
            val cacheKey = "pdf::$assetPath"
            val existing = cache.get(cacheKey)
            if (existing != null && !existing.isRecycled) continue
            scheduleAsyncPdfRender(cacheKey, assetPath)
        }
    }

    fun evictAll() {
        cache.evictAll()
    }

    fun release() {
        listeners.clear()
        pdfExecutor.shutdownNow()
        pdfPageProvider?.closeAll()
        cache.evictAll()
    }

    private fun scheduleAsyncPdfRender(cacheKey: String, assetPath: String) {
        val provider = pdfPageProvider ?: return
        if (!inFlightKeys.add(cacheKey)) return
        runCatching {
            pdfExecutor.execute {
                try {
                    val already = cache.get(cacheKey)
                    if (already == null || already.isRecycled) {
                        val rendered = provider.renderPage(assetPath)
                        if (rendered != null) {
                            cache.put(cacheKey, rendered)
                            listeners.forEach { cb -> runCatching { cb() } }
                        }
                    }
                } finally {
                    inFlightKeys.remove(cacheKey)
                }
            }
        }.onFailure {
            inFlightKeys.remove(cacheKey)
        }
    }

    private fun decodeSampled(file: File, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val w = opts.outWidth
        val h = opts.outHeight
        if (w <= 0 || h <= 0) return null

        var sample = 1
        while (w / sample > maxDim || h / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }
}
