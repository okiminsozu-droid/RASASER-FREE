# ARINMAX — Cleaner & Device Care

RaSaSeR APPS & TECHNOLOGY
TR: Cihazın arınsın, gücün yenilensin.
EN: Clean your device, renew its power.

- Independent Android project: apps/arinmax/
- Branch: feature/arinmax-device-care-v1
- Package: com.rasaser.free.arinmax
- Version 0.1.0 / code 1; minSdk 26; targetSdk 36; Java 17, AGP 8.13.0, Gradle 8.13.
- First implementation: local permission setup, six resource locales, real filesystem statistics, MediaStore and local SAF folder inventory, read-only SHA-256 duplicate groups, battery/device details and last seven days of reported app usage.
- No INTERNET permission, network SDK, telemetry, external API, payment, trial or premium lock. All implemented features available to the installer.
- Logo currently a temporary vector; generated final artwork remains to be packaged. No assertion of production readiness.
- Build: gradle --project-dir apps/arinmax --no-daemon :app:assembleDebug :app:testDebugUnitTest

See PROJECT_PLAN.md, SECURITY.md and DEVELOPMENT.md.
