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

## 0.3.0 — persistent dual-engine playback (source implemented; build/device verification pending)
- A single started/bound foreground media service owns Media3 and LibVLC, independent of Activity lifetime.
- Platform MediaSession and notification actions for play/pause, previous/next, seek (session) and stop; Bluetooth/media keys via the Android session.
- Shared audio focus, noisy-output pause, conditional partial wake lock, periodic playback-position saves, 10-minute paused cleanup.
- Sleep timer: off, 5/10/15/30/45/60/90/120 minutes; elapsed-realtime deadline, pause on expiry.
- No network permission: remove any transitive INTERNET permission in the merged manifest.
- CI run 14 failed before compilation: sdkmanager absent. Run 16 failed because setup-android requested obsolete "tools" package. Workflow now requests explicit platform-tools, API 36 and build-tools 35.0.0; rerun result pending.
- Device acceptance: verify both engines with local audio and video while screen is off, background app, return to foreground, PiP, wired/Bluetooth disconnect, incoming audio focus loss, notification and lock screen controls, sleep timer, seek and queue after background transitions. No results claimed until tested.

## 0.3.0 CI verification
- PR run 31 (46496380832) succeeded: debug APK, unit test task, native ABI inventory, 64-bit ELF alignment, ZIP alignment and no INTERNET permission checks. Device playback tests are still pending.

## 0.4.0 — video controls (source implemented; latest build and device verification pending)
- Video touch overlay: left vertical brightness, right vertical media volume, horizontal seek preview/commit, double tap ±10 seconds, pinch zoom 1–4x.
- Fit, crop, fill, 16:9 and 4:3 modes; Media3 TextureView and VLC native scaling.
- Fullscreen, screen lock with separate unlock, night shade, mirror, mute, portrait/landscape/auto.
- Save raw displayed video frame as PNG through system document picker; no broad storage permission. Capture can fail for protected content, unavailable surface or audio-only files. It does not include overlays or subtitle composition.
- Media3 uses TextureView for transforms; VLC retains its separate subtitle SurfaceView. Mirror/zoom, subtitle interaction and background view reattachment must be tested on physical devices. Orientation policy may be overridden on large-screen Android 16 devices.
- Device acceptance: both engines, every gesture, lock/unlock/back, seek bounds, orientation, aspect ratio, capture success/cancel, night/mute, PiP and return from background.

## 0.4.0 CI verification
- PR run 42 (46497249488) succeeded: build, unit tests, native engine checks, APK artifact. Physical device validation remains outstanding.

## 0.5.0 — sound control (source implemented; build/device verification pending)
- Persistent ten-band control curve (31 Hz to 16 kHz), ±12 dB; logarithmic interpolation to native engine bands, gain headroom.
- Nine local presets: Flat, Rock, Pop, Jazz, Classical, Bass, Vocal, Cinema, Electronic. Save/load/delete custom profiles.
- Media3: per-audio-session Android Equalizer, BassBoost and Virtualizer when available; rebind on session change. Actual native EQ band count may be lower than UI's ten; device-dependent effects are reported. VLC: native equalizer, bass/treble shaping; spatial effect explicitly unavailable in this stage.
- Audio track selection for both engines. Audio delay ±5000 ms, 50 ms increments; nonzero delay switches from Media3 to VLC. Requires physical verification, including track and position preservation across switching.
- No external services, codec downloads or internet permission.
- Acceptance: sound profiles across engine changes and service recreation, unsupported device effects, clipping/volume, Bluetooth, track selection, delay reset on new media, pause/resume and background.
 
## 0.5.0 CI repair
- PR run 55 (46497918160) failed at Kotlin compilation: LibVLC Equalizer has no release() method. Invalid call removed in 26b5cce. Fresh build result pending.

