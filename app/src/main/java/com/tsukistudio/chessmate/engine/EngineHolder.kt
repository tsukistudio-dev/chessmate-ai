package com.tsukistudio.chessmate.engine

/**
 * One Stockfish process for the whole app.
 *
 * The analysis screen and the floating panel both need an engine, and two copies of a 96 MB
 * binary with its own hash table is exactly the kind of thing that gets an app killed on a phone.
 * So there is one, shared, and it is only ever quit when the process goes away.
 */
object EngineHolder {

    private var engine: UciEngine? = null
    private var currentPath: String? = null

    @Synchronized
    fun ensure(binaryPath: String, threads: Int, hashMb: Int): UciEngine {
        val existing = engine
        if (existing != null && existing.isRunning && currentPath == binaryPath) {
            existing.setOption("Threads", threads.coerceAtLeast(1))
            existing.setOption("Hash", hashMb.coerceAtLeast(16))
            return existing
        }
        existing?.quit()
        val created = UciEngine(binaryPath)
        created.start()
        created.setOption("Threads", threads.coerceAtLeast(1))
        created.setOption("Hash", hashMb.coerceAtLeast(16))
        created.newGame()
        engine = created
        currentPath = binaryPath
        return created
    }

    @Synchronized
    fun stopSearch() {
        engine?.stop()
    }

    @Synchronized
    fun quit() {
        engine?.quit()
        engine = null
        currentPath = null
    }

    @Synchronized
    fun isReady(): Boolean = engine?.isRunning == true
}
