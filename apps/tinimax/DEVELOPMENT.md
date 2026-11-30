# TINIMAX development gates

## 0.1.0 — foundation (source, not yet device-tested)
- Independent Android application; Kotlin, Android native view layout.
- Media3 primary player; automatic fallback to bundled LibVLC, then VLC software decoding.
- Local SAF picker and MediaStore audio/video selection. No internet permission requested by the app.
- Seek, play/pause, speed selection, A-B repeat, saved position, Media3 resize mode, PiP.
- Android API 26+, compile/target 36. ABI filters arm64-v8a, armeabi-v7a, x86_64.
- The LibVLC AAR is a build-time dependency, not a runtime download. The exact decoder set and native binaries must be checked in the built artifact.
- Approved logo is preserved in BRAND.md; binary artwork still pending in repository.

## Next gates (not implemented)
1. Build and test local files across engines; validate 16 KB ELF alignment, ABI coverage, fallback position, rotation, audio focus and failures.
2. Dedicated music/video library, folder filters, search, queues, favorites, playlists, SD/USB via SAF; background MediaSessionService, notification and Bluetooth controls on both engines.
3. Subtitle selection, sync and styling; audio tracks, delay, equalizer, gestures, mirror, crop, screenshots, sleep timer.
4. Encrypted private vault using Keystore + BiometricPrompt, controlled import/export, safe deletion and Android storage consent.
5. Full localization, widgets, adaptive launcher assets, accessibility, tablet and performance tests.
6. Distribution: inspect transitive permissions, verify upstream licenses and exact corresponding source for bundled native code, patent review, reproducible release, signing outside public repo, AAB and APK.

No paid API or external player. No runtime codec downloads. Online subtitle search/IPTV not included in current offline scope.
