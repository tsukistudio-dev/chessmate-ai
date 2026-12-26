package com.tsukistudio.chessmate.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tsukistudio.chessmate.analysis.ChessMateViewModel
import com.tsukistudio.chessmate.analysis.UiState
import com.tsukistudio.chessmate.data.GuardMode
import com.tsukistudio.chessmate.engine.AnalysisPreset
import com.tsukistudio.chessmate.engine.StockfishProvider
import com.tsukistudio.chessmate.ui.theme.ChessColors

@Composable
fun HomeScreen(state: UiState, vm: ChessMateViewModel, onOpenBoard: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("ChessMate AI", color = ChessColors.TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Offline chess analysis with Stockfish on your phone.",
            color = ChessColors.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))

        Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
            Column(Modifier.padding(14.dp)) {
                Text("Engine", color = ChessColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    state.engineName ?: "Stockfish (bundled)",
                    color = ChessColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                Text(state.engineStatus, color = ChessColors.TextSecondary, fontSize = 12.sp)
                Text(
                    "${state.threads} threads - ${state.hashMb} MB hash - ${state.preset.label} preset",
                    color = ChessColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testEngine() }, enabled = !state.testing) {
                        Text(if (state.testing) "Testing..." else "Test engine")
                    }
                    OutlinedButton(onClick = onOpenBoard) { Text("Open board") }
                }
                state.testResult?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = ChessColors.Emerald, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "The test searches a known tactic. The expected answer is Qg6.",
                    color = ChessColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Rated-game guard", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (state.guardMode == GuardMode.GUARDED) "Recommendations are off." else "Study mode: recommendations on.",
                            color = if (state.guardMode == GuardMode.GUARDED) ChessColors.Warning else ChessColors.Emerald,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = state.guardMode == GuardMode.GUARDED,
                        onCheckedChange = { checked ->
                            vm.setGuardMode(if (checked) GuardMode.GUARDED else GuardMode.STUDY)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Engine help during a rated or competitive game is cheating. Lichess and chess.com detect it " +
                        "and ban the account. Use Study only for your own games, puzzles and practice.",
                    color = ChessColors.TextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
            Column(Modifier.padding(14.dp)) {
                Text("What works in this build", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Bullet("Full chess rules: castling, en passant, promotion, repetition, fifty-move, stalemate, checkmate.")
                Bullet("Stockfish 19 runs on the device, with Quick, Balanced and Deep settings.")
                Bullet("Best move, top alternatives, evaluation, depth, confidence and a written explanation.")
                Bullet("FEN and PGN import/export, undo and redo, drag or tap to move.")
                Spacer(Modifier.height(10.dp))
                Text("Not in this build yet", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Bullet("Screen capture and board recognition from another app.")
                Bullet("The floating overlay panel.")
                Bullet("Training centre, puzzles and game history database.")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Those are the next milestones. Nothing in this build reads other apps' screens.",
                    color = ChessColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Engine settings")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text("- ", color = ChessColors.Emerald, fontSize = 12.sp)
        Text(text, color = ChessColors.TextSecondary, fontSize = 12.sp)
    }
}

@Composable
fun SettingsScreen(state: UiState, vm: ChessMateViewModel) {
    val maxThreads = StockfishProvider.defaultThreads().coerceAtLeast(1)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Engine settings", color = ChessColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))

        Text("Analysis strength", color = ChessColors.TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnalysisPreset.values().forEach { preset ->
                FilterChip(
                    selected = state.preset == preset,
                    onClick = { vm.setPreset(preset) },
                    label = { Text(preset.label, fontSize = 12.sp) }
                )
            }
        }
        Text(
            state.preset.description + " - depth ${state.preset.depth}, up to ${state.preset.moveTimeMs} ms, " +
                "${state.preset.multipv} lines",
            color = ChessColors.TextSecondary,
            fontSize = 11.sp
        )

        Spacer(Modifier.height(16.dp))
        Text("Threads: ${state.threads}", color = ChessColors.TextPrimary, fontSize = 14.sp)
        Slider(
            value = state.threads.toFloat(),
            onValueChange = { vm.setThreads(it.toInt().coerceIn(1, maxThreads)) },
            valueRange = 1f..maxThreads.toFloat(),
            steps = (maxThreads - 2).coerceAtLeast(0)
        )
        Text("This phone reports ${Runtime.getRuntime().availableProcessors()} cores.", color = ChessColors.TextSecondary, fontSize = 11.sp)

        Spacer(Modifier.height(12.dp))
        Text("Hash: ${state.hashMb} MB", color = ChessColors.TextPrimary, fontSize = 14.sp)
        Slider(
            value = state.hashMb.toFloat(),
            onValueChange = { vm.setHash((it / 16).toInt() * 16) },
            valueRange = 16f..512f
        )

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = ChessColors.SurfaceAlt)
        Spacer(Modifier.height(16.dp))

        Text("Rated-game guard", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (state.guardMode == GuardMode.GUARDED) "Guarded: recommendations hidden" else "Study: recommendations shown",
                color = ChessColors.TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = state.guardMode == GuardMode.GUARDED,
                onCheckedChange = { vm.setGuardMode(if (it) GuardMode.GUARDED else GuardMode.STUDY) }
            )
        }
        Text(
            "Guarded mode is the setting to use while you play a rated or competitive game anywhere else. " +
                "External assistance there is cheating and gets the account banned.",
            color = ChessColors.TextSecondary,
            fontSize = 11.sp
        )

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = ChessColors.SurfaceAlt)
        Spacer(Modifier.height(16.dp))

        Text("Engine", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(state.engineStatus, color = ChessColors.TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { vm.testEngine() }, enabled = !state.testing) {
            Text(if (state.testing) "Testing..." else "Run engine test")
        }
        state.testResult?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = ChessColors.Emerald, fontSize = 12.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun AboutScreen() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Privacy and permissions", color = ChessColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text(
            "This build asks for no permissions at all. It cannot see other apps, cannot read your screen and " +
                "has no internet permission, so no position, game or analysis can leave the phone.",
            color = ChessColors.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "When screen capture arrives (next milestone) it will need two explicit permissions: screen capture " +
                "through MediaProjection, and display-over-other-apps for the floating panel. Both will be " +
                "explained before they are requested, capture will show a visible indicator, and no screenshot " +
                "will be stored or sent anywhere.",
            color = ChessColors.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        Text("Fair play", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(
            "ChessMate AI is for studying, analysing your own games and training. Using engine recommendations " +
                "while you play a rated or competitive game is cheating: Lichess and chess.com both detect " +
                "engine use and close accounts for it. The Guarded mode in this app exists for exactly that reason.",
            color = ChessColors.Warning,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        Text("Roadmap", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        listOf(
            "1. Project and interface - done",
            "2. Stockfish integrated and analysing - done",
            "3. Interactive board, FEN/PGN, analysis - done",
            "4. Screen capture and board recognition - next",
            "5. Floating overlay panel",
            "6. Recognition to analysis pipeline",
            "7. Themes, piece styles, orientations, resolutions",
            "8. Performance work and a signed release build"
        ).forEach {
            Text(it, color = ChessColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Engine: Stockfish 19 (GPL-3.0), bundled and run locally. Chess rules, analysis layer and interface " +
                "written for this app.",
            color = ChessColors.TextSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(24.dp))
    }
}
