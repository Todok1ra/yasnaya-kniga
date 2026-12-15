package ru.yasnayakniga.reader.ui.screens.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.yasnayakniga.reader.data.preferences.EyeComfortStyle
import java.io.File

class PdfDocumentHolder(file: File) {
    private val mutex = Mutex()
    private val fileDescriptor: ParcelFileDescriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer: PdfRenderer = PdfRenderer(fileDescriptor)

    val pageCount: Int
        get() = renderer.pageCount

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null
            renderer.openPage(pageIndex).use { page ->
                val width = targetWidthPx.coerceIn(600, 2200)
                val height = ((page.height.toFloat() / page.width.toFloat()) * width)
                    .toInt()
                    .coerceAtLeast(100)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(AndroidColor.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { fileDescriptor.close() }
    }
}

fun pdfColorFilterFor(style: EyeComfortStyle): ColorFilter? = when (style) {
    EyeComfortStyle.WARM_PAPER -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.97f, 0f, 0f, 0f, 0f,
                0f, 0.94f, 0f, 0f, 0f,
                0f, 0f, 0.87f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    EyeComfortStyle.EYE_GUARD -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0f, 0f, 0f, 0f,
                0f, 0.89f, 0f, 0f, 0f,
                0f, 0f, 0.74f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    EyeComfortStyle.NIGHT_CALM -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.88f, 0f, 0f, 0f, 235f,
                0f, -0.86f, 0f, 0f, 228f,
                0f, 0f, -0.82f, 0f, 214f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    EyeComfortStyle.CLEAR_DAY,
    EyeComfortStyle.HIGH_CONTRAST -> null
}
