package com.example.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Hardware-backed PDF rendering engine optimized for the Boox Palma 2 Pro's narrow 6.13" E-Ink screen.
 * Includes LRU page bitmap caching, white-margin auto-crop scanning, and first-page cover thumbnail extraction.
 */
class PdfDocumentSession private constructor(
    private val fileDescriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) : AutoCloseable {

    val pageCount: Int get() = renderer.pageCount

    private val renderMutex = Mutex()
    private val pageCache = object : LruCache<String, Bitmap>(6) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        autoCropMargins: Boolean
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (pageIndex !in 0 until pageCount) return@withContext null
        val safeWidth = targetWidthPx.coerceIn(540, 1800)
        val cacheKey = "${pageIndex}_${safeWidth}_$autoCropMargins"
        pageCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        renderMutex.withLock {
            pageCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }
            runCatching {
                renderer.openPage(pageIndex).use { page ->
                    val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val renderW = safeWidth
                    val renderH = (renderW * aspect).toInt().coerceIn(300, 3200)

                    val bitmap = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val finalBitmap = if (autoCropMargins) {
                        cropWhiteMargins(bitmap)
                    } else {
                        bitmap
                    }
                    pageCache.put(cacheKey, finalBitmap)
                    finalBitmap
                }
            }.getOrNull()
        }
    }

    /**
     * Scans rendered PDF page pixels along a coarse stride to locate ink bounds and trims
     * excessive blank white margins — hugely improving readability on narrow Palma screens.
     */
    private fun cropWhiteMargins(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val stride = 4
        val threshold = 242 // Near-white luminance threshold
        val pixels = IntArray(w)

        var top = 0
        var bottom = h - 1
        var left = w - 1
        var right = 0
        var foundInk = false

        for (y in 0 until h step stride) {
            src.getPixels(pixels, 0, w, 0, y, w, 1)
            var rowHasInk = false
            for (x in 0 until w step stride) {
                val c = pixels[x]
                val lum = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                if (lum < threshold) {
                    rowHasInk = true
                    if (x < left) left = x
                    if (x > right) right = x
                }
            }
            if (rowHasInk) {
                if (!foundInk) {
                    top = y
                    foundInk = true
                }
                bottom = y
            }
        }

        if (!foundInk || right <= left || bottom <= top) return src

        val padX = (w * 0.025f).toInt().coerceAtLeast(8)
        val padY = (h * 0.02f).toInt().coerceAtLeast(8)
        val cropRect = Rect(
            (left - padX).coerceAtLeast(0),
            (top - padY).coerceAtLeast(0),
            (right + padX).coerceAtMost(w),
            (bottom + padY).coerceAtMost(h)
        )

        val cropW = cropRect.width()
        val cropH = cropRect.height()
        // Only apply crop if it trims at least 6% of width or height
        if (cropW > w * 0.94 && cropH > h * 0.94) return src
        if (cropW < 100 || cropH < 100) return src

        val cropped = Bitmap.createBitmap(src, cropRect.left, cropRect.top, cropW, cropH)
        if (cropped !== src) src.recycle()
        return cropped
    }

    override fun close() {
        runCatching {
            pageCache.evictAll()
            renderer.close()
            fileDescriptor.close()
        }
    }

    companion object {
        suspend fun open(file: File): PdfDocumentSession? = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                PdfDocumentSession(pfd, renderer)
            }.getOrNull()
        }

        suspend fun extractCoverAndPageCount(context: Context, pdfFile: File): Pair<String?, Int> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        var coverPath: String? = null
                        if (count > 0) {
                            renderer.openPage(0).use { page ->
                                val thumbW = 360
                                val thumbH = ((page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)) * thumbW)
                                    .toInt().coerceIn(360, 640)
                                val bmp = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
                                val coverFile = File(coversDir, "${pdfFile.nameWithoutExtension}_pdf_cover.jpg")
                                FileOutputStream(coverFile).use { out ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
                                }
                                bmp.recycle()
                                coverPath = coverFile.absolutePath
                            }
                        }
                        pfd.close()
                        coverPath to count
                    }
                }.getOrDefault(null to 1)
            }
    }
}
