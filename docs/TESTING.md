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

## Board recognition

`VisionPipelineTest` runs the whole pipeline on synthetic phone screenshots rendered from the
cburnett piece set (the lichess default): a full 1080x2400 screenshot, the same board smaller on a
different colour scheme, and a deliberately blurred one.

Measured, on those images:

| Image | Board found | Squares read correctly |
| --- | --- | --- |
| 800 px board, cburnett pieces | yes, within 2 px of the true rectangle | 64 / 64 |
| 560 px board, different theme | yes | 62 / 64 |
| 720 px board, blurred | yes | 63 / 64 |
| blank screen | correctly reports no board | - |

A holdout run with a different piece set (merida) read 49/64, which is the honest limit of template
matching: the templates are cburnett, so unfamiliar piece art degrades. That is why the capture
screen shows per-square confidence and asks for confirmation before analysis.

## What is NOT verified yet

- The bundled arm64 Stockfish binary has not been executed on a physical phone by the
  person who built it. The same UCI code is verified against the desktop build, and the
  app has a **Test engine** button that runs a known tactic so the owner can confirm it
  in one tap on their device.
- Board recognition has never run against a real screenshot from chess.com or lichess, only
  against renderings. The overlay and screen capture are written but not yet exercised on a phone.
- No battery or thermal measurements yet.
