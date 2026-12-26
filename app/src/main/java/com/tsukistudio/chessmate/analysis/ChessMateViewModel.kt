package com.tsukistudio.chessmate.analysis

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tsukistudio.chessmate.chess.ChessGame
import com.tsukistudio.chessmate.chess.Fen
import com.tsukistudio.chessmate.chess.Move
import com.tsukistudio.chessmate.chess.Position
import com.tsukistudio.chessmate.chess.QUEEN
import com.tsukistudio.chessmate.chess.WHITE
import com.tsukistudio.chessmate.chess.colorOf
import com.tsukistudio.chessmate.data.GuardMode
import com.tsukistudio.chessmate.data.Prefs
import com.tsukistudio.chessmate.engine.AnalysisPreset
import com.tsukistudio.chessmate.engine.EngineConfig
import com.tsukistudio.chessmate.engine.StockfishProvider
import com.tsukistudio.chessmate.engine.UciEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class UiState(
    val fen: String = "",
    val board: List<Int> = emptyList(),
    val sideToMove: Int = WHITE,
    val selected: Int? = null,
    val legalTargets: List<Int> = emptyList(),
    val lastMove: Pair<Int, Int>? = null,
    val checkSquare: Int? = null,
    val flipped: Boolean = false,
    val statusText: String = "",
    val history: List<Triple<Int, String, Int>> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val analysis: AnalysisReport? = null,
    val analysing: Boolean = false,
    val engineStatus: String = "",
    val engineReady: Boolean = false,
    val engineName: String? = null,
    val guardMode: GuardMode = GuardMode.STUDY,
    val preset: AnalysisPreset = AnalysisPreset.BALANCED,
    val threads: Int = 2,
    val hashMb: Int = 64,
    val message: String? = null,
    val showFirstRunWarning: Boolean = false,
    val testResult: String? = null,
    val testing: Boolean = false,
    val pendingPromotion: Pair<Int, Int>? = null
)

class ChessMateViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    private val game = ChessGame()

    private var engine: UciEngine? = null
    private var analysisJob: Job? = null
    private val analysisToken = AtomicLong(0)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val preset = prefs.preset
        val defaults = EngineConfig.from(preset, StockfishProvider.defaultThreads())
        _state.value = UiState(
            guardMode = prefs.guardMode,
            preset = preset,
            threads = if (prefs.threads > 0) prefs.threads else defaults.threads,
            hashMb = if (prefs.hashMb > 0) prefs.hashMb else defaults.hashMb,
            engineStatus = StockfishProvider.status(app),
            showFirstRunWarning = !prefs.warningAccepted
        )
        prefs.lastFen?.let { saved -> runCatching { game.loadFen(saved) } }
        refreshBoard()
    }

    // ---------- board state ----------

    private fun refreshBoard(preserveAnalysis: Boolean = false) {
        val pos = game.position
        val status = game.status()
        val statusText = buildString {
            append(if (pos.sideToMove == WHITE) "White to move" else "Black to move")
            if (status.isFinished) append(" - ").append(status.label())
            else if (pos.inCheck(pos.sideToMove)) append(" - check")
        }
        _state.update { s ->
            s.copy(
                fen = game.fen(),
                board = pos.squares.toList(),
                sideToMove = pos.sideToMove,
                selected = null,
                legalTargets = emptyList(),
                checkSquare = if (pos.inCheck(pos.sideToMove)) pos.kingSquare(pos.sideToMove) else null,
                statusText = statusText,
                history = game.sanHistory(),
                canUndo = game.canUndo,
                canRedo = game.canRedo,
                analysis = if (preserveAnalysis) s.analysis else null
            )
        }
        prefs.lastFen = game.fen()
    }

    fun onSquareTap(sq: Int) {
        val s = _state.value
        val pos = game.position
        val piece = pos.pieceAt(sq)
        val selected = s.selected
        if (selected != null && s.legalTargets.contains(sq)) {
            attemptMove(selected, sq)
            return
        }
        if (piece != 0 && colorOf(piece) == pos.sideToMove) {
            val targets = pos.legalMoves().filter { it.from == sq }.map { it.to }.distinct()
            _state.update { it.copy(selected = sq, legalTargets = targets) }
        } else {
            _state.update { it.copy(selected = null, legalTargets = emptyList()) }
        }
    }

    fun onDrop(from: Int, to: Int) {
        if (from == to) return
        attemptMove(from, to)
    }

    private fun attemptMove(from: Int, to: Int) {
        val pos = game.position
        val candidates = pos.legalMoves().filter { it.from == from && it.to == to }
        if (candidates.isEmpty()) {
            _state.update { it.copy(selected = null, legalTargets = emptyList()) }
            return
        }
        if (candidates.size > 1 && candidates.any { it.isPromotion }) {
            _state.update { it.copy(pendingPromotion = from to to) }
            return
        }
        playMove(candidates.first())
    }

    fun choosePromotion(pieceType: Int) {
        val pending = _state.value.pendingPromotion ?: return
        val move = game.position.legalMoves()
            .firstOrNull { it.from == pending.first && it.to == pending.second && it.promotion == pieceType }
        _state.update { it.copy(pendingPromotion = null) }
        if (move != null) playMove(move)
    }

    fun cancelPromotion() = _state.update { it.copy(pendingPromotion = null) }

    private fun playMove(move: Move) {
        if (game.play(move)) {
            _state.update { it.copy(lastMove = move.from to move.to) }
            refreshBoard()
        }
    }

    fun undo() { if (game.undo()) { _state.update { it.copy(lastMove = null) }; refreshBoard() } }

    fun redo() { if (game.redo()) { _state.update { it.copy(lastMove = null) }; refreshBoard() } }

    fun resetBoard() { game.reset(); _state.update { it.copy(lastMove = null) }; refreshBoard() }

    fun flipBoard() = _state.update { it.copy(flipped = !it.flipped) }

    fun setFen(text: String): Boolean {
        return try {
            game.loadFen(text.trim())
            _state.update { it.copy(lastMove = null) }
            refreshBoard()
            true
        } catch (t: Throwable) {
            _state.update { it.copy(message = t.message ?: "That FEN could not be read.") }
            false
        }
    }

    fun currentFen(): String = game.fen()

    fun importPgn(text: String): List<String> {
        val warnings = game.loadPgn(text)
        _state.update { it.copy(lastMove = null) }
        refreshBoard()
        return warnings
    }

    fun exportPgn(): String = game.pgn()

    fun currentPosition(): Position = game.position.copy()

    // ---------- engine ----------

    private fun config(): EngineConfig {
        val s = _state.value
        val preset = s.preset
        return EngineConfig(
            preset = preset,
            depth = preset.depth,
            moveTimeMs = preset.moveTimeMs,
            multipv = preset.multipv,
            threads = s.threads,
            hashMb = s.hashMb
        )
    }

    private fun ensureEngine(): UciEngine {
        engine?.let { if (it.isRunning) return it }
        val app = getApplication<Application>()
        val file = StockfishProvider.binaryFile(app)
            ?: throw IllegalStateException(
                "No Stockfish binary for ${StockfishProvider.abi(app)}. This build bundles arm64-v8a only."
            )
        val created = UciEngine(file.absolutePath)
        val id = created.start()
        created.setOption("Threads", config().threads.coerceAtLeast(1))
        created.setOption("Hash", config().hashMb.coerceAtLeast(16))
        created.newGame()
        engine = created
        _state.update { it.copy(engineReady = true, engineName = id.name, engineStatus = StockfishProvider.status(app)) }
        return created
    }

    fun analyse() {
        val s = _state.value
        if (s.guardMode == GuardMode.GUARDED) {
            _state.update {
                it.copy(
                    message = "Recommendations are off in Guarded mode. External help in a rated or " +
                        "competitive game is cheating and gets accounts banned. Switch to Study if this is " +
                        "your own game or a puzzle."
                )
            }
            return
        }
        if (s.analysing) return
        val fen = s.fen
        val cfg = config()
        val token = analysisToken.incrementAndGet()
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _state.update { it.copy(analysing = true, message = null, analysis = null) }
            val eng = try {
                withContext(Dispatchers.IO) { ensureEngine() }
            } catch (t: Throwable) {
                _state.update { it.copy(analysing = false, message = t.message ?: "The engine could not start.") }
                return@launch
            }
            val tracker = AnalysisTracker(fen)
            val explainer = Explainer()
            withContext(Dispatchers.Default) {
                runCatching {
                    eng.setOption("Threads", cfg.threads.coerceAtLeast(1))
                    eng.setOption("Hash", cfg.hashMb.coerceAtLeast(16))
                    eng.analyze(
                        fen = fen,
                        multipv = cfg.multipv,
                        depth = cfg.depth,
                        moveTimeMs = cfg.moveTimeMs,
                        onUpdate = { update ->
                            tracker.record(update)
                            val report = tracker.report(explainer)
                            if (report != null) _state.update { st -> st.copy(analysis = report) }
                        },
                        shouldStop = { analysisToken.get() != token }
                    )
                }.onFailure { t ->
                    _state.update { it.copy(message = t.message ?: "The engine stopped unexpectedly.") }
                }
            }
            val report = tracker.report(explainer)
            _state.update { it.copy(analysing = false, analysis = report ?: it.analysis) }
        }
    }

    fun stopAnalysis() {
        analysisToken.incrementAndGet()
        engine?.stop()
        analysisJob?.cancel()
        analysisJob = null
        _state.update { it.copy(analysing = false) }
    }

    /** Runs a fixed, known tactic so the user can confirm the engine really works on their phone. */
    fun testEngine() {
        if (_state.value.testing) return
        val fen = "2rr3k/pp3pp1/1nnqbN1p/3pN3/2pP4/2P3Q1/PPB4P/R4RK1 w - - 0 1"
        val token = analysisToken.incrementAndGet()
        viewModelScope.launch {
            _state.update { it.copy(testing = true, testResult = null) }
            val started = System.currentTimeMillis()
            val result = runCatching {
                val eng = withContext(Dispatchers.IO) { ensureEngine() }
                val tracker = AnalysisTracker(fen)
                withContext(Dispatchers.Default) {
                    eng.analyze(fen, 1, 16, 4000, onUpdate = { tracker.record(it) }, shouldStop = { analysisToken.get() != token })
                }
                val report = tracker.report()
                val best = report?.moves?.firstOrNull()
                if (best == null) {
                    "The engine returned no move."
                } else {
                    "Engine answered ${best.san} at depth ${report.depth} in ${System.currentTimeMillis() - started} ms. " +
                        "Expected answer: Qg6."
                }
            }.getOrElse { it.message ?: "Engine test failed." }
            _state.update { it.copy(testing = false, testResult = result) }
        }
    }

    // ---------- settings ----------

    fun setPreset(preset: AnalysisPreset) {
        prefs.preset = preset
        val cfg = EngineConfig.from(preset, StockfishProvider.defaultThreads())
        _state.update { it.copy(preset = preset, threads = cfg.threads, hashMb = cfg.hashMb) }
        prefs.threads = cfg.threads
        prefs.hashMb = cfg.hashMb
        engine?.let { eng ->
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    eng.setOption("Threads", cfg.threads)
                    eng.setOption("Hash", cfg.hashMb)
                }
            }
        }
    }

    fun setThreads(value: Int) {
        prefs.threads = value
        _state.update { it.copy(threads = value) }
        engine?.let { eng -> viewModelScope.launch(Dispatchers.IO) { runCatching { eng.setOption("Threads", value) } } }
    }

    fun setHash(value: Int) {
        prefs.hashMb = value
        _state.update { it.copy(hashMb = value) }
        engine?.let { eng -> viewModelScope.launch(Dispatchers.IO) { runCatching { eng.setOption("Hash", value) } } }
    }

    fun setGuardMode(mode: GuardMode) {
        prefs.guardMode = mode
        _state.update { it.copy(guardMode = mode) }
        if (mode == GuardMode.GUARDED) stopAnalysis()
    }

    fun acceptWarning() {
        prefs.warningAccepted = true
        _state.update { it.copy(showFirstRunWarning = false) }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun clearTestResult() = _state.update { it.copy(testResult = null) }

    // ---------- screen capture and board recognition ----------

    private val _capture = MutableStateFlow(CaptureUi())
    val capture: StateFlow<CaptureUi> = _capture.asStateFlow()
    private var recognising = false

    /** Reads a captured frame. Called when the user taps "Read this screen". */
    fun readCapturedFrame(bitmap: android.graphics.Bitmap) {
        if (recognising) return
        recognising = true
        viewModelScope.launch {
            _capture.update { it.copy(frame = bitmap, busy = true, message = null) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val w = bitmap.width
                    val h = bitmap.height
                    val argb = IntArray(w * h)
                    bitmap.getPixels(argb, 0, w, 0, 0, w, h)
                    val gray = com.tsukistudio.chessmate.vision.GrayImage.fromArgb(argb, w, h)
                    com.tsukistudio.chessmate.vision.BoardReader(
                        com.tsukistudio.chessmate.vision.VisionAssets.templates(getApplication())
                    ).read(gray, _state.value.sideToMove)
                }.getOrNull()
            }
            _capture.update {
                it.copy(
                    result = result,
                    busy = false,
                    message = if (result == null) {
                        "No chessboard found in that frame. Point the screen at a board and try again."
                    } else null
                )
            }
            recognising = false
        }
    }

    /** Accepts the recognised position as the position to analyse. */
    fun confirmCapture(): Boolean {
        val fen = _capture.value.result?.fen ?: return false
        return if (setFen(fen)) {
            _capture.update { it.copy(confirmed = true) }
            true
        } else false
    }

    fun clearCapture() = _capture.update { CaptureUi(frame = it.frame) }

    override fun onCleared() {
        analysisToken.incrementAndGet()
        analysisJob?.cancel()
        engine?.quit()
        engine = null
        super.onCleared()
    }

    companion object {
        val DEFAULT_PROMOTION = QUEEN
    }
}
