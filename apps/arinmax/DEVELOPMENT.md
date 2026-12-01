# ARINMAX — stage 1, v0.1.0

## User decisions, 1 December 2026
Simple UI; permissions requested via first-launch setup; all implemented functionality local, no network or payment locks; installer controls use; six languages. Earlier common promo plan superseded by strict offline/free rule.

## Implemented source
- Native Android Java dashboard, SDK 36, Android 8+.
- System locale API on Android 13+, local resource context on earlier devices; six complete matching resource tables.
- Media permission bundle (including Android 14 partial visual access); Usage Access settings; read-only local folder SAF grant. Full setup or explicitly limited mode. Android restrictions cannot be bypassed.
- Real StatFs, battery broadcast, ActivityManager memory and Build device details.
- MediaStore inventory per mounted media volume or separate local folder scan. Bounded recursive traversal, cancellation, errors and known-size totals.
- Duplicate candidates by nonzero size and streaming SHA-256; no deletion. Show up to 100 groups/20 members and 50 largest files; counts represent full scan results up to cap.
- Reported last 7 days usage, not inferred unused-app status.
- Unit tests for known digest, distinct content and cancellation; CI debug build, unit tests and permission audit.
- Temporary vector icon, final generated image not yet packaged.
- No runtime Internet permission; Gradle dependencies downloaded at build time only.

## Research references
https://developer.android.com/training/data-storage/manage-all-files
https://support.google.com/googleplay/android-developer/answer/10467955
https://developer.android.com/training/data-storage/shared/documents-files
https://developer.android.com/about/versions/14/changes/partial-photo-video-access
https://developer.android.com/guide/topics/resources/app-languages
https://developer.android.com/reference/android/provider/MediaStore
https://developer.android.com/media/media3/transformer/getting-started
https://developer.android.com/build/releases/agp-8-13-0-release-notes

## Next stages
2. Safe file classifier, empty folder candidates, large files / category summaries, duplicate review, explicit trash/restore where supported.
3. Similar image quality, social media folders and file operations.
4. Offline compression with verified output, retain originals.
5. App management, detailed device metrics, scheduled local maintenance and notifications (permission only when implemented).
6. Full device tests, permissions and license review, final artwork, signed packaging.

CI and actual phone testing pending. No claimed cache-clearing or physical device repair.

## v0.2.0 — owner premium and trial
- v0.1.0 CI build and security workflow passed (ARINMAX run 46618682605). Phone behavior not verified.
- Latest user instruction supersedes the earlier no-premium decision: 15 days from first opening v0.2.0, advanced features disabled on expiry, basic use stays available. Owner promotion lifetime entitlement follows existing RaSaSeR protocol.
- Existing Cloudflare D1 owner_allowed_packages entry for com.rasaser.free.arinmax inserted and verified enabled; other packages unchanged. No actual secret code used in tests.
- Android Keystore HMAC seals trial time and installation-bound receipt. Clock rollback check, no plain code persisted, HTTPS connection explicit user action, no redirect, bounded response, no media/usage data sent. No absolute protection against app-data reset/reinstall/root.
- Basic storage/media/device metrics free; duplicate and selected-folder scans plus app usage are gated at entry and during/result delivery. Future advanced modules must use the same entitlement policy; recovery remains accessible.
- 12 new premium labels in six locales; trial boundary unit tests. INTERNET added solely for promo activation; restricted permission audit retained. No real purchase/billing implementation.
- Remaining development: safe candidate classifier, recoverable actions and remaining modules. v0.2.0 CI/phone activation tests pending.

