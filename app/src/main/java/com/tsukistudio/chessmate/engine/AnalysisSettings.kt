package com.tsukistudio.chessmate.engine

/** The three analysis strengths the app offers, plus the user's own overrides. */
enum class AnalysisPreset(
    val label: String,
    val description: String,
    val depth: Int,
    val moveTimeMs: Long,
    val multipv: Int,
    val threads: Int,
    val hashMb: Int
) {
    QUICK("Quick", "Fast answer, low battery use", 12, 600L, 3, 2, 16),
    BALANCED("Balanced", "Deeper search, still quick", 18, 1600L, 4, 4, 64),
    DEEP("Deep", "Strongest, uses more CPU", 24, 4000L, 5, 6, 192)
}

data class EngineConfig(
    val preset: AnalysisPreset = AnalysisPreset.BALANCED,
    val depth: Int = AnalysisPreset.BALANCED.depth,
    val moveTimeMs: Long = AnalysisPreset.BALANCED.moveTimeMs,
    val multipv: Int = AnalysisPreset.BALANCED.multipv,
    val threads: Int = AnalysisPreset.BALANCED.threads,
    val hashMb: Int = AnalysisPreset.BALANCED.hashMb
) {
    companion object {
        fun from(preset: AnalysisPreset, cores: Int = Runtime.getRuntime().availableProcessors()): EngineConfig {
            val threads = preset.threads.coerceAtMost((cores - 1).coerceAtLeast(1))
            return EngineConfig(preset, preset.depth, preset.moveTimeMs, preset.multipv, threads, preset.hashMb)
        }
    }
}
