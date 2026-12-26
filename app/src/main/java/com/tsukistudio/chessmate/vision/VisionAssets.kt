package com.tsukistudio.chessmate.vision

import android.content.Context
import java.io.FileNotFoundException

/** Loads the piece templates that ship in the APK's assets. */
object VisionAssets {

    @Volatile
    private var cached: Templates? = null

    fun templates(context: Context): Templates {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val bytes = try {
                context.assets.open("templates.dat").readBytes()
            } catch (t: FileNotFoundException) {
                throw IllegalStateException("Piece templates are missing from this build.", t)
            }
            val loaded = Templates.fromBytes(bytes)
            cached = loaded
            return loaded
        }
    }
}