## 0.6.0 — local subtitles (source implemented; build and physical device verification pending)
- Embedded text-track selection/off for Media3 and LibVLC. Local SRT/VTT through Media3, native ASS/SSA via LibVLC; VLC also receives external subtitles on fallback.
- External subtitle file picker, bounded 8 MiB cache import, UTF-8/UTF-16 BOM and Windows-1254 fallback. Other legacy encodings are not auto-detected.
- Filename matching (exact base or language suffix) inside user-authorized folder via Storage Access Framework; no broad storage access. User invokes match from CC menu.
- Subtitle delay ±10 s at 50 ms steps; nonzero adjustment uses LibVLC. Native VLC timing and embedded-track selection need device validation.
- Persistent Media3 text subtitle color, size, font, background and bottom padding; optional embedded style override. LibVLC maintains native ASS/SSA styles; no cross-engine style parity claimed.
- Unit tests for filename matching and Turkish text encoding. Test results not yet verified.
- No online search/download and no network permission. Verify format compatibility, subtitle changes while paused, engine switches, local provider access and correct rendering on real devices.

## 0.6.0 CI verification
- PR run 68 (46498676505) succeeded for v0.6.0, including the prior EQ API repair, unit tests and native APK checks. Physical playback tests remain pending.

## 0.7.0 — encrypted private vault (source implemented; build/device/security verification pending)
- AES-256-GCM encrypted data in 256 KiB authenticated chunks with independent random nonces; encrypted filenames, MIME and sizes; UUID filenames, app-private storage; associated data binds each chunk to its file and index.
- Random vault master key, PIN-derived PBKDF2-HMAC-SHA256 (600,000 rounds, random salt), additional device Keystore envelope; 6–12 digit PIN, confirmation and increasing retry delay. PIN recovery is not implemented.
- Optional Android 9+ strong biometric CryptoObject wrap with authentication-bound Keystore key; enrollment changes may invalidate biometric key; PIN fallback. No biometric data stored.
- Non-exported read-only ContentProvider with seekable proxy file descriptors, decrypting authenticated chunks on demand without a plaintext media cache. Validate both players, seek and device compatibility before claiming support.
- User-authorized import copies and export, deletion with confirmation. Source originals are deliberately retained; import does not hide/delete the source automatically. Export creates a visible unencrypted copy; cancelled/failed export may leave a partial destination. No claim of secure physical erase on flash.
- App background lock and explicit lock; private playback stops, master key cleared on lock; FLAG_SECURE, no private snapshots/PiP/favorites/playlists/position history, generic notification title. Screen/biometric lifecycle and decoder buffering still require physical verification.
- Unit test cases for encryption roundtrip, nonce differences, ciphertext tampering, wrong key and associated data. No independent security audit; do not rely on vault for critical files before validation.
- Acceptance: wrong PIN, biometric setup/unlock/invalidation, large file and seek, lock during read/import/export, app process death, corrupt data, source retention, export cancellation, privacy in notification/recents, both engines.

## 0.7.0 CI verification
- PR run 81 (46576720303) completed successfully for the initial v0.7.0 code, with debug build and native APK checks. Final vault test commit verification and physical/security validation remain separate.

## 0.8.0 — scoped file management (source implemented; build/device verification pending)
- Local library sorts by name, modification date, size and duration; long-press file actions and active media actions.
- User-authorized SAF folder browser for internal storage, removable SD and USB when exposed by Android's document provider. No all-files permission.
- Technical metadata via MediaMetadataRetriever and MediaExtractor: duration, dimensions, rotation, bit rate, track MIME, frame/sample rates and channels when available. Unsupported formats may have partial metadata.
- Share with temporary URI permission. Rename and delete via writable SAF documents or MediaStore, using system confirmation when required. Older Android devices may need writable document access. Private vault files excluded.
- Copy through a newly created document; stream SHA-256 and reread destination for verification. Move requires separate confirmation to delete the source only after verification. Source remains if delete is refused or fails; verify source was not externally modified before deleting. Providers may restrict operations. No guarantee of secure erase.
- Remap saved favorites, playlists and in-memory queue references after successful operations. Unit tests for filename restrictions and queue remapping.
- Device acceptance: SD/USB availability, read-only provider, same-folder copy, storage exhaustion, cancellation, sharing, rename/delete consent, revoked permissions, active playback and URI reference remapping.

