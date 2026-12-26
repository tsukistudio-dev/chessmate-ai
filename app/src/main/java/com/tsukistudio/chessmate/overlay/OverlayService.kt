package com.tsukistudio.chessmate.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwnerOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwnerRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.tsukistudio.chessmate.analysis.AnalysisTracker
import com.tsukistudio.chessmate.analysis.EvalFormat
import com.tsukistudio.chessmate.analysis.Explainer
import com.tsukistudio.chessmate.capture.ScreenCaptureService
import com.tsukistudio.chessmate.data.GuardMode
import com.tsukistudio.chessmate.data.Prefs
import com.tsukistudio.chessmate.engine.EngineHolder
import com.tsukistudio.chessmate.engine.StockfishProvider
import com.tsukistudio.chessmate.ui.theme.ChessColors
import com.tsukistudio.chessmate.ui.theme.ChessMateTheme
import com.tsukistudio.chessmate.vision.BoardReader
import com.tsukistudio.chessmate.vision.RecognitionResult
import com.tsukistudio.chessmate.vision.VisionAssets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The floating panel: a small draggable bubble over whatever app is open, which expands into a
 * panel showing the recognised position and the engine's recommendation.
 *
 * It reads the latest frame the capture service already holds, so it never captures on its own and
 * never asks for a second consent. The Guarded setting hides recommendations here exactly as it
 * does inside the app.
 */
class OverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    companion object {
        private const val CHANNEL_ID = "chessmate_overlay"
        private const val NOTIFICATION_ID = 43
        private val _running = MutableStateFlow(false)
        val running: MutableStateFlow<Boolean> = _running

        fun intent(context: Context): Intent = Intent(context, OverlayService::class.java)

        fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var windowManager: WindowManager
    private var view: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams

    // Panel state lives here so the composable stays declarative.
    private var expanded by mutableStateOf(false)
    private var status by mutableStateOf("Bubble ready")
    private var fenText by mutableStateOf<String?>(null)
    private var bestText by mutableStateOf<String?>(null)
    private var confidenceText by mutableStateOf<String?>(null)
    private var busy by mutableStateOf(false)
    private var analysisJob: Job? = null

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        startForegroundWithNotification()
        windowManager = getSystemService(WindowManager::class.java)
        addOverlay()
        _running.value = true
    }

    private fun startForegroundWithNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Floating panel", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("ChessMate AI panel is showing")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("ChessMate AI panel is showing")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .build()
        }
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun addOverlay() {
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 32
            y = 320
        }

        val compose = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@OverlayService)
            setViewTreeSavedStateRegistryOwner(this@OverlayService)
            setContent {
                ChessMateTheme {
                    MaterialTheme {
                        OverlayPanel(
                            expanded = expanded,
                            status = status,
                            fen = fenText,
                            best = bestText,
                            confidence = confidenceText,
                            busy = busy,
                            onToggle = { expanded = !expanded; resize() },
                            onDrag = { dx, dy ->
                                params.x += dx.toInt()
                                params.y += dy.toInt()
                                view?.let { windowManager.updateViewLayout(it, params) }
                            },
                            onRead = { readBoard() },
                            onAnalyse = { analyse() },
                            onClose = { stopSelf() }
                        )
                    }
                }
            }
        }
        view = compose
        windowManager.addView(compose, params)
    }

    private fun resize() {
        view?.let { windowManager.updateViewLayout(it, params) }
    }

    private fun readBoard() {
        val frame = ScreenCaptureService.frames.value
        if (frame == null) {
            status = "No frame yet. Start capture in the app first."
            return
        }
        busy = true
        status = "Reading the board..."
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val w = frame.width
                    val h = frame.height
                    val argb = IntArray(w * h)
                    frame.getPixels(argb, 0, w, 0, 0, w, h)
                    BoardReader(VisionAssets.templates(applicationContext)).read(
                        com.tsukistudio.chessmate.vision.GrayImage.fromArgb(argb, w, h)
                    )
                }.getOrNull()
            }
            busy = false
            if (result == null) {
                status = "No board found in the last frame."
                fenText = null
                bestText = null
                confidenceText = null
                return@launch
            }
            showRecognition(result)
        }
    }

    private fun showRecognition(result: RecognitionResult) {
        fenText = result.fen
        val uncertain = result.lowConfidenceSquares.size
        confidenceText = when {
            !result.valid -> "Position is not legal - check the board"
            uncertain == 0 -> "All 64 squares read confidently"
            else -> "$uncertain uncertain squares"
        }
        status = if (result.valid) "Position read" else "Read, but not a legal position"
        bestText = null
    }

    private fun analyse() {
        val fen = fenText ?: return
        val prefs = Prefs(applicationContext)
        if (prefs.guardMode == GuardMode.GUARDED) {
            bestText = "Recommendations are off in Guarded mode"
            status = "Guarded mode"
            return
        }
        val binary = StockfishProvider.binaryFile(applicationContext)
        if (binary == null) {
            bestText = "No engine for this CPU"
            return
        }
        analysisJob?.cancel()
        busy = true
        status = "Analysing..."
        val preset = prefs.preset
        val threads = if (prefs.threads > 0) prefs.threads else StockfishProvider.defaultThreads()
        val hash = if (prefs.hashMb > 0) prefs.hashMb else preset.hashMb
        scope.launch {
            val tracker = AnalysisTracker(fen)
            withContext(Dispatchers.Default) {
                runCatching {
                    val engine = EngineHolder.ensure(binary.absolutePath, threads, hash)
                    engine.analyze(
                        fen = fen,
                        multipv = preset.multipv,
                        depth = preset.depth,
                        moveTimeMs = preset.moveTimeMs,
                        onUpdate = { update ->
                            tracker.record(update)
                            tracker.report(Explainer())?.let { report ->
                                val best = report.moves.firstOrNull() ?: return@let
                                bestText = best.san + "  " +
                                    EvalFormat.whitePerspective(best.cp, best.mateIn, report.sideToMove)
                            }
                        }
                    )
                }
            }
            busy = false
            status = "Done"
        }
    }

    override fun onDestroy() {
        analysisJob?.cancel()
        EngineHolder.stopSearch()
        scope.cancel()
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        _running.value = false
        super.onDestroy()
    }
}

@Composable
private fun OverlayPanel(
    expanded: Boolean,
    status: String,
    fen: String?,
    best: String?,
    confidence: String?,
    busy: Boolean,
    onToggle: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onRead: () -> Unit,
    onAnalyse: () -> Unit,
    onClose: () -> Unit
) {
    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
        }
    }

    if (!expanded) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(ChessColors.Surface, CircleShape)
                .then(dragModifier),
            contentAlignment = Alignment.Center
        ) {
            TextButton(onClick = onToggle) {
                Text("♞", color = ChessColors.Emerald, fontSize = 22.sp)
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .width(280.dp)
            .background(ChessColors.Surface, RoundedCornerShape(14.dp))
            .padding(12.dp)
            .then(dragModifier)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ChessMate", color = ChessColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text(status, color = ChessColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onToggle) { Text("-", color = ChessColors.TextSecondary) }
            TextButton(onClick = onClose) { Text("x", color = ChessColors.Warning) }
        }
        fen?.let {
            Text(it, color = ChessColors.TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }
        confidence?.let {
            Text(it, color = ChessColors.TextSecondary, fontSize = 10.sp)
        }
        best?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, color = ChessColors.Emerald, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onRead, enabled = !busy) { Text("Read", fontSize = 11.sp) }
            Button(onClick = onAnalyse, enabled = !busy && fen != null) { Text("Analyse", fontSize = 11.sp) }
        }
    }
}