## v0.3.0 — safe cleanup review and recoverable media operations
- v0.2.0 build and security checks passed (46619703749, 46619703798); real activation not tested.
- Selected local folder scan classifies temporary-name, log, APK, large (100 MiB+) and other files. Reported-empty folders are review hints, not deletion candidates. Categories mutually exclusive; preview bounded. No claims about actual app ownership, private caches or whether a file is unused. No automatic deletion.
- Premium media review offers individually selected Android 11+ MediaStore trash operation only; rechecks URI, name, size, trash state and favorite flag before the OS request. No permanent-delete fallback, no duplicate-group delete, no unsupported SAF folder delete. Trash may not immediately free storage. Free recovery lists accessible trashed media and requests system restore; OS expiry/provider limits apply. Last system-approved action timestamp/type recorded locally, no file names stored in history.
- Premium checks preserved before advanced scans and trash requests. Restore available after expiry. Native Back navigates from module screens to dashboard.
- 19 new UI strings in each of six languages; classification tests. No new permissions or endpoints.
- Remaining: real device checks (including rotation during system consent, denial, favorite files, restored media), full action history, protected user-selected folders, duplicate re-verification before removal, gallery similarity, file operations and compression. CI pending.
- Reference: https://developer.android.com/reference/android/provider/MediaStore#createTrashRequest(android.content.ContentResolver,java.util.Collection,boolean) ; https://developer.android.com/training/data-storage/shared/media

## v0.4.0 — offline photo analysis
- v0.3.0 build and security checks succeeded (46620920978, 46620920926).
- New PhotoMetrics and PhotoScan modules: reduced-size decoding with ImageDecoder on API 28+, BitmapFactory sampled decoding on API 26–27; 256px analysis input and 64px luminance grid; two 64-bit direction hashes, RGB/brightness/aspect checks; flat images excluded from similarity grouping. Representative-based non-transitive groups. Exposure heuristics and Laplacian variance for possible blur; screenshot names are hints only.
- Limit 2,000 photos per scan, explicit partial notice, background analysis and cancellation. Bounded preview up to 768px, no file writes, image upload or new permissions. API 26–27 EXIF orientation normalization not implemented; animated GIF and SVG skipped. Other animated formats may be analyzed by first frame. Thresholds need real-world calibration; intentional lighting/blur can be flagged. No burst detection yet.
- Premium access checked on entry, during analysis, on result and preview. Nine UI strings added in six locales. Unit tests for synthetic exposure, flat images, hash similarity, aspect and sharp/soft patterns. CI pending; real-device photo tests remain pending.
- Next: accessible social-media folder classification, safe file manager and verified copy, then compression engines.
- Android references: https://developer.android.com/reference/android/graphics/ImageDecoder ; https://developer.android.com/topic/performance/graphics/load-bitmap

## v0.5.0 — local social media review
- v0.4.0 CI and security workflows succeeded (46625533766, 46625533928).
- Recognizes folder/package-path hints for WhatsApp, WhatsApp Business, Telegram, Instagram, Facebook, Messenger, TikTok, Signal, Viber and Snapchat. Exact path segments; excludes Android/data, Android/obb and similar-name false prefixes. Folder naming is not proof of ownership or app presence; OEM/app folder variations may not match.
- Android 10+: MediaStore relative paths for accessible images, video, audio. Android 8+: optional selected local SAF tree; document folder hints use external-storage document IDs. Scan sources are separate to avoid double-counting. SAF documents and other files remain read-only; no protected chats/cache inspection. Existing 50,000-entry cap, cancellation, known-size totals and skipped/unmatched notices. Categories and 30-file page navigation.
- Premium checks at entry, during scanning, results, page navigation and individual trash confirmation. Only MediaStore media on Android 11+ may be moved to system trash using existing confirmation/protection. No auto or permanent deletion; restore remains free. No new permissions, endpoint or SDK.
- Twelve UI labels in six languages; classifier tests for valid and false-prefix paths, document paths and kinds. CI/device verification pending. Real app folder coverage and OS-specific consent remain to be tested.
- References: https://developer.android.com/training/data-storage/shared/media ; https://developer.android.com/training/data-storage/shared/documents-files ; https://developer.android.com/about/versions/11/privacy/storage
- Next: offline photo compression, verified output and preservation of originals, then video/audio and file operations.

