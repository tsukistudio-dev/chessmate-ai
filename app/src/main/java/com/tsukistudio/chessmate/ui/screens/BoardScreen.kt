package com.tsukistudio.chessmate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tsukistudio.chessmate.analysis.AnalysisReport
import com.tsukistudio.chessmate.analysis.ChessMateViewModel
import com.tsukistudio.chessmate.analysis.EvalFormat
import com.tsukistudio.chessmate.analysis.UiState
import com.tsukistudio.chessmate.chess.BISHOP
import com.tsukistudio.chessmate.chess.KNIGHT
import com.tsukistudio.chessmate.chess.QUEEN
import com.tsukistudio.chessmate.chess.ROOK
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.chess.fileOf
import com.tsukistudio.chessmate.chess.squareFromName
import com.tsukistudio.chessmate.data.GuardMode
import com.tsukistudio.chessmate.ui.components.ChessBoardView
import com.tsukistudio.chessmate.ui.theme.ChessColors

@Composable
fun BoardScreen(state: UiState, vm: ChessMateViewModel) {
    var showFen by remember { mutableStateOf(false) }
    var showPgn by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val bestMoveSquares = state.analysis?.best?.moveUci?.take(4)?.let {
        val from = squareFromName(it.substring(0, 2))
        val to = squareFromName(it.substring(2, 4))
        if (from >= 0 && to >= 0) from to to else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = state.statusText,
                color = ChessColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp
            )
            Spacer(Modifier.width(8.dp))
            GuardChip(state.guardMode)
        }
        Spacer(Modifier.height(8.dp))

        ChessBoardView(
            board = state.board,
            flipped = state.flipped,
            selected = state.selected,
            legalTargets = state.legalTargets,
            lastMove = state.lastMove,
            checkSquare = state.checkSquare,
            bestMove = bestMoveSquares,
            onSquareTap = vm::onSquareTap,
            onMove = vm::onDrop
        )

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            SmallButton("Undo", state.canUndo) { vm.undo() }
            SmallButton("Redo", state.canRedo) { vm.redo() }
            SmallButton("Reset", true) { vm.resetBoard() }
            SmallButton("Flip", true) { vm.flipBoard() }
            SmallButton("FEN", true) { showFen = true }
            SmallButton("PGN", true) { showPgn = true }
        }

        Spacer(Modifier.height(12.dp))
        AnalysisCard(state, vm)

        if (state.history.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Moves", color = ChessColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = state.history.takeLast(24).joinToString("  ") { "${it.first}${if (it.third == WHITE) "." else "..."}${it.second}" },
                        color = ChessColors.TextPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showFen) {
        var text by remember { mutableStateOf(state.fen) }
        AlertDialog(
            onDismissRequest = { showFen = false },
            title = { Text("FEN") },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Position") },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { clipboard.setText(AnnotatedString(state.fen)) }) {
                        Text("Copy current FEN")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (vm.setFen(text)) showFen = false
                }) { Text("Load") }
            },
            dismissButton = { TextButton(onClick = { showFen = false }) { Text("Cancel") } }
        )
    }

    if (showPgn) {
        var text by remember { mutableStateOf("") }
        var info by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPgn = false },
            title = { Text("PGN") },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Paste a PGN to import") },
                        minLines = 4,
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        val pgn = vm.exportPgn()
                        clipboard.setText(AnnotatedString(pgn))
                        info = "Current game copied to the clipboard."
                    }) { Text("Copy current game") }
                    info?.let { Text(it, color = ChessColors.TextSecondary, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val warnings = vm.importPgn(text)
                    info = if (warnings.isEmpty()) "Imported." else warnings.joinToString(" ")
                    if (warnings.isEmpty()) showPgn = false
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showPgn = false }) { Text("Close") } }
        )
    }

    state.pendingPromotion?.let {
        AlertDialog(
            onDismissRequest = vm::cancelPromotion,
            title = { Text("Promote to") },
            text = { Text("Choose the piece.") },
            confirmButton = {},
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(QUEEN to "Q", ROOK to "R", BISHOP to "B", KNIGHT to "N").forEach { (type, label) ->
                        TextButton(onClick = { vm.choosePromotion(type) }) { Text(label) }
                    }
                }
            }
        )
    }
}

