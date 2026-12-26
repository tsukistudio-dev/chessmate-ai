package com.tsukistudio.chessmate.engine

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** One engine line: a scored principal variation. */
data class EngineLine(
    val multipv: Int,
    val cp: Int?,
    val mateIn: Int?,
    val pv: List<String>,
    val depth: Int
) {
    val bestMoveUci: String? get() = pv.firstOrNull()
}

/** A snapshot of the engine's search as it stands. */
data class EngineUpdate(
    val depth: Int,
    val seldepth: Int,
    val lines: List<EngineLine>,
    val nodes: Long,
    val nps: Long,
    val timeMs: Long
)

data class EngineResult(
    val bestMoveUci: String?,
    val ponderUci: String?,
    val final: EngineUpdate?,
    val stopped: Boolean,
    val error: String? = null
)

data class EngineOption(
    val name: String,
    val type: String,
    val default: String,
    val min: Int?,
    val max: Int?
)

data class EngineIdentity(
    val name: String,
    val author: String,
    val options: List<EngineOption>
)

/**
 * A Stockfish (or any UCI engine) process.
 *
 * Deliberately plain Java threads and blocking IO: no Android or coroutines dependency,
 * so the exact same code runs on a phone and in a JVM test against a desktop binary.
 */
class UciEngine(
    private val binaryPath: String,
    private val logger: (String) -> Unit = {}
) {
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    private val lines = LinkedBlockingQueue<String>()

    @Volatile private var running = false
    @Volatile private var searching = false
    @Volatile private var stopRequested = false

    var identity: EngineIdentity? = null
        private set

    val isRunning: Boolean get() = running

    fun start(timeoutMs: Long = 20000): EngineIdentity {
        if (running) return identity ?: throw IllegalStateException("engine is running")
        val pb = ProcessBuilder(binaryPath)
        pb.redirectErrorStream(true)
        val p = pb.start()
        process = p
        writer = BufferedWriter(OutputStreamWriter(p.outputStream, Charsets.UTF_8))
        running = true
        lines.clear()

        readerThread = Thread({
            try {
                val reader = BufferedReader(p.inputStream.reader(Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    lines.offer(line)
                }
            } catch (t: Throwable) {
                logger("reader stopped: ${t.message}")
            }
        }, "uci-reader").apply { isDaemon = true; start() }

        send("uci")
        val options = ArrayList<EngineOption>()
        var name = "Stockfish"
        var author = ""
        val deadline = System.currentTimeMillis() + timeoutMs
        var sawUciOk = false
        while (!sawUciOk && System.currentTimeMillis() < deadline) {
            val line = lines.poll(200, TimeUnit.MILLISECONDS) ?: continue
            when {
                line.startsWith("id name ") -> name = line.removePrefix("id name ").trim()
                line.startsWith("id author ") -> author = line.removePrefix("id author ").trim()
                line.startsWith("option name ") -> parseOption(line)?.let { options.add(it) }
                line == "uciok" -> sawUciOk = true
            }
        }
        if (!sawUciOk) {
            quit()
            throw IllegalStateException("Engine did not answer 'uci' within ${timeoutMs}ms")
        }
        val id = EngineIdentity(name, author, options)
        identity = id
        return id
    }

    private fun parseOption(line: String): EngineOption? {
        // option name Hash type spin default 16 min 1 max 33554432
        val body = line.removePrefix("option name ")
        val typeIdx = body.indexOf(" type ")
        if (typeIdx < 0) return null
        val optionName = body.substring(0, typeIdx)
        val rest = body.substring(typeIdx + 6).trim()
        val tokens = rest.split(' ')
        val type = tokens.firstOrNull() ?: return null
        var default = ""
        var min: Int? = null
        var max: Int? = null
        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "default" -> { default = tokens.getOrNull(i + 1) ?: ""; i += 2 }
                "min" -> { min = tokens.getOrNull(i + 1)?.toIntOrNull(); i += 2 }
                "max" -> { max = tokens.getOrNull(i + 1)?.toIntOrNull(); i += 2 }
                else -> i++
            }
        }
        return EngineOption(optionName, type, default, min, max)
    }

    fun send(command: String) {
        val w = writer ?: return
        try {
            w.write(command)
            w.write("\n")
            w.flush()
        } catch (t: Throwable) {
            logger("send failed: ${t.message}")
        }
    }

    fun setOption(name: String, value: Any) = send("setoption name $name value $value")

    fun newGame() = send("ucinewgame")

    fun stop() {
        if (searching) {
            stopRequested = true
            send("stop")
        }
    }

    fun waitUntilReady(timeoutMs: Long = 20000): Boolean {
        lines.clear()
        send("isready")
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val line = lines.poll(100, TimeUnit.MILLISECONDS) ?: continue
            if (line == "readyok") return true
        }
        return false
    }

    /**
     * Runs one search and streams updates. Blocks until the engine answers bestmove.
     * shouldStop is polled; returning true sends UCI "stop" and the search ends early.
     */
    fun analyze(
        fen: String,
        multipv: Int,
        depth: Int?,
        moveTimeMs: Long?,
        onUpdate: (EngineUpdate) -> Unit = {},
        shouldStop: () -> Boolean = { false }
    ): EngineResult {
        if (!running) return EngineResult(null, null, null, false, "engine is not running")
        stopRequested = false
        searching = true
        lines.clear()
        setOption("MultiPV", multipv.coerceAtLeast(1))
        send("position fen $fen")

        val go = buildString {
            append("go")
            if (depth != null) append(" depth $depth")
            if (moveTimeMs != null) append(" movetime $moveTimeMs")
        }
        send(go)

        val perLine = HashMap<Int, EngineLine>()
        var depthSeen = 0
        var seldepth = 0
        var nodes = 0L
        var nps = 0L
        var timeMs = 0L
        var best: String? = null
        var ponder: String? = null
        var stopped = false
        val started = System.currentTimeMillis()

        loop@ while (true) {
            if (!stopRequested && shouldStop()) {
                stopRequested = true
                send("stop")
            }
            val line = lines.poll(100, TimeUnit.MILLISECONDS)
            if (line == null) {
                if (!running) break@loop
                if (process?.isAlive == false) break@loop
                if (System.currentTimeMillis() - started > 180_000) { send("stop"); stopped = true }
                continue@loop
            }
            when {
                line.startsWith("bestmove") -> {
                    val tokens = line.split(' ')
                    best = tokens.getOrNull(1)?.takeIf { it != "(none)" }
                    val pIdx = tokens.indexOf("ponder")
                    if (pIdx >= 0) ponder = tokens.getOrNull(pIdx + 1)
                    break@loop
                }
                line.startsWith("info") && line.contains(" pv ") -> {
                    val parsed = parseInfo(line, perLine)
                    if (parsed != null) {
                        val (d, sd) = parsed
                        if (d >= depthSeen) {
                            depthSeen = d
                            seldepth = sd
                            nodes = parseLongField(line, "nodes") ?: nodes
                            nps = parseLongField(line, "nps") ?: nps
                            timeMs = parseLongField(line, "time") ?: timeMs
                            onUpdate(snapshot(depthSeen, seldepth, perLine, nodes, nps, timeMs))
                        }
                    }
                }
            }
        }

        searching = false
        val finalUpdate = if (depthSeen > 0) snapshot(depthSeen, seldepth, perLine, nodes, nps, timeMs) else null
        return EngineResult(best, ponder, finalUpdate, stopped || stopRequested)
    }

    private fun snapshot(
        depth: Int, seldepth: Int, perLine: Map<Int, EngineLine>,
        nodes: Long, nps: Long, timeMs: Long
    ): EngineUpdate = EngineUpdate(
        depth = depth,
        seldepth = seldepth,
        lines = perLine.values.sortedBy { it.multipv },
        nodes = nodes,
        nps = nps,
        timeMs = timeMs
    )

    private fun parseInfo(line: String, into: MutableMap<Int, EngineLine>): Pair<Int, Int>? {
        val tokens = line.split(' ')
        var depth = 0
        var seldepth = 0
        var multipv = 1
        var cp: Int? = null
        var mate: Int? = null
        var pvStart = -1
        var i = 0
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> { depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth; i += 2 }
                "seldepth" -> { seldepth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: seldepth; i += 2 }
                "multipv" -> { multipv = tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1; i += 2 }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val value = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp") cp = value
                    if (kind == "mate") mate = value
                    i += 3
                }
                "pv" -> { pvStart = i + 1; i = tokens.size }
                else -> i++
            }
        }
        if (pvStart < 0 || depth == 0) return null
        val pv = tokens.subList(pvStart, tokens.size).filter { it.isNotBlank() }
        if (pv.isEmpty()) return null
        into[multipv] = EngineLine(multipv, cp, mate, pv, depth)
        return depth to seldepth
    }

    private fun parseLongField(line: String, field: String): Long? {
        val tokens = line.split(' ')
        val idx = tokens.indexOf(field)
        if (idx < 0) return null
        return tokens.getOrNull(idx + 1)?.toLongOrNull()
    }

    fun quit() {
        running = false
        try { send("quit") } catch (_: Throwable) {}
        try { writer?.close() } catch (_: Throwable) {}
        try {
            process?.waitFor(1500, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {}
        try { process?.destroy() } catch (_: Throwable) {}
        process = null
        writer = null
        readerThread = null
    }
}
