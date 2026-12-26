package com.tsukistudio.chessmate.chess

object Fen {

    class InvalidFenException(message: String) : IllegalArgumentException(message)

    fun parse(fen: String): Position {
        val parts = fen.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size < 4) throw InvalidFenException("A FEN needs at least 4 fields (board, side, castling, en passant).")
        val pos = Position()

        val rows = parts[0].split('/')
        if (rows.size != 8) throw InvalidFenException("Board field must have 8 ranks, found ${rows.size}.")

        var sq = 56 // FEN starts at rank 8
        for (row in rows) {
            var file = 0
            for (c in row) {
                if (c.isDigit()) {
                    val n = c - '0'
                    if (n !in 1..8) throw InvalidFenException("Bad empty-square count '$c'.")
                    file += n
                } else {
                    val type = typeFromFenChar(c)
                    if (type == EMPTY) throw InvalidFenException("Unknown piece '$c'.")
                    val color = if (c.isUpperCase()) WHITE else BLACK
                    if (file > 7) throw InvalidFenException("Rank has more than 8 files.")
                    pos.squares[sq + file] = makePiece(color, type)
                    if (type == KING) {
                        if (color == WHITE) pos.whiteKing = sq + file else pos.blackKing = sq + file
                    }
                    file++
                }
            }
            if (file != 8) throw InvalidFenException("Rank does not describe 8 files.")
            sq -= 8
        }

        pos.sideToMove = when (parts[1]) {
            "w" -> WHITE
            "b" -> BLACK
            else -> throw InvalidFenException("Side to move must be 'w' or 'b'.")
        }

        pos.castling = 0
        if (parts[2] != "-") {
            for (c in parts[2]) {
                when (c) {
                    'K' -> pos.castling = pos.castling or CASTLE_WK
                    'Q' -> pos.castling = pos.castling or CASTLE_WQ
                    'k' -> pos.castling = pos.castling or CASTLE_BK
                    'q' -> pos.castling = pos.castling or CASTLE_BQ
                    else -> throw InvalidFenException("Bad castling field '${parts[2]}'.")
                }
            }
        }

        pos.epSquare = if (parts[3] == "-") -1 else {
            val e = squareFromName(parts[3])
            if (e < 0) throw InvalidFenException("Bad en passant square '${parts[3]}'.")
            e
        }

        pos.halfmoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
        pos.fullmoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1

        for (problem in validate(pos)) throw InvalidFenException(problem)
        return pos
    }

    /** Structural problems that make a position unusable, as plain sentences. Empty means valid. */
    fun validate(pos: Position): List<String> {
        val problems = ArrayList<String>()
        if (pos.whiteKing < 0) problems.add("There is no white king.")
        if (pos.blackKing < 0) problems.add("There is no black king.")
        for (sq in 0..63) {
            val p = pos.squares[sq]
            if (p == EMPTY) continue
            if (typeOf(p) == PAWN && (rankOf(sq) == 0 || rankOf(sq) == 7)) {
                problems.add("A pawn stands on ${squareName(sq)}, which is not a legal square for a pawn.")
            }
        }
        if (problems.isNotEmpty()) return problems
        // The side that just moved must not be left in check.
        if (pos.isAttacked(pos.kingSquare(1 - pos.sideToMove), pos.sideToMove)) {
            problems.add("The side that just moved is in check, which cannot happen in a real game.")
        }
        return problems
    }

    fun format(pos: Position): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = pos.squares[squareAt(file, rank)]
                if (p == EMPTY) {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    val letter = when (typeOf(p)) {
                        PAWN -> 'p'
                        KNIGHT -> 'n'
                        BISHOP -> 'b'
                        ROOK -> 'r'
                        QUEEN -> 'q'
                        else -> 'k'
                    }
                    sb.append(if (colorOf(p) == WHITE) letter.uppercaseChar() else letter)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(' ').append(if (pos.sideToMove == WHITE) 'w' else 'b').append(' ')
        if (pos.castling == 0) {
            sb.append('-')
        } else {
            if (pos.castling and CASTLE_WK != 0) sb.append('K')
            if (pos.castling and CASTLE_WQ != 0) sb.append('Q')
            if (pos.castling and CASTLE_BK != 0) sb.append('k')
            if (pos.castling and CASTLE_BQ != 0) sb.append('q')
        }
        sb.append(' ').append(if (pos.epSquare >= 0) squareName(pos.epSquare) else "-")
        sb.append(' ').append(pos.halfmoveClock).append(' ').append(pos.fullmoveNumber)
        return sb.toString()
    }
}

object San {

    /** Normalises a PGN move token so it can be compared with generated SAN. */
    fun normalise(token: String): String {
        var t = token.trim()
        t = t.replace(Regex("\\{[^}]*\\}"), "")
        t = t.replace(Regex("\\$\\d+"), "")
        t = t.replace("e.p.", "").replace("e.p", "")
        t = t.replace(Regex("[!?]+$"), "")
        t = t.replace(Regex("[+#]+$"), "")
        t = t.replace("0-0-0", "O-O-O").replace("0-0", "O-O")
        return t.trim()
    }

    /** Resolves a SAN or long-algebraic token against the position's legal moves. */
    fun parse(pos: Position, token: String): Move? {
        val t = normalise(token)
        if (t.isEmpty()) return null
        if (t.length >= 4 && t[0] in 'a'..'h' && t[1] in '1'..'8') {
            pos.moveFromUci(t)?.let { return it }
        }
        val legal = pos.legalMoves()
        val direct = legal.firstOrNull { normalise(pos.sanFor(it, legal)) == t }
        if (direct != null) return direct
        // Tolerate missing or extra disambiguation and stray dots.
        val loose = t.replace(".", "")
        return legal.firstOrNull { normalise(pos.sanFor(it, legal)).replace(".", "") == loose }
    }
}
