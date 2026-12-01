package com.example.domain.omr

import com.example.data.local.ExamEntity
import com.example.data.model.QuestionType
import com.example.data.model.SheetLayoutType
import kotlin.math.ceil
import kotlin.math.min

data class SheetPoint(val x: Float, val y: Float)

data class BubbleSlot(
    val itemNumber: Int,
    val questionType: QuestionType,
    val choiceLabel: String,
    val choiceIndex: Int,
    val centerX: Float,
    val centerY: Float,
    val radius: Float
)

data class ItemRowSlot(
    val itemNumber: Int,
    val questionType: QuestionType,
    val numberLabelX: Float,
    val baselineY: Float,
    val bubbles: List<BubbleSlot>
)

data class OmrSheetGeometry(
    val pageWidth: Float,
    val pageHeight: Float,
    val topLeftFiducial: SheetPoint,
    val topRightFiducial: SheetPoint,
    val bottomLeftFiducial: SheetPoint,
    val bottomRightFiducial: SheetPoint,
    val fiducialHalfSize: Float,
    val qrLeft: Float,
    val qrTop: Float,
    val qrSize: Float,
    val itemRows: List<ItemRowSlot>
)

/**
 * Exact canonical A4 coordinate geometry (595 x 842 pt) shared identically
 * by PdfAnswerSheetGenerator and OmrScannerEngine.
 */
object OmrSheetLayout {
    const val PAGE_WIDTH = 595f
    const val PAGE_HEIGHT = 842f

    val TOP_LEFT_FIDUCIAL = SheetPoint(40f, 40f)
    val TOP_RIGHT_FIDUCIAL = SheetPoint(555f, 40f)
    val BOTTOM_LEFT_FIDUCIAL = SheetPoint(40f, 802f)
    val BOTTOM_RIGHT_FIDUCIAL = SheetPoint(555f, 802f)
    const val FIDUCIAL_HALF_SIZE = 12f

    const val QR_LEFT = 448f
    const val QR_TOP = 60f
    const val QR_SIZE = 74f

    const val GRID_LEFT = 54f
    const val GRID_RIGHT = 541f
    const val GRID_TOP = 196f
    const val GRID_BOTTOM = 774f

    fun mcqLabels(choicesCount: Int): List<String> =
        listOf("A", "B", "C", "D", "E").take(choicesCount.coerceIn(3, 5))

    fun tfLabels(): List<String> = listOf("T", "F")

    fun computeGeometry(exam: ExamEntity): OmrSheetGeometry {
        val total = exam.totalItems.coerceAtLeast(1)
        val layoutType = runCatching { SheetLayoutType.valueOf(exam.layoutType) }
            .getOrDefault(SheetLayoutType.STANDARD)

        val columns = when {
            layoutType == SheetLayoutType.LARGE_PRINT && total <= 44 -> 2
            layoutType == SheetLayoutType.LARGE_PRINT && total <= 90 -> 3
            total <= 46 -> 2
            total <= 99 -> 3
            else -> 4
        }

        val rowsPerColumn = ceil(total.toFloat() / columns.toFloat()).toInt().coerceAtLeast(1)
        val colGap = 10f
        val colWidth = (GRID_RIGHT - GRID_LEFT - (columns - 1) * colGap) / columns.toFloat()
        val maxPitch = if (layoutType == SheetLayoutType.LARGE_PRINT) 23.5f else 20.5f
        val rowPitch = ((GRID_BOTTOM - GRID_TOP) / rowsPerColumn.toFloat()).coerceAtMost(maxPitch)

        val maxChoicesInGrid = maxOf(
            if (exam.mcqCount > 0) exam.mcqChoicesCount.coerceIn(3, 5) else 2,
            if (exam.tfCount > 0) 2 else 0
        ).coerceAtLeast(2)

        val numberColWidth = 24f
        val bubbleZoneWidth = (colWidth - numberColWidth - 4f).coerceAtLeast(50f)
        val bubblePitch = bubbleZoneWidth / maxChoicesInGrid.toFloat()
        val bubbleRadius = min(rowPitch * 0.33f, bubblePitch * 0.35f).coerceIn(4.0f, 7.0f)

        val mcqLabels = mcqLabels(exam.mcqChoicesCount)
        val tfLabels = tfLabels()

        val rows = (1..total).map { itemNo ->
            val zeroIdx = itemNo - 1
            val colIdx = zeroIdx / rowsPerColumn
            val rowIdx = zeroIdx % rowsPerColumn

            val colLeft = GRID_LEFT + colIdx * (colWidth + colGap)
            val centerY = GRID_TOP + rowIdx * rowPitch + rowPitch * 0.5f

            val qType = if (itemNo <= exam.mcqCount) QuestionType.MCQ else QuestionType.TRUE_FALSE
            val labels = if (qType == QuestionType.MCQ) mcqLabels else tfLabels

            val bubbles = labels.mapIndexed { cIdx, label ->
                val cx = colLeft + numberColWidth + bubblePitch * (cIdx + 0.5f)
                BubbleSlot(
                    itemNumber = itemNo,
                    questionType = qType,
                    choiceLabel = label,
                    choiceIndex = cIdx,
                    centerX = cx,
                    centerY = centerY,
                    radius = bubbleRadius
                )
            }

            ItemRowSlot(
                itemNumber = itemNo,
                questionType = qType,
                numberLabelX = colLeft + 2f,
                baselineY = centerY + bubbleRadius * 0.42f,
                bubbles = bubbles
            )
        }

        return OmrSheetGeometry(
            pageWidth = PAGE_WIDTH,
            pageHeight = PAGE_HEIGHT,
            topLeftFiducial = TOP_LEFT_FIDUCIAL,
            topRightFiducial = TOP_RIGHT_FIDUCIAL,
            bottomLeftFiducial = BOTTOM_LEFT_FIDUCIAL,
            bottomRightFiducial = BOTTOM_RIGHT_FIDUCIAL,
            fiducialHalfSize = FIDUCIAL_HALF_SIZE,
            qrLeft = QR_LEFT,
            qrTop = QR_TOP,
            qrSize = QR_SIZE,
            itemRows = rows
        )
    }
}
