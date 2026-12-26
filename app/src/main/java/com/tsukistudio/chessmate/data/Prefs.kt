package com.tsukistudio.chessmate.data

import android.content.Context
import com.tsukistudio.chessmate.engine.AnalysisPreset

enum class GuardMode(val label: String, val detail: String) {
    STUDY("Study", "Full analysis. For your own games, puzzles and practice positions."),
    GUARDED(
        "Guarded",
        "Recommendations are hidden. Use this whenever you are in a rated or competitive game."
    )
}

/** Small persistent settings store. Deliberately plain SharedPreferences, no database yet. */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("chessmate", Context.MODE_PRIVATE)

    var presetName: String
        get() = sp.getString("preset", AnalysisPreset.BALANCED.name) ?: AnalysisPreset.BALANCED.name
        set(value) = sp.edit().putString("preset", value).apply()

    var preset: AnalysisPreset
        get() = runCatching { AnalysisPreset.valueOf(presetName) }.getOrDefault(AnalysisPreset.BALANCED)
        set(value) { presetName = value.name }

    var threads: Int
        get() = sp.getInt("threads", 0)
        set(value) = sp.edit().putInt("threads", value).apply()

    var hashMb: Int
        get() = sp.getInt("hash", 0)
        set(value) = sp.edit().putInt("hash", value).apply()

    var guardModeName: String
        get() = sp.getString("guard", GuardMode.STUDY.name) ?: GuardMode.STUDY.name
        set(value) = sp.edit().putString("guard", value).apply()

    var guardMode: GuardMode
        get() = runCatching { GuardMode.valueOf(guardModeName) }.getOrDefault(GuardMode.STUDY)
        set(value) { guardModeName = value.name }

    var warningAccepted: Boolean
        get() = sp.getBoolean("warning_accepted", false)
        set(value) = sp.edit().putBoolean("warning_accepted", value).apply()

    var lastFen: String?
        get() = sp.getString("last_fen", null)
        set(value) = sp.edit().putString("last_fen", value).apply()
}
