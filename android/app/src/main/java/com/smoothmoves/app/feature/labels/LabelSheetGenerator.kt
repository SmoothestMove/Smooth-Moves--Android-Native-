package com.smoothmoves.app.feature.labels

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.rules.LabelPagePlan
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import com.smoothmoves.app.domain.rules.PaperSize
import com.smoothmoves.app.ui.components.QrCodeEncoder
import com.smoothmoves.app.ui.theme.PaletteSwatch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

data class PrintableBoxLabel(
    val shortCode: String,
    val colorKey: ColorKey = ColorKey.BLUE,
)

data class GeneratedLabelSheet(
    val shareUriString: String,
    val pageCount: Int,
    val labelCount: Int,
)

fun interface LabelPdfExporter {
    suspend fun generateAndExport(
        labels: List<PrintableBoxLabel>,
        locale: Locale,
    ): Result<GeneratedLabelSheet>

    suspend fun generateAndExportCodes(
        shortCodes: List<String>,
        colorKey: ColorKey = ColorKey.BLUE,
        locale: Locale = Locale.getDefault(),
    ): Result<GeneratedLabelSheet> = generateAndExport(
        labels = shortCodes.map { PrintableBoxLabel(shortCode = it, colorKey = colorKey) },
        locale = locale,
    )
}

object LabelSheetGenerator {
    private const val QR_BITMAP_PX = 420

    fun generatePdfBytes(
        shortCodes: List<String>,
        paperSize: PaperSize = PaperSize.LETTER,
        defaultColor: ColorKey = ColorKey.BLUE,
    ): ByteArray = generateColoredPdfBytes(
        labels = shortCodes.map { PrintableBoxLabel(shortCode = it, colorKey = defaultColor) },
        paperSize = paperSize,
    )

    fun generateColoredPdfBytes(
        labels: List<PrintableBoxLabel>,
        paperSize: PaperSize = PaperSize.LETTER,
    ): ByteArray {
        val pages = LabelSheetLayout.planPages(labels.size, paperSize)
        val document = PdfDocument()

        try {
            pages.forEach { pagePlan ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    paperSize.widthPoints,
                    paperSize.heightPoints,
                    pagePlan.pageIndex + 1,
                ).create()
                val page = document.startPage(pageInfo)
                renderColoredPageToCanvas(
                    canvas = page.canvas,
                    pagePlan = pagePlan,
                    labels = labels,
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
        defaultColor: ColorKey = ColorKey.BLUE,
    ) {
        renderColoredPageToCanvas(
            canvas = canvas,
            pagePlan = pagePlan,
            labels = shortCodes.map { PrintableBoxLabel(shortCode = it, colorKey = defaultColor) },
        )
    }

    fun renderColoredPageToCanvas(
        canvas: Canvas,
        pagePlan: LabelPagePlan,
        labels: List<PrintableBoxLabel>,
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val whiteFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = AndroidColor.WHITE
        }
        val cutGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = AndroidColor.WHITE
            strokeWidth = 1f
        }
        val qrPaint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val measuredBounds = Rect()

        canvas.drawColor(AndroidColor.WHITE)
        pagePlan.cells.forEach { cell ->
            val item = labels[cell.labelIndex]
            val swatchKey = if (item.colorKey.isStorable) item.colorKey.name else ColorKey.BLUE.name
            val swatch = PaletteSwatch.fromStorageKey(swatchKey)
            val payload = QrPayload.format(item.shortCode)
            val printedId = LabelSheetLayout.formatPrintedIdentifier(item.shortCode)

            // 1. Prominent Member palette color border & bottom band (2.5in x 3.0in cell)
            fillPaint.color = swatch.argbInt
            val cellRect = RectF(cell.leftPt, cell.topPt, cell.rightPt, cell.bottomPt)
            canvas.drawRect(cellRect, fillPaint)
            canvas.drawRect(cellRect, cutGuidePaint)

            // 2. Crisp white inner QR square (2.32in x 2.32in)
            val qrDest = RectF(
                cell.qrLeftPt,
                cell.qrTopPt,
                cell.qrLeftPt + cell.qrSizePt,
                cell.qrTopPt + cell.qrSizePt,
            )
            canvas.drawRect(qrDest, whiteFillPaint)

            // 3. Pure black-on-white QR code
            val qrBitmap = QrCodeEncoder.encodePayloadBitmap(payload, QR_BITMAP_PX)
            canvas.drawBitmap(qrBitmap, null, qrDest, qrPaint)

            // 4. Bold white identifier sized to 0.29in cap height (Measurements2-MU.png)
            val probeSize = 24f
            textPaint.textSize = probeSize
            textPaint.getTextBounds("JK01", 0, 4, measuredBounds)
            val measuredHeight = measuredBounds.height().takeIf { it > 0 } ?: 17
            textPaint.textSize = probeSize * (cell.letterCapHeightPt / measuredHeight.toFloat())

            textPaint.getTextBounds(printedId, 0, printedId.length, measuredBounds)
            val footerCenterY = (cell.footerTopPt + cell.bottomPt) / 2f
            val exactBaselineY = if (measuredBounds.height() > 0) {
                footerCenterY - measuredBounds.exactCenterY()
            } else {
                cell.codeBaselineY
            }
            val centerX = (cell.leftPt + cell.rightPt) / 2f
            canvas.drawText(printedId, centerX, exactBaselineY, textPaint)
        }
    }
}

class AndroidLabelPdfExporter(
    private val appContext: Context,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : LabelPdfExporter {

    override suspend fun generateAndExport(
        labels: List<PrintableBoxLabel>,
        locale: Locale,
    ): Result<GeneratedLabelSheet> = withContext(defaultDispatcher) {
        runCatching {
            val paper = PaperSize.forLocale(locale)
            val bytes = LabelSheetGenerator.generateColoredPdfBytes(labels, paper)
            val fileName = "smooth-moves-labels-${labels.size}.pdf"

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
                pageCount = LabelSheetLayout.pageCount(labels.size),
                labelCount = labels.size,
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
