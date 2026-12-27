# ChessMate AI

An Android chess companion: a real chess engine running on the phone, an interactive
analysis board, and (in later milestones) screen recognition and a floating panel.

This repository is the Kotlin + Jetpack Compose project. Every APK is built by
GitHub Actions in `.github/workflows/android.yml`.

## What is built (milestones 1-3)

- Kotlin, Jetpack Compose, MVVM, Coroutines and Flow. Dark theme, emerald accents.
- A complete chess rules engine written for this app: legal move generation, castling,
  en passant, promotion, checkmate, stalemate, threefold repetition, fifty-move rule,
  insufficient material, SAN, FEN and PGN.
- Stockfish 19 bundled and run locally over UCI: Quick, Balanced and Deep settings,
  configurable threads and hash, MultiPV alternatives, mate detection, stop and restart.
- Analysis screen: best move, top alternatives with evaluations and continuations,
  depth, node counts, a confidence indicator derived from how stable the best move is
  across depths, and a written explanation derived from the engine's own line plus
  material and attack facts on the board.
- Interactive board: tap or drag to move, legal-move dots, last-move and check
  highlights, best-move arrow, undo, redo, reset, flip, FEN and PGN import/export.
- A rated-game guard: a Guarded mode that hides every recommendation, with the
  cheating warning shown on first run and in the analysis panel.

## Board recognition (milestone 4, in progress)

- Board detection by 8x8 alternation scoring, so it is theme and site independent.
- Piece recognition by template correlation with per-square confidence, orientation detection from
  where the white pieces are, FEN construction and a rules-engine validity check.
- Two piece-art sets ship in `templates.dat`: cburnett (lichess) and chess.com's neo art. Every
  square is matched against both, so the reader does not need to know which site it is looking at.
- Verified on rendered screenshots: 64/64 on the cburnett render, 62-63/64 on a smaller board and a
  blurred capture, 64/64 on a chess.com-art board (46/64 with the cburnett set alone). Still
  unverified: a real capture from a phone, and any site using a different piece set again.

## Not built yet

- A capture from a real phone has never been run. Everything above was measured on rendered
  screenshots and on an Android 14 emulator.
- Milestones 6-8: the full pipeline, theme/device coverage and a signed release.
- Training centre, puzzle library, game history database (Room).

The app requests no permissions at all in this build. It cannot read other apps and has
no internet permission.

## Build

The Android engine binary is fetched at build time (it is ~96 MB, so it is not stored in git):

```bash
mkdir -p app/src/main/jniLibs/arm64-v8a
curl -sSL -o /tmp/sf-android.tar.gz https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz
tar xzf /tmp/sf-android.tar.gz -C /tmp
cp /tmp/stockfish/stockfish-android-arm64-universal app/src/main/jniLibs/arm64-v8a/libstockfish.so
chmod +x app/src/main/jniLibs/arm64-v8a/libstockfish.so
```

```bash
./gradlew :app:assembleDebug          # APK at app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # chess rules + UCI protocol tests
```

The engine protocol test needs a Stockfish binary:

```bash
STOCKFISH_PATH=/path/to/stockfish ./gradlew :app:testDebugUnitTest
```

## Install

The debug APK installs on Android 8.0 (API 26) or newer. This build bundles the
arm64-v8a engine, which covers every modern ARM phone. Install the APK from the
GitHub Actions artifact, then open the app and use **Test engine** to confirm the
engine starts on that device.

## Layout

```
app/src/main/java/com/tsukistudio/chessmate/
  chess/     rules engine: Position, move generation, SAN, FEN, PGN, game state
  engine/    UCI process wrapper, analysis presets, Stockfish binary lookup
  analysis/  report model, confidence, explanation builder, ViewModel
  ui/        Compose theme, board view, screens
app/src/main/jniLibs/arm64-v8a/libstockfish.so   Stockfish 19, GPL-3.0 (fetched at build time)
app/src/test/          JVM tests: perft, SAN/FEN/PGN, UCI protocol
app/src/androidTest/   emulator smoke test: launch, navigate, analyse button
```

## Licence

Stockfish is GPL-3.0 and is redistributed unmodified; its source is at
https://github.com/official-stockfish/Stockfish. The app code in this repository is
written for ChessMate AI.
