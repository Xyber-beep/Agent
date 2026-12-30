# Chess blossom

Kotlin + Jetpack Compose chess analysis overlay powered by official **Stockfish** engines (`arm64-v8a` and `armeabi-v7a`) with a **Material Design 3** interface, full **custom color picker**, and upgraded online chessboard detection.

## Key Features
- **Material Design 3 & Custom Color Themes**: Choose between **Blossom** (default), **Ocean**, **Emerald**, **Amber**, **Violet**, **Dynamic** (Android 12+ Material You), or **Custom** (interactive Hue / Saturation / Brightness sliders + Hex `#RRGGBB` input + quick swatches), plus **Dark / Light mode** synced live to the floating overlay and arrows.
- **Custom Overlay Bubble Icon**: Circular avatar icon in the floating overlay popup with live status indicator dot and theme-matched border ring.
- **Upgraded Online Board Detection & Move Tracking**:
  - Multi-scale adaptive board finder (supports dark, wood, low-contrast, tablet, and split-screen boards).
  - Median edge background sampling + relative luminance piece classifier (handles Chess.com, Lichess, ivory/wood/colored pieces, move highlights, and legal-move dots).
  - Pure-Kotlin instant legal move generator for lag-free `catchUp`, `follow`, and `resume` without stalling on Stockfish IPC.
  - Per-square debounce and start-position fast recovery so ticking clocks or animations never trap the app on "Membaca papan…".
- **Touch-Passthrough Fix (Android 12–16)**: Arrow overlay opacity is strictly capped at `0.78f` with `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`, bounded to the board rect.
- **Official Stockfish (`arm64-v8a` & `armeabi-v7a`)**:
  - `SF 16 Lite` (`libsf16.so` + `libnet16.so`, small-net-only patched)
  - `SF 18 Lite` (`libsf18.so` + `libnet18.so`, small-net-only patched)
  - `SF 19` (`libstockfish.so` + custom `.nnue` upload)
