# ARINMAX Shizuku device validation — 0.20.0

Do not use personal apps for first validation. Use a disposable test app with known cache files and a distinct persistent-data sentinel, and back up the test device. Never reset user data to recover a cache failure.

| Order | Scenario | Expected |
|---|---|---|
| 1 | CI build / unit tests / permission audit | Pass, installable signed debug APK |
| 2 | Shizuku absent, stopped or API <13 | Clear explanation; no privileged mutation |
| 3 | Permission denied / revoked | No cache operation; no silent retry |
| 4 | Android 8–12 or missing cache-only capability | No privileged mutation; native settings fallback |
| 5 | Android 13–16+ supported build, disposable app | Cache reduced; data sentinel and login state intact |
| 6 | Select only one of two disposable apps | Other app cache/data unchanged |
| 7 | Select multiple disposable apps | Each status reported; no unselected apps changed |
| 8 | Secondary user or work profile | Current authorized user only; no cross-profile deletion |
| 9 | Binder caller mismatch | Rejected without executing command |
| 10 | Disconnect, timeout, reboot | Stop remaining batch; show failure or unattempted counts; explicit restart/permission as needed |
| 11 | Usage access denied | Unknown cache sizes, never claim fabricated bytes |
| 12 | Trial expired / activity destroyed | No new cleanup after authorization or lifecycle cancellation |
| 13 | Native and widget paths | Existing own-cache and OS-approved flow unaffected |

Record model, OS/build, Shizuku version, permission state, before/after sizes, sentinel hash and package result. Cache can regenerate; OS acceptance is not proof of zero bytes. Test Vivo, Samsung, Xiaomi and AOSP/Pixel where available. Device testing and Play policy review are pending. No production release until results reviewed.

Additional 0.20.0 gates: deny remote INTERNAL_DELETE_CACHE_FILES on shell-mode Shizuku; verify no cache command runs and result offers explicit native fallback. Test Android 14/15+ caller identity with granted all-files permission and native user confirmation. Verify fresh ordinary ARINMAX cache removal, active export preservation, widget age gate, selected-app isolation and unchanged persistent-data sentinel. Do not treat fallback launch or a CI pass as proof of cleanup.