## v0.6.0 — offline photo compression
- Android 10+ MediaStore output with IS_PENDING, primary shared Pictures/ARINMAX folder and unique names. Read-only source, supported still JPEG/PNG/WebP, reject animations and JPEG alpha. Native ImageDecoder and Bitmap, sRGB output; maximum long edge presets 3072/2048/1280 px, no upscaling, 90/75/55 encoder settings (not percentages of retained image quality). WebP lossy on API 30+, legacy WebP on API 29. No network or new permissions.
- Temporary private cache file, verify dimensions and sampled decoding, require smaller output, copy and verify SHA-256 before publication; delete only own unpublished failed output. Preserve original and disclose that creating a copy alone does not free storage. Lossy encoding may remove metadata, HDR and location. Single photo at a time, 30-item selection pagination, original/output previews after save, premium entry/result/action guards and cancellation checkpoints. System codec work may not stop immediately on cancellation; completed published output remains.
- Unit tests for fit, saving calculation and supported formats; 21 new labels in six languages. Actual device compression, transparency, EXIF handling, OEM provider behavior and cancellation require verification. Next: offline video and audio compression, then file manager and maintenance.
- References: https://developer.android.com/training/data-storage/shared/media ; https://developer.android.com/reference/android/graphics/ImageDecoder ; https://developer.android.com/topic/performance/graphics/load-bitmap.html

## v0.7.0 — local video and audio compression
- v0.6.0 Android build, unit tests and security workflow passed (46627434374, 46627434334), including social and photo sources; prior v0.5.0 Maven 429 dependency failure resolved by subsequent successful build.
- Pinned Media3 Transformer/effect 1.8.0 (Apache 2.0, full transitive notices review pending); confirmed tagged encoder and diagnostics APIs. Explicit local MediaStore content URIs, no new network behavior; platform editing diagnostics disabled. H.264/AAC MP4 and AAC M4A, three requested bitrate presets, video longest-edge target 1920/1280/854 without deliberate upscaling; encoder fallback may vary. Audio targets 128/96/64 kb/s. Runs in dedicated looper with worker cancellation and timeout; no guarantee of immediate codec cancellation. Android 10+; limit 30 minutes and 2 GiB, reject HDR and extra/multiple audio/video tracks.
- Verify original metadata, nonempty tracks, smaller output, expected track codecs/count and duration tolerance, copy hash before MediaStore publication. No source writes/deletion; failed own pending output cleaned best-effort. Saved media in Movies/ARINMAX or Music/ARINMAX; quality/metadata may change. No claim of full frame-by-frame playback validation. Six locales, 10 new labels and unit tests for duration/size/preset policy. CI and real device codec tests pending.
- References: https://developer.android.com/media/media3/transformer/transformations ; https://github.com/androidx/media/tree/1.8.0/libraries/transformer ; https://developer.android.com/training/data-storage/shared/media
- Next: local file management with safe copy/rename/archive; then scheduled maintenance and final UI, device tests.

## v0.8.0 — local file manager
- v0.7.0 Android build/unit tests and security checks passed (46628263411, 46628263340); actual AV codec/device tests pending.
- Separate Storage Access Framework picker for source and writable destination, restricted to Android local external-storage provider. Temporary grants for this module, not persisted by ARINMAX. Recursive bounded inventory, filename search, alphabetical sorting, pagination and multi-file ZIP selection across pages. Read-only source supports copy/ZIP/share. No arbitrary filesystem permission or new network access.
- New copies use unique names; stream exact known length, check original metadata/modified time and SHA-256 of original and output, verify output length. ZIP up to 100 files/512 MiB total with sanitized unique flat entry names, private temporary archive, per-entry digest validation and output hash/size check. No originals deleted, failure cleanup of newly created destination best-effort.
- Native provider rename/move only with write permission, declared support, conflict check and pre/post content verification. Move limited to same volume; no copy-delete fallback. Original path changes; provider failure or a post-mutation verification error can require checking both locations. No automatic rollback promised. Individual copy/move/rename cap 2 GiB known size. Provider may adjust resulting filename. No folder mutation or ZIP extraction in this stage.
- Explicit Android share chooser with user-confirmed warning that receiving app can transfer content externally; ARINMAX itself does not upload. Premium checks at entry and before writes; no recurring tasks. 27 labels per locale, filename/path policy unit tests. CI/device SAF verification pending.
- References: https://developer.android.com/training/data-storage/shared/documents-files ; https://developer.android.com/reference/android/provider/DocumentsContract
- Next: scheduled maintenance, final approved brand asset and dashboard/permission UX, comprehensive device testing and APK.

