package com.boundlessnote.app.kaogong

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Thread-safe, on-demand Android PdfRenderer pool for bundled Kaogong PDF assets.
 *
 * Asset URI format: `kaogong_pdf://<assetRelativePath>#page=<0-based-pageIndex>`
 * Copies each opened PDF into cacheDir/kaogong_pdfs/ lazily (~15ms) and keeps up to
 * MAX_OPEN_RENDERERS PdfRenderer handles alive so scrolling through a 30-page exam is fast.
 */
class KaogongPdfPageProvider(private val context: Context) {

    private data class RendererHolder(
        val assetPath: String,
        val pfd: ParcelFileDescriptor,
        val renderer: PdfRenderer,
        var lastUsedNs: Long
    ) {
        fun closeQuietly() {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    private val lock = Any()
    private val cacheRoot = File(context.cacheDir, "kaogong_pdfs").apply { mkdirs() }
    private val openRenderers = LinkedHashMap<String, RendererHolder>(4, 0.75f, true)

    companion object {
        private const val MAX_OPEN_RENDERERS = 3
        private const val DEFAULT_RENDER_WIDTH_PX = 1588 // 2x A4 794 world units -> sharp Chinese text

        fun isKaogongPdfUri(assetPath: String): Boolean = assetPath.startsWith(KAOGONG_PDF_URI_PREFIX)

        fun parseUri(assetPath: String): Pair<String, Int>? {
            if (!isKaogongPdfUri(assetPath)) return null
            val rest = assetPath.removePrefix(KAOGONG_PDF_URI_PREFIX)
            val hashIdx = rest.lastIndexOf("#page=")
            if (hashIdx <= 0) return null
            val pdfAsset = rest.substring(0, hashIdx)
            val pageIdx = rest.substring(hashIdx + "#page=".length).toIntOrNull() ?: return null
            return pdfAsset to pageIdx
        }
    }

    fun renderPage(
        uriString: String,
        targetWidthPx: Int = DEFAULT_RENDER_WIDTH_PX
    ): Bitmap? {
        val (pdfAssetPath, pageIndex) = parseUri(uriString) ?: return null
        return renderPage(pdfAssetPath, pageIndex, targetWidthPx)
    }

    fun renderPage(
        pdfAssetPath: String,
        pageIndex: Int,
        targetWidthPx: Int = DEFAULT_RENDER_WIDTH_PX
    ): Bitmap? = synchronized(lock) {
        val holder = getOrOpenRendererLocked(pdfAssetPath) ?: return null
        if (pageIndex < 0 || pageIndex >= holder.renderer.pageCount) return null
        return runCatching {
            holder.renderer.openPage(pageIndex).use { page ->
                val aspect = page.height.toFloat() / max(1, page.width).toFloat()
                val bmpW = targetWidthPx.coerceIn(600, 2200)
                val bmpH = (bmpW * aspect).toInt().coerceIn(600, 3200)
                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }.getOrNull()
    }

    fun getPageCount(pdfAssetPath: String): Int = synchronized(lock) {
        getOrOpenRendererLocked(pdfAssetPath)?.renderer?.pageCount ?: 0
    }

    fun closeAll() = synchronized(lock) {
        openRenderers.values.forEach { it.closeQuietly() }
        openRenderers.clear()
    }

    private fun getOrOpenRendererLocked(pdfAssetPath: String): RendererHolder? {
        openRenderers[pdfAssetPath]?.let {
            it.lastUsedNs = System.nanoTime()
            return it
        }
        val cachedFile = ensureExtractedLocked(pdfAssetPath) ?: return null
        return runCatching {
            val pfd = ParcelFileDescriptor.open(cachedFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            if (openRenderers.size >= MAX_OPEN_RENDERERS) {
                val eldestKey = openRenderers.keys.firstOrNull()
                if (eldestKey != null) {
                    openRenderers.remove(eldestKey)?.closeQuietly()
                }
            }
            RendererHolder(pdfAssetPath, pfd, renderer, System.nanoTime()).also {
                openRenderers[pdfAssetPath] = it
            }
        }.getOrNull()
    }

    private fun ensureExtractedLocked(pdfAssetPath: String): File? {
        val safeName = pdfAssetPath.replace("/", "_").replace("\\", "_")
        val dest = File(cacheRoot, safeName)
        if (dest.exists() && dest.length() > 1024L) {
            return dest
        }
        cacheRoot.mkdirs()
        val tmp = File(cacheRoot, "$safeName.tmp")
        return runCatching {
            context.assets.open(pdfAssetPath).use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            dest
        }.onFailure {
            tmp.delete()
        }.getOrNull()
    }
}
