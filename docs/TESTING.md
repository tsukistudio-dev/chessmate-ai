# Testing

## What is verified, and how

| Area | How it is verified |
| --- | --- |
| Move generation | perft against the standard positions (start position, Kiwipete, en-passant/promotion positions) in `ChessRulesTest` |
| Castling, en passant, promotion | perft positions plus explicit move-list assertions |
| SAN, FEN, PGN | round-trip tests: play a line, export PGN, re-import, compare FEN |
| Checkmate, stalemate, draws | explicit positions in `ChessRulesTest` |
| UCI protocol | `EngineProtocolTest` starts a real Stockfish binary, checks identity and options, runs MultiPV analysis, finds a known mate (Qxf7#) and a known tactic (Qg6) |
| App launch and navigation | `AppLaunchTest` runs on an Android emulator in CI |

The engine test is skipped when `STOCKFISH_PATH` is unset, which is why the CI workflow
downloads the desktop Stockfish build for the JVM tests.

## What is NOT verified yet

- The bundled arm64 Stockfish binary has not been executed on a physical phone by the
  person who built it. The same UCI code is verified against the desktop build, and the
  app has a **Test engine** button that runs a known tactic so the owner can confirm it
  in one tap on their device.
- Board recognition and the overlay do not exist in this build.
- No battery or thermal measurements yet.