## 0.8.0 CI verification
- PR run 103 (46577291531) completed successfully for v0.8.0, including unit tests, bundled native checks and offline manifest validation. Physical device checks remain pending.

## 0.9.0 — home-screen widgets (source implemented; build and launcher verification pending)
- Four AppWidgetProvider entries: nominal 1×1, 2×2, 4×1, 4×2 launcher grid footprints, with resizable RemoteViews. Actual dimensions are launcher-dependent.
- 1×1 toggle; larger widgets add title, artwork, state, previous/next and play/pause. Idle controls launch TINIMAX to select media; active controls use explicit immutable service PendingIntents shared by both playback engines. No automatic last-track restoration after process death in this stage.
- Embedded artwork extraction on worker thread, sampled to 256px, fallback play glyph; no external image service. Stale artwork generation guarded against track changes.
- Three global themes (black, neon, translucent), selected in app and applied to all widgets. Turkish/English widget labels; remaining translations next.
- Private vault URI/title/artwork excluded; private playback ignores stale widget service actions. Widget displays idle state during private playback.
- No scheduled polling or network permissions; state-driven updates. Launcher may cache views after abnormal process death until a refresh.
- Acceptance: each size on multiple launchers, resize, add/remove while playing, idle launch, both engines, artwork changes, lock/private mode, service stop and process death; test all control targets.

## 0.9.0 CI verification
- PR run 128 (46578538335) completed successfully: debug APK, automated unit tests, native engine inventory/alignment and offline permission checks. Launcher/device validation remains outstanding.

## 0.10.0 — six-language user interface (source implemented; build and language review pending)
- Bundled UTF-8 translation catalogue: 238 keys with Turkish, English, German, Spanish, Arabic and Japanese text. System language or explicit application-only choice persisted locally; English fallback for unsupported device languages.
- Main player, library, sound controls, subtitle controls, vault UI, file operation dialogs, notifications and widget controls wired to the catalogue. Language changes recreate the Activity, refresh the notification and widgets, and preserve the normal playback service. The vault locks during Activity recreation.
- Arabic RTL layout direction and localized activity context. Physical gesture positions remain unchanged. Launcher/system dialogs may follow device language.
- Remaining localization: technical diagnostic strings, raw Android/library errors, some explanatory text, metadata labels, resource-level widget descriptions and full accessibility/RTL/long-text device review. No claim of complete translation coverage or professional linguistic review.
- No external translation service or network permission.
- Acceptance: all six languages, default fallback, persistence/restart, language switching during playback, widget and notification refresh, Arabic layout, and Japanese/German text lengths.

## 0.10.0 CI verification
- Run 148 (46579192640) completed successfully: debug APK, unit tests, native engine inventory and offline manifest checks. Full linguistic/device review remains pending.

## 0.11.0 — branding and responsive player UI (source implemented; build and device verification pending)
- Approved original logo hash reverified; 96px WebP derivative embedded as reproducible base64 source with build-time SHA-256 check. Full-resolution 1254px PNG not yet transferred to repository.
- Dark cyan/indigo theme, adaptive launcher icon, Android 12+ splash and legacy launch background; brand header, idle logo, footer and widget fallback artwork.
- Primary library and transport buttons use larger touch targets; sound/subtitle/video buttons and consolidated tools menu retain existing controls. In compact-height screens, header, second library row and footer collapse; their actions remain in the tools menu. Fullscreen/PiP use existing video container. RTL preserved.
- Acceptance: small phones, tall phones, landscape, tablets, Arabic RTL, focus/accessibility, widget and adaptive icon clipping, all tool actions. Actual rendered device screens not verified.
- Full original art, store-ready icon and high-density master integration pending. Prior app features unchanged in intent; regression tests required.

