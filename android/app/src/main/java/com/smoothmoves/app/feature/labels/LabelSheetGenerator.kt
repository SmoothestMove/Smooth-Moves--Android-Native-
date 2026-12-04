package com.smoothmoves.app.feature.labels

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.domain.rules.LabelPagePlan
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import com.smoothmoves.app.domain.rules.PaperSize
import com.smoothmoves.app.ui.components.QrCodeEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

data class GeneratedLabelSheet(
    val shareUriString: String,
    val pageCount: Int,
    val labelCount: Int,
)

fun interface LabelPdfExporter {
    suspend fun generateAndExport(
        shortCodes: List<String>,
        locale: Locale,
    ): Result<GeneratedLabelSheet>
}

object LabelSheetGenerator {
    private const val QR_BITMAP_PX = 360

    fun generatePdfBytes(
        shortCodes: List<String>,
        paperSize: PaperSize = PaperSize.LETTER,
    ): ByteArray {
        val pages = LabelSheetLayout.planPages(shortCodes.size, paperSize)
        val document = PdfDocument()

        val borderPaint = Paint().apply {
            style = Paint.Style.STROKE
            color = AndroidColor.DKGRAY
            strokeWidth = 0.75f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        val qrPaint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 14f
        }

        try {
            pages.forEach { pagePlan ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    paperSize.widthPoints,
                    paperSize.heightPoints,
                    pagePlan.pageIndex + 1,
                ).create()
                val page = document.startPage(pageInfo)
                renderPageToCanvas(
                    canvas = page.canvas,
                    pagePlan = pagePlan,
                    shortCodes = shortCodes,
                    borderPaint = borderPaint,
                    qrPaint = qrPaint,
                    textPaint = textPaint,
                )
                document.finishPage(page)
            }

            val output = ByteArrayOutputStream()
            document.writeTo(output)
            return output.toByteArray()
        } finally {
            document.close()
        }
    }

    fun renderPageToCanvas(
        canvas: Canvas,
        pagePlan: LabelPagePlan,
        shortCodes: List<String>,
        borderPaint: Paint = Paint().apply {
            style = Paint.Style.STROKE
            color = AndroidColor.DKGRAY
            strokeWidth = 0.75f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        },
        qrPaint: Paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        },
        textPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 14f
        },
    ) {
        canvas.drawColor(AndroidColor.WHITE)
        pagePlan.cells.forEach { cell ->
            val code = shortCodes[cell.labelIndex]
            val payload = QrPayload.format(code)
            val formattedCode = Codes.formatShortCode(code)

            val cellRect = RectF(cell.leftPt, cell.topPt, cell.rightPt, cell.bottomPt)
            canvas.drawRect(cellRect, borderPaint)

            val qrBitmap = QrCodeEncoder.encodePayloadBitmap(payload, QR_BITMAP_PX)
            val qrDest = RectF(
                cell.qrLeftPt,
                cell.qrTopPt,
                cell.qrLeftPt + cell.qrSizePt,
                cell.qrTopPt + cell.qrSizePt,
            )
            canvas.drawBitmap(qrBitmap, null, qrDest, qrPaint)

            val centerX = (cell.leftPt + cell.rightPt) / 2f
            canvas.drawText(formattedCode, centerX, cell.codeBaselineY, textPaint)
        }
    }
}

class AndroidLabelPdfExporter(
    private val appContext: Context,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : LabelPdfExporter {

    override suspend fun generateAndExport(
        shortCodes: List<String>,
        locale: Locale,
    ): Result<GeneratedLabelSheet> = withContext(defaultDispatcher) {
        runCatching {
            val paper = PaperSize.forLocale(locale)
            val bytes = LabelSheetGenerator.generatePdfBytes(shortCodes, paper)
            val fileName = "smooth-moves-labels-${shortCodes.size}.pdf"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { saveCopyToMediaStoreDownloads(bytes, fileName) }
            }

            val labelsDir = File(appContext.cacheDir, "labels").apply { mkdirs() }
            val cacheFile = File(labelsDir, fileName)
            cacheFile.writeBytes(bytes)
            val shareUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                cacheFile,
            )

            GeneratedLabelSheet(
                shareUriString = shareUri.toString(),
                pageCount = LabelSheetLayout.pageCount(shortCodes.size),
                labelCount = shortCodes.size,
            )
        }
    }

    private fun saveCopyToMediaStoreDownloads(bytes: ByteArray, fileName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = appContext.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
        }
        val doneValues = ContentValues().apply {
            put(MediaStore.Downloads.IS_PENDING, 0)
        }
        resolver.update(uri, doneValues, null, null)
    }
}
