# BASİR TV — Android 0.1.0

Native Android foundation and Media3 playback proof of concept. The existing ../index.html remains unchanged.

- Kotlin + Jetpack Compose, Android SDK 26+, JDK 17, compile SDK 36.
- Media3 1.8.0 (HLS, DASH, compatible progressive streams).
- HTTPS only; adaptive streaming, real decoded video dimensions, bounded retries and optional authorized fallback address.
- No account, analytics, or signing secrets. User enters an authorized stream URL in the native test screen.
- This is not the final UI, not a verified global channel catalog, and not a release build.
- Build with Android Studio or Gradle 8.11.1: gradle :app:assembleDebug. Install Android SDK 36 first. No wrapper binaries or release key committed.
- Physical device tests, full-screen experience, Android TV launcher, logo/icon integration, country and channel data, favorites, and six-language UI remain pending.
- No guaranteed uninterrupted service or HD where the source does not provide it.
