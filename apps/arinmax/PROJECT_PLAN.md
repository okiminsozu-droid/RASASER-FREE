# ARINMAX — development roadmap

## Planned modules
1. Smart cleaning: temporary files, safely identified residual files, empty folders, old APKs, accessible caches and logs.
2. Storage analysis: internal storage, permitted SD/USB volumes, largest files, categories and folder sizes.
3. Exact duplicate detection: file length prefilter, SHA-256, final verification, preserve at least one copy.
4. Gallery review: similar images, blur, dark/bright images, screenshots and burst groups; suggestions only.
5. Social media: accessible user-authorized media folders, no private app database access.
6. Media optimization: JPEG/WebP photos, video and audio transcode; preview, output verification and preserve originals until separate deletion consent.
7. App management: visible installed apps, usage access for last-used data, Android confirmation for uninstall.
8. Battery: reported charge, temperature, voltage and supported measurements; no fake repair or battery boost.
9. Device information: available RAM, architecture, Android version, storage and supported measurements.
10. File manager: search, copy, verified move, rename, share, ZIP.
11. Safe recovery: supported MediaStore trash and restore, exclusions and operation history.
12. Scheduled maintenance: WorkManager best-effort scan and reminders; no unattended deletion of personal files.

## Implementation order
A. Logo, dashboard and independent Android build skeleton.
B. Permission boundaries, storage inventory and safe candidate classification.
C. Exact duplicate engine, gallery and authorized social media scans.
D. Media optimization and file manager.
E. App, battery and device metrics.
F. Recoverable operations, schedules, localization and optional shared promotion.
G. Unit/instrumentation tests, device verification, debug APK, separately secured release signing.

## Engineering candidates
Kotlin, Android SDK, MediaStore, Storage Access Framework, SQLite, SHA-256, pHash/dHash, Laplacian variance, Android Bitmap, MediaCodec / Media3 Transformer, UsageStatsManager, BatteryManager, WorkManager, Android Keystore. Versions and dependencies to be verified before implementation. Candidate technologies are not implemented features.

## Acceptance gates
No fake scan counters; dry-run review; explicit confirmation; no deletion of last duplicate; handle interrupted copy/optimization; scoped storage and permission-denial cases; truthful device metrics; no secret files in public repository. Review current Google Play policies and dependency licenses before publication. Basic app must not depend on network availability.