## v0.9.0 — automatic local maintenance
- v0.8.0 Android build/unit tests and security checks passed (46629324960, 46629324932); actual SAF operation tests remain pending.
- Native JobScheduler/JobService with persisted periodic job and battery-not-low constraint; no additional dependency, exact alarm, foreground service or network constraint. Off by default; opt-in 1/7/30-day approximate intervals. OS may delay/stop jobs; force-stop/reboot/OEM restrictions require device verification. RECEIVE_BOOT_COMPLETED enables job persistence, not a custom boot receiver. POST_NOTIFICATIONS requested in initial permission center and maintenance settings; optional. Notification channel and system permission respected.
- Storage usage from StatFs; read-only accessible MediaStore inventory, partial coverage and unknown sizes disclosed. No duplicate hashing, private app data, scheduled compression or deletion. Configurable 80/90/95% storage warning, notification after scheduled scan, only when permitted/enabled. History stores up to 30 local aggregate reports, no file paths/identifiers; manual scan and clear-history available. Reading/clearing history and disabling schedule remain free. Premium required to schedule and scan, checked in job before/after read; expired schedules cancelled on app resume or next job, no automatic deletion or scanning after entitlement expires. Cancellation/revision guard and system job permission.
- 31 UI strings in six locales; interval/threshold/percent unit tests. New CI and real device scheduled-job/notifications/reboot tests pending. Next: approved logo and simple final icon dashboard, then device tests and test APK.
- References: https://developer.android.com/reference/android/app/job/JobInfo.Builder ; https://developer.android.com/reference/android/app/job/JobService ; https://developer.android.com/develop/ui/views/notifications/notification-permission

## v0.10.0 — branded dashboard and launcher
- v0.9.0 Android build/unit tests and security workflows passed (46630385921, 46630385830); automatic maintenance still needs actual device tests.
- Reused previous generated square icon and horizontal wordmark. Optimized opaque WebP derivatives, Git blob SHA verified against local image bytes (f0bf1e3f5a432a8c21923419725149e96a688e0d and b2f015710fc240309d93dc33d57b1f4b0901ac8c). Adaptive launcher foreground inset and fallback artwork. Original high-resolution PNGs not embedded; store assets not yet packaged.
- Native grouped dashboard: real StatFs circular indicator and text, direct basic scan, premium status action, cleaning/media/device/settings sections and all 17 existing module routes plus language control. Responsive 1/2/3/4-column layout with text labels and 104dp minimum tile height; larger fonts reduce columns. Five new labels in all six languages. Permission center shows 3 required setup items and separate optional notification access; no OS permission bypass.
- Existing engines, package ID, entitlement secrets, backend configuration, permission types and other apps unchanged. CI and actual Android UI/codec/storage testing pending. Next stage: full device validation, permission denial and expiry scenarios, APK build and distribution, defect fixes. Remaining limitations: no unsupported private app-cache access, complete burst detection, permanent auto-deletion, cross-volume move, ZIP extraction or full unrestricted file access.
- References: https://developer.android.com/develop/ui/compose/system/icon_design_adaptive ; https://developer.android.com/guide/topics/ui/accessibility/views/apps-views

