# TINIMAX development gates

## 0.1.0 — foundation (source, not yet device-tested)
- Independent Android application; Kotlin, Android native view layout.
- Media3 primary player; automatic fallback to bundled LibVLC, then VLC software decoding.
- Local SAF picker and MediaStore audio/video selection. No internet permission requested by the app.
- Seek, play/pause, speed selection, A-B repeat, saved position, Media3 resize mode, PiP.
- Android API 26+, compile/target 36. ABI filters arm64-v8a, armeabi-v7a, x86_64.
- The LibVLC AAR is a build-time dependency, not a runtime download. The exact decoder set and native binaries must be checked in the built artifact.
- Approved logo is preserved in BRAND.md; binary artwork still pending in repository.

## 0.2.0 — local media library (source implemented; build and device validation pending)
- Separate audio/video views, background MediaStore scanning, search and folder filters, file duration.
- Engine-neutral queue: next/previous, automatic advance, shuffle, repeat one/all/off.
- Persistent local favorites and named playlists; adding entries and deleting lists.
- Basic system bar insets, Media3 audio focus and noisy-output handling, resume position fixes.
- Four queue unit tests, CI APK inventory, 64-bit ELF segment alignment, ZIP alignment and merged INTERNET permission checks. Tests not yet confirmed passing.
- LibVLC remains pinned at 3.7.5 pending native compatibility verification.

## Next gates (remaining work)
1. Build and test local files across engines; validate 16 KB ELF alignment, ABI coverage, fallback position, rotation, audio focus and failures.
2. Validate the local library and queue on devices; refine playlist editing, SD/USB access; implement background playback service, notification and Bluetooth controls on both engines.
3. Subtitle selection, sync and styling; audio tracks, delay, equalizer, gestures, mirror, crop, screenshots, sleep timer.
4. Encrypted private vault using Keystore + BiometricPrompt, controlled import/export, safe deletion and Android storage consent.
5. Full localization, widgets, adaptive launcher assets, accessibility, tablet and performance tests.
6. Distribution: inspect transitive permissions, verify upstream licenses and exact corresponding source for bundled native code, patent review, reproducible release, signing outside public repo, AAB and APK.

No paid API or external player. No runtime codec downloads. Online subtitle search/IPTV not included in current offline scope.
