# Grid Run (v1.2.0)

Native **Kotlin / Android** 8×8 spatial puzzle game by **Kria Games**.

## Highlights
- **Zero WebView / Native Kotlin:** Hardware-accelerated custom `Canvas` views with zero allocations during draw loops.
- **64-bit Bitboard Engine:** `ULong` inline value class for `O(1)` collision detection and bitwise line clears.
- **39 Polyomino Pieces + Smart Tray Director AI:** Full catalog (IDs 0–17, 19–39) with dynamic fill-ratio weighting, guaranteed solvability, and smart line-clear priority.
- **Procedural Audio (`AudioTrack`):** Zero external sound files — soft pop, line clear explosion + arpeggio + sparkle, score absorb chime, game over chords, and ambient Lo-Fi Rhodes loop with 0–10 Music/SFX controls.
- **3 Themes:** Modern Dark, Neon Cyber, and Classic.
- **Persistent State:** Atomic JSON save preserving board, block colors, score, high score, combo streak, and active tray.

## Build & Run
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```
