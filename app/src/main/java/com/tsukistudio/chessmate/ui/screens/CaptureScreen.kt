package com.tsukistudio.chessmate.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tsukistudio.chessmate.analysis.CaptureUi
import com.tsukistudio.chessmate.analysis.ChessMateViewModel
import com.tsukistudio.chessmate.analysis.UiState
import com.tsukistudio.chessmate.capture.ScreenCaptureService
import com.tsukistudio.chessmate.ui.theme.ChessColors
import com.tsukistudio.chessmate.vision.RecognitionResult

@Composable
fun CaptureScreen(
    state: UiState,
    capture: CaptureUi,
    vm: ChessMateViewModel,
    onOpenBoard: () -> Unit
) {
    val context = LocalContext.current
    val frame by ScreenCaptureService.frames.collectAsStateWithLifecycle()
    val running by ScreenCaptureService.running.collectAsStateWithLifecycle()
    var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data: Intent? = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ContextCompat.startForegroundService(
                context,
                ScreenCaptureService.startIntent(context, result.resultCode, data)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Read a board from the screen", color = ChessColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Open the chess app you want to study, come back here, and capture. Frames are read on this " +
                "phone, never stored and never uploaded. Capture is always visible in the notification bar.",
            color = ChessColors.TextSecondary,
            fontSize = 12.5.sp
        )

        Spacer(Modifier.height(12.dp))
        Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
            Column(Modifier.padding(14.dp)) {
                Text("1. Permission to draw over other apps", color = ChessColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (overlayAllowed) "Granted." else "Needed for the floating panel in the next step. Capture itself works without it.",
                    color = if (overlayAllowed) ChessColors.Emerald else ChessColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + context.packageName)
                    )
                    context.startActivity(intent)
                    overlayAllowed = Settings.canDrawOverlays(context)
                }) { Text("Open the permission screen") }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    if (Settings.canDrawOverlays(context)) {
                        ContextCompat.startForegroundService(
                            context,
                            com.tsukistudio.chessmate.overlay.OverlayService.intent(context)
                        )
                    } else {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + context.packageName)
                            )
                        )
                    }
                }) { Text("Show the floating panel") }

                Spacer(Modifier.height(14.dp))
                Text("2. Screen capture", color = ChessColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (running) "Capturing now." else "Android will ask you to confirm screen capture.",
                    color = if (running) ChessColors.Emerald else ChessColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val manager = context.getSystemService(MediaProjectionManager::class.java)
                            consent.launch(manager.createScreenCaptureIntent())
                        },
                        modifier = Modifier.testTag("start_capture")
                    ) { Text(if (running) "Restart capture" else "Start capture") }
                    if (running) {
                        OutlinedButton(onClick = {
                            context.startService(ScreenCaptureService.stopIntent(context))
                        }) { Text("Stop") }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        val preview = frame
        if (preview != null) {
            Text("Live frame", color = ChessColors.TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            FrameWithGrid(preview, capture.result)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.readCapturedFrame(preview) },
                    enabled = !capture.busy,
                    modifier = Modifier.testTag("read_board")
                ) { Text(if (capture.busy) "Reading..." else "Read this screen") }
            }
        } else {
            Text(
                "No frame yet. Start capture, switch to the chess app for a moment, then come back.",
                color = ChessColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        capture.message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = ChessColors.Warning, fontSize = 12.sp)
        }

        val result = capture.result
        if (result != null) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = ChessColors.Surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text("Detected position", color = ChessColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(result.fen, color = ChessColors.TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Board found at ${result.rect.x},${result.rect.y}, ${result.rect.size}px. " +
                            "Confidence score ${"%.2f".format(result.rect.score)}. " +
                            if (result.whiteAtBottom) "White at the bottom." else "Black at the bottom.",
                        color = ChessColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    val uncertain = result.lowConfidenceSquares
                    if (uncertain.isNotEmpty()) {
                        Text(
                            "${uncertain.size} squares are uncertain and are outlined in red on the frame above.",
                            color = ChessColors.Warning,
                            fontSize = 11.sp
                        )
                    }
                    result.issues.forEach {
                        Text("- $it", color = ChessColors.Warning, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (vm.confirmCapture()) onOpenBoard() },
                            enabled = result.valid,
                            modifier = Modifier.testTag("use_position")
                        ) { Text("Use this position") }
                        OutlinedButton(onClick = { vm.clearCapture() }) { Text("Discard") }
                    }
                    if (!result.valid) {
                        Text(
                            "The recognised position is not legal, so it cannot be analysed. Adjust the screen and read again.",
                            color = ChessColors.Warning,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FrameWithGrid(frame: android.graphics.Bitmap, result: RecognitionResult?) {
    val image = remember(frame) { frame.asImageBitmap() }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(420.dp)
            .testTag("capture_preview")
    ) {
        val scale = minOf(size.width / image.width, size.height / image.height)
        val drawW = image.width * scale
        val drawH = image.height * scale
        val left = (size.width - drawW) / 2f
        val top = (size.height - drawH) / 2f
        drawImage(
            image = image,
            dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(drawW.toInt(), drawH.toInt()),
            filterQuality = FilterQuality.Medium
        )
        val rect = result?.rect ?: return@Canvas
        val boardLeft = left + rect.x * scale
        val boardTop = top + rect.y * scale
        val boardSize = rect.size * scale
        val cell = boardSize / 8f
        drawRect(
            color = Color(0xCC34D399),
            topLeft = Offset(boardLeft, boardTop),
            size = Size(boardSize, boardSize),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
        )
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val screenIndex = row * 8 + col
                val confidence = result.confidence.getOrElse(screenIndex) { 1f }
                val color = if (confidence < 0.30f) Color(0x99E5484D) else Color(0x2234D399)
                drawRect(
                    color = color,
                    topLeft = Offset(boardLeft + col * cell, boardTop + row * cell),
                    size = Size(cell, cell),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = if (confidence < 0.30f) 3f else 1f)
                )
            }
        }
    }
}
