package com.tsukistudio.chessmate.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.tsukistudio.chessmate.chess.BISHOP
import com.tsukistudio.chessmate.chess.EMPTY
import com.tsukistudio.chessmate.chess.KING
import com.tsukistudio.chessmate.chess.KNIGHT
import com.tsukistudio.chessmate.chess.PAWN
import com.tsukistudio.chessmate.chess.QUEEN
import com.tsukistudio.chessmate.chess.ROOK
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.chess.colorOf
import com.tsukistudio.chessmate.chess.typeOf
import com.tsukistudio.chessmate.ui.theme.ChessColors

private fun glyphFor(piece: Int): String = when (typeOf(piece)) {
    PAWN -> "\u265F"
    KNIGHT -> "\u265E"
    BISHOP -> "\u265D"
    ROOK -> "\u265C"
    QUEEN -> "\u265B"
    KING -> "\u265A"
    else -> ""
}

@Composable
fun ChessBoardView(
    board: List<Int>,
    flipped: Boolean,
    selected: Int?,
    legalTargets: List<Int>,
    lastMove: Pair<Int, Int>?,
    checkSquare: Int?,
    bestMove: Pair<Int, Int>?,
    onSquareTap: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    var side by remember { mutableStateOf(0f) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var dragAt by remember { mutableStateOf<Offset?>(null) }

    fun squareAt(offset: Offset): Int {
        if (side <= 0f) return -1
        val cell = side / 8f
        val col = (offset.x / cell).toInt().coerceIn(0, 7)
        val row = (offset.y / cell).toInt().coerceIn(0, 7)
        val file = if (flipped) 7 - col else col
        val rank = if (flipped) row else 7 - row
        return rank * 8 + file
    }

    Canvas(
        modifier = modifier
            .testTag("chess_board")
            .fillMaxWidth()
            .aspectRatio(1f)
            .onSizeChanged { side = it.width.toFloat() }
            .pointerInput(flipped, side) {
                detectTapGestures { offset -> squareAt(offset).takeIf { it >= 0 }?.let(onSquareTap) }
            }
            .pointerInput(flipped, side) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val sq = squareAt(offset)
                        if (sq >= 0) {
                            dragFrom = sq
                            dragAt = offset
                            onSquareTap(sq)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        dragAt = change.position
                    },
                    onDragEnd = {
                        val from = dragFrom
                        val at = dragAt
                        if (from != null && at != null) {
                            val to = squareAt(at)
                            if (to >= 0) onMove(from, to)
                        }
                        dragFrom = null
                        dragAt = null
                    },
                    onDragCancel = {
                        dragFrom = null
                        dragAt = null
                    }
                )
            }
    ) {
        if (side <= 0f) return@Canvas
        val cell = size.width / 8f

        fun topLeftOf(sq: Int): Offset {
            val file = sq and 7
            val rank = sq shr 3
            val col = if (flipped) 7 - file else file
            val row = if (flipped) rank else 7 - rank
            return Offset(col * cell, row * cell)
        }

        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = rank * 8 + file
                val light = (file + rank) % 2 == 1
                drawRect(
                    color = if (light) ChessColors.LightSquare else ChessColors.DarkSquare,
                    topLeft = topLeftOf(sq),
                    size = Size(cell, cell)
                )
            }
        }

        lastMove?.let { (from, to) ->
            drawRect(ChessColors.Highlight, topLeftOf(from), Size(cell, cell))
            drawRect(ChessColors.Highlight, topLeftOf(to), Size(cell, cell))
        }
        selected?.let { sq ->
            drawRect(Color(0x9934D399), topLeftOf(sq), Size(cell, cell))
        }
        checkSquare?.let { sq ->
            drawRect(Color(0x99E5484D), topLeftOf(sq), Size(cell, cell))
        }
        legalTargets.forEach { sq ->
            val center = topLeftOf(sq) + Offset(cell / 2f, cell / 2f)
            drawCircle(ChessColors.Target, radius = cell * 0.16f, center = center)
        }

        bestMove?.let { (from, to) -> drawArrow(topLeftOf(from) + Offset(cell / 2f, cell / 2f), topLeftOf(to) + Offset(cell / 2f, cell / 2f), cell) }

        for (sq in 0..63) {
            val piece = board.getOrElse(sq) { EMPTY }
            if (piece == EMPTY) continue
            if (dragFrom == sq) continue
            drawPiece(measurer, glyphFor(piece), colorOf(piece), topLeftOf(sq), cell)
        }

        val from = dragFrom
        val at = dragAt
        if (from != null && at != null) {
            val piece = board.getOrElse(from) { EMPTY }
            if (piece != EMPTY) {
                drawPiece(
                    measurer, glyphFor(piece), colorOf(piece),
                    Offset(at.x - cell / 2f, at.y - cell / 2f), cell, alpha = 0.9f
                )
            }
        }
    }
}

private fun DrawScope.drawPiece(
    measurer: androidx.compose.ui.text.TextMeasurer,
    glyph: String,
    color: Int,
    topLeft: Offset,
    cell: Float,
    alpha: Float = 1f
) {
    val layout = measurer.measure(
        text = AnnotatedString(glyph),
        style = TextStyle(
            fontSize = (cell * 0.86f).toSp(),
            fontWeight = FontWeight.Normal,
            color = if (color == WHITE) ChessColors.WhitePiece else ChessColors.BlackPiece
        )
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            topLeft.x + (cell - layout.size.width) / 2f,
            topLeft.y + (cell - layout.size.height) / 2f
        ),
        alpha = alpha
    )
}

private fun DrawScope.drawArrow(from: Offset, to: Offset, cell: Float) {
    val color = Color(0xCC34D399)
    val stroke = cell * 0.13f
    drawLine(color, from, to, strokeWidth = stroke)
    val angle = kotlin.math.atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
    val headLength = cell * 0.34f
    val headAngle = 0.5
    val p1 = Offset(
        (to.x - headLength * kotlin.math.cos(angle - headAngle)).toFloat(),
        (to.y - headLength * kotlin.math.sin(angle - headAngle)).toFloat()
    )
    val p2 = Offset(
        (to.x - headLength * kotlin.math.cos(angle + headAngle)).toFloat(),
        (to.y - headLength * kotlin.math.sin(angle + headAngle)).toFloat()
    )
    val path = Path().apply {
        moveTo(to.x, to.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(path, color)
}
