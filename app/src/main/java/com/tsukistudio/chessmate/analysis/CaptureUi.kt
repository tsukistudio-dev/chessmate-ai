package com.tsukistudio.chessmate.analysis

import android.graphics.Bitmap
import com.tsukistudio.chessmate.vision.RecognitionResult

/** State of the capture-and-recognise screen. */
data class CaptureUi(
    val frame: Bitmap? = null,
    val result: RecognitionResult? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val confirmed: Boolean = false
)
