# Rubychess

Kotlin + Jetpack Compose chess analysis overlay powered by official **Stockfish** engines (`arm64-v8a` and `armeabi-v7a`) with a **Material Design 3** interface and customizable color themes.

## Key Features
- **Material Design 3 & Custom Color Themes**: Switch between **Ruby** (default), **Ocean**, **Emerald**, **Amber**, **Violet**, and **Dynamic** (Android 12+ Material You), plus **Dark / Light mode** toggle synced to the floating overlay.
- **Touch-Passthrough Fix (Android 12–16)**: Arrow overlay opacity is strictly capped at `0.78f` (below Android's `0.8f` untrusted-touch block limit), bounded to the chessboard rectangle, uses `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`, and hides when no arrows are active so touches always pass through cleanly.
- **Official Stockfish (`arm64-v8a` & `armeabi-v7a`)**:
  - `SF 16 Lite` (`libsf16.so` + `libnet16.so`)
  - `SF 18 Lite` (`libsf18.so` + `libnet18.so`)
  - `SF 19` (`libstockfish.so` + custom `.nnue` upload via `OpenDocument`)
- **Overlay & Autoplay**: Foreground `MediaProjection` service, automatic 8×8 board detection, manual calibration grid, MultiPV 12 top-3 arrows from distinct pieces with win-% pills, OCR & Accessibility move tracking, and two-tap autoplay.
- **Game History & Replay (`Belajar`)**: Automatic local JSON cache (up to 50 recent games) with interactive flip-enabled chessboard replay.