## 0.11.0 CI verification
- Run 171 (46579810114) succeeded: APK build, unit tests, native engine alignment and offline manifest checks. Real device UI/launcher tests not yet verified.

## 0.12.0 — runtime validation and efficiency (source implemented; new CI result pending)
- Reproducible 8 synthetic media fixtures + UTF-8 SRT generated by host FFmpeg only for Android test assets; all nine host fixture codec inspections succeeded.
- Android instrumentation suite: Media3 seven local files, LibVLC software six local files, manual engine switch, subtitle attachment/delay, language/RTL and brand resource. Tests require an Android emulator/device; not yet confirmed passing.
- Separate runtime-smoke CI job on PR/manual dispatch uses API 35 x86_64 emulator, KVM, test reports. Concurrency cancels superseded CI runs.
- Service tick stops when idle; A-B checks up to every 200 ms while active, session publication throttled to one second; UI polling reduced when idle, wake lock released on pause, disabled effects released, stale fallback callback guarded by switch generation, pending VLC seek retained.
- APK inventory reports SHA-256, size per ABI, native libraries, signature verification and badging. No release signature or measured battery/RAM improvement claimed.
- See TEST_MATRIX.md for remaining physical, format, security, performance and license gates.

## 0.12.0 CI result
- Debug build, unit tests, native checks and APK inventory succeeded in run 187 (46580384493).
- Android runtime smoke job failed: Media3 sample.mp4 did not advance on emulator and VLC software tone.flac resume failed. Do not mark these passed. Device screenshots supplied for v0.11 show actual MP4 playback in portrait and MP3 progress, not complete codec compatibility.

## 0.13.0 — device-feedback UI fixes
- Landscape video occupies the available root area; controls are reparented into a bottom overlay, rather than reducing the measured video height. Responsive decision based on actual measured root dimensions and configuration-change callback. Tap video to show/hide overlay, with 4-second timeout during active video. Portrait retains fit mode and unobstructed weighted video area. No default stretching/cropping added.
- One gear menu: music, video and general sections; checkboxes persist icon visibility; label taps perform existing actions. Context-sensitive horizontally scrollable quick icon strip; defaults four icons per mode and always-visible settings gear. Old permanent library row removed; favorites, lists, vault and file operations remain in settings.
- Blue electric animation for identified audio files, 30 fps while playing, freezes while paused and stops in background. Decorative, not amplitude-driven; no microphone or new permissions. Toggle available in music settings. Track clock in control strip.
- Translation keys for new settings in all six languages. Existing decoder and service implementation unchanged from v0.12.0 by this UI patch.
- Acceptance: actual portrait/landscape video, auto-hide and restore controls, settings scrolling and checkboxes across restart, music animation, PiP, vault privacy, regressions. Build/device verification pending; two previous runtime failures remain open.

## 0.13.0 — UI build repair and regression tests
- Run 197 (46583660762) failed Kotlin compilation at MainActivity: HorizontalScrollView.fillViewport unresolved. Corrected to isFillViewport in d0e9dec.
- Layout reparenting now posted after root size changes; settings dialog suppresses landscape auto-hide while open. A newly selected media restores controls.
- Android instrumentation tests added: landscape video occupies >75% of root with overlay controls, portrait restores separate control row; audio animation visible then hidden for video; settings checkbox accessible and persists preference. These are configured tests, not yet passing evidence.
- No playback engine, decoder, vault, file manager or widget implementation changes in this repair. v0.12 runtime failures remain open. New debug build and instrumentation results pending.

