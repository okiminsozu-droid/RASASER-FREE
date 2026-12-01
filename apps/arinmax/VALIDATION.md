# ARINMAX v0.10.0 — validation record

Source: b80d3fe3100894142dfe179fbaf2b8c64fe95f1f
Version code: 10. Package: com.rasaser.free.arinmax. Min API 26, target API 36.

## Verified 2026-12-01
- Android build, unit tests, all six 196-key language catalogs, APK signature and restricted permission audit passed, run 46631989150.
- FREE security and structure check passed, run 46631989286.
- Artifact 15480165429, ARINMAX-debug.zip, SHA-256 81f1ba0ead1561294e48a562f65108c697e8787500a52a8ea5dca0ee36bd23ed; verified downloaded ZIP and CRC. Extracted APK 4,469,379 bytes, SHA-256 9afab00fcab0b8c2352e5a1c25c35272be141e7fe71411b72a0423acc1907d44.
- Debug signature only, not Play release signing. Bundled brand resources and DEX confirmed in APK. Media3 contributes ACCESS_NETWORK_STATE in merged manifest; INTERNET retained only for explicit owner redemption in app-owned code. No broad file, location or microphone permissions in audited APK.
- CI emitted dependency/toolchain deprecation warnings, not build failures.

## Emulator smoke (new workflow, not yet verified)
Fresh install, permission screen, limited access, trial, dashboard, device screen, premium dialog, maintenance, language switch, relaunch persistence, crash logs. No production secrets or personal files used. Separate workflow does not change runtime sources or already verified APK. Emulator runner API 35, source rebuilt on runner.

## Remaining manual acceptance tests
1. Android 8–9: media permissions, partial mode, correct unsupported feature messages.
2. Android 10–16: full and limited media access, revoke permission while scanning; notification denial and later grant.
3. Six locales including RTL Arabic, long translations, small and large font sizes, navigation and rotation.
4. Seed known media, duplicates and misleading names; verify actual sizes, hashes, image quality heuristics, folder scope, cancellation.
5. Android 11+ trash/restore, refusal, favorite protection, OS expiry; never test on sole personal originals.
6. Photo JPEG/WebP alpha/orientation, H.264/AAC/M4A exports; compare actual playback, size, duration and output integrity on real codecs.
7. File manager copy/ZIP/rename/move on authorized test folders, conflicts, interruption, SD/USB where present; source remains for copy/ZIP.
8. Maintenance history, scheduling constraints, notification and reboot, stopping schedule on entitlement expiry.
9. Trial day boundaries tested as pure logic; on disposable device verify local entitlement lifecycle and clock rollback. Shared owner code entered privately by owner; no real code in GitHub tests. Verify activation online and premium offline afterward. No production payment integration yet.
10. End-to-end actual device tests and store compliance review before release. No claim of production readiness.

## Known boundaries
No private application-cache bypass, permanent deletion, or unsupported cross-volume moves. Photo analysis capped 2,000, AV 30 min/2 GiB, ZIP 100/512 MiB. Advanced features coded but actual handset behavior remains pending.
