# HydraBoard

An Android-first power-user keyboard built for maximum customization, Gboard-familiar ergonomics, zero-truncation clipboard management, modular extensions, and on-device BYOK AI writing templates.

## Highlights
- **Soft & Familiar Gboard-Inspired Design:** Matte Light, Soft Dark, and Material You themes with full geometry customization (keyboard height, key spacing, bottom padding, corner radius, long-press delay, optional number row, and key borders).
- **1.3s Shift Mode Menu & Title Mode:** Standard single-tap and double-tap (Caps Lock) Shift behavior, plus a 1.3-second hold menu that dynamically scales to all registered casing modes—including **Title Mode**.
- **Extension-Ready Core:** Ships lean with English by default; designed around an extension-ready layout and mode registry for future language packs and specialized keyboards such as Coder-Keyboard.
- **100% On-Device & Privacy-First:** Zero accounts, zero telemetry, and strict separation between core offline typing and optional user-configured AI providers.

## Requirements
- Android 8.0+ (`minSdk 26`, `targetSdk 35`)
- JDK 17 & Gradle 8.11.1

## Build & Test
```bash
gradle testDebugUnitTest assembleDebug
```
