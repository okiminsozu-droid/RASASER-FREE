# ARINMAX — Cleaner & Device Care

RaSaSeR APPS & TECHNOLOGY
TR: Cihazın arınsın, gücün yenilensin.
EN: Clean your device, renew its power.

- Independent Android project: apps/arinmax/
- Branch: feature/arinmax-device-care-v1
- Package: com.rasaser.free.arinmax
- Version 0.20.0 / code 20; minSdk 26; targetSdk 36; Java 17, AGP 8.13.0, Gradle 8.13.
- First implementation: local permission setup, six resource locales, real filesystem statistics, MediaStore and local SAF folder inventory, read-only SHA-256 duplicate groups, battery/device details and last seven days of reported app usage.
- 15-day trial from first launch of v0.2.0; basic media inventory, storage and device/battery data remain available. Duplicate detection, folder scans and usage reports require trial or owner premium. Existing shared RaSaSeR owner promotion uses explicit HTTPS activation only; no code/hash in source, no media transfer, no ads, no payment SDK. Activated premium works offline.
- Original generated logo and icon artwork incorporated as verified optimized WebP derivatives. No assertion of production readiness.
- Build: gradle --project-dir apps/arinmax --no-daemon :app:assembleDebug :app:testDebugUnitTest

See PROJECT_PLAN.md, SECURITY.md and DEVELOPMENT.md.

Stage 3: read-only folder cleanup candidates, reported-empty folder review, individual MediaStore trash/restore with system approval on Android 11+, and latest approved action timestamp. No permanent deletion or automatic duplicate removal.

Stage 4: offline photo review, two-direction difference hashes, brightness and blur hints, screenshot-name hints and bounded local previews. No automatic image removal.

Stage 5: social media review with ten recognized app/folder families, separate MediaStore and SAF sources, category counts and known-size totals, 30-item pagination and individually confirmed recoverable media trash on API 30+. No private chat or cache access.

Stage 6: Android 10+ local JPEG/PNG/WebP still-image compression to JPEG or WebP; quality and maximum resolution controls, verified smaller copy in Pictures/ARINMAX, original preserved, actual size reduction and image comparison. Metadata and quality may be lost; no automatic deletion.

Stage 7: local Media3 Transformer 1.8.0 export of supported single-track video/audio to MP4 H.264/AAC or M4A AAC, three presets, size/duration/track and SHA-256 checks. Originals preserved. Android 10+, up to 30 minutes/2 GiB; HDR and extra tracks excluded. Device testing pending.

Stage 8: local SAF file manager, name search, paginated inventory, verified copy, same-volume provider-supported move/rename, selected-file ZIP, explicit Android share chooser. Source and destination folder grants are user-selected; cloud providers excluded. No overwrite or copy-and-delete move fallback.

Stage 9: opt-in local maintenance with Android JobScheduler, 1/7/30-day approximate intervals, optional notifications, configurable 80/90/95% storage thresholds and latest 30 aggregate reports. Premium expiry stops future automatic scans. No automatic file deletion.

Stage 10: icon-based grouped native dashboard, real storage gauge, visible premium state, all existing module routes, adaptive launcher and six-locale permission progress. First full device-validation candidate; CI and runtime testing pending.

Stage 11: single scan dashboard and tools/settings route, guided permission sequence, unified accessible file and visible app inventory, counts/known sizes, file thumbnails, paginated selection, OS-confirmed media trash/restore/purge, verified ZIP and authorized SAF single-file move, system storage and own stale-export cleanup. Protected caches and inaccessible documents are not directly deleted.

Stage 12: writable local document recovery with durable verified backups before source deletion, separate document and media trash within one center, select-all restore/purge, and same-volume provider move for up to 100 selected files when authorized. Recovery files use storage until permanent purge; app data removal destroys app-private recovery copies.

Stage 14: optional Android all-files special access for automatic shared storage discovery across selected mounted volumes, no mandatory folder picker in first-run setup. Automatically discovered unindexed files are read-only; existing MediaStore and SAF operations unchanged. System-wide cache clearing uses the Android confirmation action; private caches are never accessed directly. Play permission declaration/approval required before release.

Stage 15: verified recovery for directly discovered non-media shared files on Android 11+ with explicit all-files access; automatic ZIP destination Download/ARINMAX on Android 10+ from the main result lists. Direct media mutations remain restricted; move still requires supported SAF authorization. Runtime tests pending.

Stage 19 (0.19.0): optional Shizuku 13.1.5 integration (Apache-2.0 upstream API). Explicit user permission and per-session confirmation; selected visible apps only, current Android user only. Uses a scoped AIDL UserService, recognizes an advertised cache-only command and refuses unsupported builds; no generic command runner exposed, no full app-data clear, no root requirement. Reports OS-accepted, failed and unattempted packages separately from measured cache-size changes. Existing native storage confirmation and own-cache cleaning retained. Shizuku installation/service activation is external; non-root devices require restart after reboot. Widget remains local-only. Six locales, cache policy unit tests. Full build, on-device Shizuku verification and Google Play review pending.
References: https://github.com/RikkaApps/Shizuku-API ; https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/PackageManagerShellCommand.java

Stage 20: Shizuku remote permission probe, Android 14+ native cache action caller identity fix, explicit fallback, manual ordinary own-cache age fix. No physical-device results yet.
