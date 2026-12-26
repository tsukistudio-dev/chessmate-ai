package com.tsukistudio.chessmate.engine

import android.content.Context
import java.io.File

/**
 * Locates the Stockfish binary shipped inside the APK.
 *
 * The engine is packaged as jniLibs/arm64-v8a/libstockfish.so so Android extracts it
 * to the app's private native library directory, where it is executable.
 * If this CPU has no bundled binary the app says so instead of pretending to analyse.
 */
object StockfishProvider {

    private const val BINARY_NAME = "libstockfish.so"

    fun binaryFile(context: Context): File? {
        val dir = File(context.applicationInfo.nativeLibraryDir)
        val candidate = File(dir, BINARY_NAME)
        if (!candidate.exists()) return null
        if (!candidate.canExecute()) candidate.setExecutable(true)
        return if (candidate.canExecute()) candidate else null
    }

    fun abi(context: Context): String = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"

    fun status(context: Context): String {
        val file = binaryFile(context)
        return if (file == null) {
            "No Stockfish binary is bundled for ${abi(context)}. " +
                "This build ships arm64-v8a only, so a phone with an ARM64 CPU is required."
        } else {
            "Stockfish binary found for ${abi(context)} (${file.length() / (1024 * 1024)} MB)."
        }
    }

    fun defaultThreads(): Int = Runtime.getRuntime().availableProcessors().let { if (it <= 1) 1 else it - 1 }
}