## v0.11.0 — user handset feedback and unified results
- User screenshots show Turkish first-run dashboard, 4,770 accessible media rows / 3.94 GB, no reported query errors, real storage gauge at 77%, and social source choice. Read-only flat list and crowded dashboard are UX issues, not proof that all device data was scanned.
- Simplified home with Tara/Scan, storage and small settings/premium routes. Existing tools remain in settings. Single permission initiation advances media, usage, local folder and optional notification OS screens; Android still requires separate approvals, and denial remains possible. Write access requested only for chosen local tree. No broad storage or package query permission.
- Unified MediaStore+selected SAF inventory, folder grouping, known-size totals, photo/video/audio/document/other categories, visible launcher apps with optional StorageStats and actual icons. No claim of all installed packages or protected data; app sizes are separate, not added to media totals. Paths deduplicate shared media across providers where available; older Android keeps sources disjoint. Bounded 50k rows.
- File checkboxes, select-all across pagination, asynchronous thumbnails, 500-item batches of system-confirmed MediaStore trash/restore/permanent delete with metadata and favorite checks. Each batch requires Android approval; cancel stops future batches. Unsupported documents are skipped and identified in result; app management opens system details. Document/SAF recoverable deletion and media move not yet implemented. Single writable SAF move only, ZIP supports readable media and SAF with existing limits. No destructive fallback. Existing premium rules retained: advanced write/clean operations require entitlement, trash recovery/purge accessible.
- Quick clean lists temporary-name/log candidates, no preselected personal data. Explicit stale ARINMAX export-cache cleanup only; protected app cache cleaning delegated to system storage/app settings. Direct all-app cache clearance requires broad access and isn't included. No hidden bypass. Added launcher visibility query. All six locales updated. CI/runtime tests pending.
- References: https://developer.android.com/training/data-storage/shared/media ; https://developer.android.com/reference/android/provider/MediaStore ; https://developer.android.com/reference/android/os/storage/StorageManager ; https://developer.android.com/training/package-visibility/declaring

## v0.12.0 — recoverable documents and multi-file move
- v0.11.0 Android and security workflows passed (46638098959, 46638099035). User's screenshot validates previous v0.10.0 basic scanning on a real device, not all modules.
- New DocumentTrash: only writable persisted local SAF trees and supported file deletion. Copy into app-private filesDir, exact byte count, sync, SHA-256 re-read of both source and backup, durable AtomicFile journal before source deletion. Interruption after journal retains recovery copy; prepared state is disclosed. Restore verifies backup and new file before removing backup; no overwrite. Explicit separate purge. No automatic cleanup of unjournaled backups; uninstall/clear app data removes private recovery data. Restore requires original tree write grant, no automatic replacement of existing original. 2 GiB/file and 5,000 recovery entries; requires temporary available capacity. Actual device and crash-recovery tests pending.
- Media and document recovery available from one trash center, distinct lists. System media operations use Android 11+ consent; local documents may be processed on supported older Android versions. Batch move up to 100 selected files and 2 GiB total, only authorized same-volume SAF provider moves; matched media files can use exact-case local tree alias with matching size/name, other media moves unavailable. No forced uninstall, all-app cache bypass or auto-deletion. Visible app rows open Android details. Existing advanced modules remain in settings. Six locale catalogs updated; validation pending.

- Follow-up v0.12.0: keep user-selected persistent local tree grants for multiple folders, scan deduplication across overlapping trees; original tree grant retained for document restore. Source write permission checked per selected file. Home scan-only main action with compact settings shortcut; select-all state tracks individual selections; cancelled/unprocessed bulk requests included in skipped count. OS scope restrictions remain.

- Final feedback refinements: all-accessible-files list and app checkbox selection with system app-detail management, known cache totals, guided folder picker launch failure handling, updated disposable emulator smoke for scan-first dashboard. App uninstall/cache clearing is not simulated as file trash. No changes to other apps or promo server.

