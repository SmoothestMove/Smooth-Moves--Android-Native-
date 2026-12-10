package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.core.Codes
import java.util.Locale
import kotlin.math.min

enum class PaperSize(
    val widthPoints: Int,
    val heightPoints: Int,
) {
    LETTER(widthPoints = 612, heightPoints = 792),
    A4(widthPoints = 595, heightPoints = 842),
    ;

    companion object {
        private val LETTER_COUNTRIES = setOf("US", "CA")

        fun forLocale(locale: Locale = Locale.getDefault()): PaperSize =
            if (locale.country.uppercase(Locale.ROOT) in LETTER_COUNTRIES) LETTER else A4
    }
}

data class LabelCellPlacement(
    val labelIndex: Int,
    val row: Int,
    val column: Int,
    val leftPt: Float,
    val topPt: Float,
    val rightPt: Float,
    val bottomPt: Float,
    val qrLeftPt: Float,
    val qrTopPt: Float,
    val qrSizePt: Float,
    val footerTopPt: Float,
    val letterCapHeightPt: Float,
    val codeBaselineY: Float,
)

data class LabelPagePlan(
    val pageIndex: Int,
    val paperSize: PaperSize,
    val cells: List<LabelCellPlacement>,
)

object LabelSheetLayout {
    const val POINTS_PER_INCH = 72f
    const val COLUMNS = 3
    const val ROWS = 3
    const val LABELS_PER_PAGE = COLUMNS * ROWS // Sets of 9 (3x3 grid)
    const val MAX_LABELS_PER_BATCH = 120
    val PRESET_COUNTS: List<Int> = listOf(9, 18, 27)

    // Canonical measurements from docs/shared/labelDesign/Measurements2-MU.png:
    // Paper (US Letter 8.5in x 11.0in):
    //   Left margin = 0.46in, Row width = 7.50in (3 x 2.50in), Right margin = 0.54in
    //   Top margin  = 0.92in, Column height = 9.00in (3 x 3.00in), Bottom margin = 1.08in
    //   QR inner square = 2.32in x 2.32in (0.09in top/side border), Lettering height = 0.29in
    const val LETTER_LEFT_MARGIN_PT = 0.46f * POINTS_PER_INCH
    const val LETTER_RIGHT_MARGIN_PT = 0.54f * POINTS_PER_INCH
    const val LETTER_TOP_MARGIN_PT = 0.92f * POINTS_PER_INCH
    const val LETTER_BOTTOM_MARGIN_PT = 1.08f * POINTS_PER_INCH

    const val TARGET_CELL_WIDTH_PT = 2.50f * POINTS_PER_INCH // 180.0pt
    const val TARGET_CELL_HEIGHT_PT = 3.00f * POINTS_PER_INCH // 216.0pt
    const val TARGET_QR_SIZE_PT = 2.32f * POINTS_PER_INCH // 167.04pt
    const val TARGET_BORDER_INSET_PT = 0.09f * POINTS_PER_INCH // 6.48pt
    const val TARGET_LETTER_HEIGHT_PT = 0.29f * POINTS_PER_INCH // 20.88pt

    fun pageCount(labelCount: Int): Int {
        if (labelCount <= 0) return 0
        return (labelCount + LABELS_PER_PAGE - 1) / LABELS_PER_PAGE
    }

    /**
     * Formats canonical box short code (`JK-01`) as compact printed identifier (`JK01`)
     * matching `docs/shared/labelDesign/QR Code Example Markup.png`.
     */
    fun formatPrintedIdentifier(shortCode: String): String =
        Codes.formatShortCode(shortCode).replace("-", "")

    fun planPages(
        labelCount: Int,
        paperSize: PaperSize = PaperSize.LETTER,
    ): List<LabelPagePlan> {
        require(labelCount >= 0) { "labelCount must be >= 0" }
        if (labelCount == 0) return emptyList()

        val scale: Float
        val gridOriginX: Float
        val gridOriginY: Float

        if (paperSize == PaperSize.LETTER) {
            scale = 1f
            gridOriginX = LETTER_LEFT_MARGIN_PT
            gridOriginY = LETTER_TOP_MARGIN_PT
        } else {
            val minSideMargin = 24f // 0.33in minimum margin on A4
            val usableW = paperSize.widthPoints - (2f * minSideMargin)
            val usableH = paperSize.heightPoints - (2f * minSideMargin)
            scale = min(
                1f,
                min(
                    usableW / (TARGET_CELL_WIDTH_PT * COLUMNS),
                    usableH / (TARGET_CELL_HEIGHT_PT * ROWS),
                ),
            )
            val gridW = TARGET_CELL_WIDTH_PT * scale * COLUMNS
            val gridH = TARGET_CELL_HEIGHT_PT * scale * ROWS
            gridOriginX = (paperSize.widthPoints - gridW) / 2f
            gridOriginY = (paperSize.heightPoints - gridH) / 2f
        }

        val cellWidth = TARGET_CELL_WIDTH_PT * scale
        val cellHeight = TARGET_CELL_HEIGHT_PT * scale
        val qrSize = TARGET_QR_SIZE_PT * scale
        val borderInset = TARGET_BORDER_INSET_PT * scale
        val letterHeight = TARGET_LETTER_HEIGHT_PT * scale

        val totalPages = pageCount(labelCount)
        return (0 until totalPages).map { pageIndex ->
            val firstLabel = pageIndex * LABELS_PER_PAGE
            val countOnPage = min(LABELS_PER_PAGE, labelCount - firstLabel)
            val cells = (0 until countOnPage).map { slot ->
                val row = slot / COLUMNS
                val col = slot % COLUMNS
                val left = gridOriginX + (col * cellWidth)
                val top = gridOriginY + (row * cellHeight)
                val right = left + cellWidth
                val bottom = top + cellHeight

                val qrLeft = left + (cellWidth - qrSize) / 2f
                val qrTop = top + borderInset
                val footerTop = qrTop + qrSize
                val footerCenterY = (footerTop + bottom) / 2f
                val baselineY = footerCenterY + (letterHeight / 2f)

                LabelCellPlacement(
                    labelIndex = firstLabel + slot,
                    row = row,
                    column = col,
                    leftPt = left,
                    topPt = top,
                    rightPt = right,
                    bottomPt = bottom,
                    qrLeftPt = qrLeft,
                    qrTopPt = qrTop,
                    qrSizePt = qrSize,
                    footerTopPt = footerTop,
                    letterCapHeightPt = letterHeight,
                    codeBaselineY = baselineY,
                )
            }
            LabelPagePlan(
                pageIndex = pageIndex,
                paperSize = paperSize,
                cells = cells,
            )
        }
    }
}
