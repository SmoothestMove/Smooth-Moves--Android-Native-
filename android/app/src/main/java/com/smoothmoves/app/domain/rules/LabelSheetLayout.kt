package com.smoothmoves.app.domain.rules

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
    const val ROWS = 4
    const val LABELS_PER_PAGE = COLUMNS * ROWS
    const val MAX_LABELS_PER_BATCH = 120

    const val MIN_MARGIN_PT = 36f // 0.5 in
    const val TARGET_CELL_SIZE_PT = 180f // 2.5 in
    const val TARGET_QR_SIZE_PT = 144f // 2.0 in

    fun pageCount(labelCount: Int): Int {
        if (labelCount <= 0) return 0
        return (labelCount + LABELS_PER_PAGE - 1) / LABELS_PER_PAGE
    }

    fun planPages(
        labelCount: Int,
        paperSize: PaperSize = PaperSize.LETTER,
    ): List<LabelPagePlan> {
        require(labelCount >= 0) { "labelCount must be >= 0" }
        if (labelCount == 0) return emptyList()

        val usableWidth = paperSize.widthPoints - (2f * MIN_MARGIN_PT)
        val usableHeight = paperSize.heightPoints - (2f * MIN_MARGIN_PT)
        val cellSize = min(
            TARGET_CELL_SIZE_PT,
            min(usableWidth / COLUMNS, usableHeight / ROWS),
        )
        val gridWidth = cellSize * COLUMNS
        val gridHeight = cellSize * ROWS
        val gridOriginX = (paperSize.widthPoints - gridWidth) / 2f
        val gridOriginY = (paperSize.heightPoints - gridHeight) / 2f

        val qrScale = cellSize / TARGET_CELL_SIZE_PT
        val qrSize = TARGET_QR_SIZE_PT * qrScale
        val qrTopInset = 8f * qrScale

        val totalPages = pageCount(labelCount)
        return (0 until totalPages).map { pageIndex ->
            val firstLabel = pageIndex * LABELS_PER_PAGE
            val countOnPage = min(LABELS_PER_PAGE, labelCount - firstLabel)
            val cells = (0 until countOnPage).map { slot ->
                val row = slot / COLUMNS
                val col = slot % COLUMNS
                val left = gridOriginX + (col * cellSize)
                val top = gridOriginY + (row * cellSize)
                val qrLeft = left + (cellSize - qrSize) / 2f
                val qrTop = top + qrTopInset
                val baselineY = top + cellSize - (10f * qrScale)
                LabelCellPlacement(
                    labelIndex = firstLabel + slot,
                    row = row,
                    column = col,
                    leftPt = left,
                    topPt = top,
                    rightPt = left + cellSize,
                    bottomPt = top + cellSize,
                    qrLeftPt = qrLeft,
                    qrTopPt = qrTop,
                    qrSizePt = qrSize,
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