## 0.13.0 verification and 0.14.0 device feedback
- Run 205 (46584145661) debug build, package signature and native checks succeeded. Runtime test failed on the accessibility checkbox lookup and VLC software MP4 resume. Other runtime cases must be assessed from test reports; no claim of full pass.
- v0.14.0: top-right persistent language selector; selected locale used by menus, widgets, notifications, additional metadata and subtitle labels. Original media filenames, metadata values, dialogue and subtitle text are not machine-translated. Raw platform/codec errors may retain original language.
- Launcher uses the approved existing logo drawable directly (96px derivative), not an extra inset adaptive mask. Launcher-specific masking remains possible; high-resolution master not committed. Existing splash art retained.
- Subtitle menu checks active video and available tracks; no-track case offers file import and authorized folder search instead of an off-only list. Existing SRT/VTT/ASS/SSA engine behavior retained. No automatic speech transcription or translation added.
- Checkbox changes persist immediately without rebuilding controls or dismissing settings; defer toolbar refresh until dialog closes. Regression test asserts actual dialog stays open through repeated toggles; additional language-selector and launcher resource checks.
- New debug and device verification pending. Existing package ID and all native engine dependencies retained.

## 0.15.0 — full scrolling toolbar and shared owner promotion
- All music/video/general tools are present in one horizontal strip, current media category first, fixed gear opens only trial and owner-code settings. Removed configurable shortcut checkboxes entirely; old preference values ignored. No feature deletion. Added direct subtitle sync/style controls. 
- Fifteen-day local trial begins on first use of this version, uses Android Keystore HMAC and last observed wall clock; time rollback causes restricted mode. Lifetime owner promo uses the same private HTTPS verification protocol as the existing creator app. Cloudflare D1 allowlist was read and only TINIMAX package enabled (verified). No code or code hash stored in public repo/APK; user enters existing code. Local receipt is bound to installation/package and sealed with Keystore. Actual owner-code activation not attempted (no code supplied). Local-only trial cannot prevent reset/reinstall or rooted device tampering.
- Explicit network exception: INTERNET permission now required for user-triggered promo HTTPS POST; cleartext prohibited. No media uploads or network source UI added; direct playback URI scheme remains content/file. Local playback, trial and activated premium require no internet. This is no longer a permission-level guarantee of zero network access; nested media/protocol handling needs separate security testing.
- Free: local music/video, normal transport, automatic decoder fallback, fit/fullscreen/orientation, basic subtitles, audio track, existing favorites and lists, storage and vault access, basic visualization and widgets. Premium controls: EQ, shuffle, repeat, sleep, audio sync, speed, advanced electricity, AB, PiP, mirror, night, snapshots, video sound, add playlists/favorites, advanced file actions, widget theme, manual engine selection, subtitle sync/style. Service enforces trial expiry for ongoing speed/loop/queue/timer/audio effects and sync; preserves data. Existing settings such as subtitle styles/widget theme may persist. 
- Enhanced decorative multi-layer blue wave, particles, simulated equalizer bars and radial glow. Not a signal-derived spectrum; no microphone permission. Pauses/stops with lifecycle; lightweight free fallback.
- Six-language promo UI; unit tests for exact 15-day boundary and rollback; instrumentation toolbar presence replaces obsolete checkbox test.
- v0.14 debug build succeeded; runtime failed checkbox dialog lookup and VLC WebM resume (run 46589685497). v0.15 build and runtime pending; no release claim.

## Next gates (remaining work)
1. Build and test local files across engines; validate 16 KB ELF alignment, ABI coverage, fallback position, rotation, audio focus and failures.
2. Validate the local library and queue on devices; refine playlist editing, SD/USB access; verify the new foreground service, notification and Bluetooth controls on both engines.
3. Validate newly implemented subtitles, sound effects, audio track/delay, gestures, mirror, crop, screenshots and sleep timer. Improve subtitle style parity and track retention across engine changes.
4. Validate encrypted vault and new scoped file management on devices.
5. Finish localization and language review; transfer master logo; validate new UI, launcher assets, accessibility, tablets and widgets.
6. Distribution: inspect transitive permissions, verify upstream licenses and exact corresponding source for bundled native code, patent review, reproducible release, signing outside public repo, AAB and APK.

No paid API or external player. No runtime codec downloads. Online subtitle search/IPTV not included in current offline scope.