@Composable
private fun GuardChip(mode: GuardMode) {
    val color = if (mode == GuardMode.GUARDED) ChessColors.Warning else ChessColors.Emerald
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = if (mode == GuardMode.GUARDED) "GUARDED" else "STUDY",
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier.height(34.dp)
    ) {
        Text(label, fontSize = 11.sp)
    }
}

@Composable
fun AnalysisCard(state: UiState, vm: ChessMateViewModel) {
    Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Analysis", color = ChessColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(
                    text = state.engineName ?: "Stockfish",
                    color = ChessColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(8.dp))

            if (state.guardMode == GuardMode.GUARDED) {
                Text(
                    "Recommendations are hidden in Guarded mode.\n\n" +
                        "Using engine help during a rated or competitive game on Lichess, chess.com or anywhere " +
                        "else is cheating and gets accounts banned. Switch to Study only for your own games, " +
                        "puzzles and practice positions.",
                    color = ChessColors.Warning,
                    fontSize = 13.sp
                )
                return@Column
            }

            val report = state.analysis
            when {
                report == null && state.analysing -> Text("Starting the engine...", color = ChessColors.TextSecondary, fontSize = 13.sp)
                report == null -> Text(
                    "Tap Analyse to have Stockfish search this position. Nothing is sent anywhere: the engine runs on this phone.",
                    color = ChessColors.TextSecondary,
                    fontSize = 13.sp
                )
                else -> ReportBody(report)
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.analyse() },
                    enabled = !state.analysing,
                    modifier = Modifier.testTag("analyse_button")
                ) {
                    Text(if (state.analysing) "Analysing..." else "Analyse")
                }
                if (state.analysing) {
                    OutlinedButton(onClick = { vm.stopAnalysis() }) { Text("Stop") }
                }
            }
        }
    }
}

@Composable
private fun ReportBody(report: AnalysisReport) {
    val best = report.best
    if (best == null) {
        Text("No line returned.", color = ChessColors.TextSecondary)
        return
    }
    val eval = EvalFormat.whitePerspective(best.cp, best.mateIn, report.sideToMove)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "BEST MOVE  ${best.san}",
            color = ChessColors.Emerald,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(eval, color = ChessColors.TextPrimary, fontSize = 18.sp, fontFamily = FontFamily.Monospace)
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "Depth ${report.depth} (${report.seldepth} selective) - ${report.nodes / 1000}kn - " +
            "confidence ${report.confidence.label}",
        color = ChessColors.TextSecondary,
        fontSize = 11.sp
    )
    Text(report.confidence.hint, color = ChessColors.TextSecondary, fontSize = 11.sp)

    Spacer(Modifier.height(10.dp))
    Text("Alternatives", color = ChessColors.TextSecondary, fontSize = 11.sp)
    report.moves.forEach { m ->
        Row(Modifier.fillMaxWidth()) {
            Text("${m.rank}.", color = ChessColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.width(24.dp))
            Text(m.san, color = ChessColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.width(64.dp))
            Text(
                EvalFormat.sidePerspective(m.cp, m.mateIn),
                color = ChessColors.TextSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Text(
                m.pvSan.drop(1).take(3).joinToString(" "),
                color = ChessColors.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1.4f)
            )
        }
    }

    report.explanation?.let { ex ->
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = ChessColors.SurfaceAlt)
        Spacer(Modifier.height(10.dp))
        Text(ex.headline, color = ChessColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text("${ex.phase} - ${ex.moveKind}", color = ChessColors.Emerald, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        listOf(ex.evalSentence, ex.idea, ex.threat, ex.reply, ex.line).forEach {
            Text(it, color = ChessColors.TextSecondary, fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "These notes are generated from the engine's own line, the material on the board and what the move " +
                "attacks. They are rules over real data, not a language model.",
            color = ChessColors.TextSecondary.copy(alpha = 0.7f),
            fontSize = 10.sp
        )
    }
}