## v0.13.0 — scan-first storage dashboard
- Keep unified results in the Activity and retain over configuration changes; back navigation renders cached results on the home dashboard rather than requiring a new scan. No persistent scan inventory after process death. Rescan remains necessary to reflect external changes or explicit source changes. Existing destructive actions still revalidate sources.
- Phone and removable USB/SD choices; Android reports mounted removable volume UUIDs and descriptions, but does not reliably classify USB vs SD, so users assign the mounted volume to the desired card. Filter MediaStore and SAF by selected volume; documents require folder access. Older Android has less precise MediaStore volume isolation. No broad storage permission added. Fix persistable write grant in folder picker. Categories and visible app/cache counts on home; settings includes trial and promo action. Raised gradients, rounded corners, icons and row cards. Cache selection opens official storage settings; no claim of automatic third-party cache clearing. Six locales, existing motors preserved. CI/device test pending.

- Follow-up: retain scanned source scope with the result, two-column adaptive result cards, known cache counts, no misleading zero when stats are unavailable, compact settings screen, premium checks for cache cleanup, smoke check for returning to existing scan results. Removable source tests and real device verification pending.

## v0.14.0 — automatic shared storage discovery and cache action
- v0.13.0 build/unit tests/security passed (46649295630, 46649295653). User requests no mandatory folder picker and in-app cache workflow. Add optional MANAGE_EXTERNAL_STORAGE for core file-management discovery on Android 11+; explicit disclosure and Android user consent required. This is a deliberate expanded permission, not a bypass. Release requires Play all-files declaration and approval; retain narrow-access fallback. No QUERY_ALL_PACKAGES, root, accessibility or private directory access.
- SharedStorage reads mounted selected volume roots with canonical-path boundary checks, no symlink traversal, skips Android/data, obb, sandbox and trashed/pending filenames; bounded enumeration with cancellation and de-duplication against existing MediaStore/SAF rows. Direct-only discoveries are explicitly read-only; existing provider-backed trash/restore/move/ZIP unchanged. No new destructive direct file path operations. Single mounted removable volume assigns without extra choice; multiple volumes still use Android-reported description/UUID because USB/SD classification is not reliable. Android <11 retains narrow media access; user-selected write destinations remain necessary in existing SAF tools.
- In-app own stale export cache cleanup across app-owned cache dirs. Selected other-app caches cannot be directly removed; all-system action uses StorageManager.ACTION_CLEAR_APP_CACHE (Android 11+, all-files grant) with explicit disclosure that it affects the device, separate Android confirmation and result handling. No generic storage-settings redirect for cache screen. After OS result, refresh scan; never claim reclaimed bytes without measuring. Six locale labels; dedicated APK audit allows only newly documented all-files permission, other prohibited permissions remain checked. CI and device tests pending.
- References: https://developer.android.com/training/data-storage/manage-all-files ; https://developer.android.com/reference/android/os/storage/StorageManager#ACTION_CLEAR_APP_CACHE ; https://support.google.com/googleplay/android-developer/answer/10467955

## v0.15.0 — direct document recovery and automatic ZIP
- v0.14.0 Android/unit tests and security passed (46653448314, 46653448390).
- Direct non-media shared files: canonical root/path validation, excluded private trees, known size, regular single-link file identity and metadata checks, double digest verification, synced backup and AtomicFile journal before source deletion. Uses existing document recycle UI and limits. Restore exclusively creates original name, verifies output and retains backup on failure; partial restore may require manual removal before retry. External concurrent modification cannot be fully prevented. No direct media deletion (preserves existing MediaStore protection). Direct path move not implemented; authorized SAF move retained. No new permission or network dependency. Recovery copies remain app-private and occupy space until purged; do not uninstall before restoration.
- ZIP reads validated direct inputs alongside existing provider-backed inputs; main result-list ZIP on API 29+ saves to Download/ARINMAX via pending MediaStore Downloads entry, checks every archive entry and output hash/size before publication. Originals preserved; previous SAF ZIP destination remains available in file manager. Limits 100 files/512 MiB. Real-device verification including USB/SD, cache confirmation, recovery interruption and all-files permission still pending. CI pending.
