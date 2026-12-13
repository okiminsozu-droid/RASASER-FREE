# BASİR TV — Android 0.6.0

Stages 4–25 (stages 12 and 16 partial; 21–25 awaiting build and device validation), native Android implementation; compilation and device verification pending.
The existing ../index.html is preserved.

## Native playback and global catalog
- Kotlin, Compose, Media3 1.8.0; Android SDK 26+, JDK 17, compile SDK 36.
- CatalogRepository downloads IPTV-org metadata (countries, channels, categories, logos, streams, blocklist), combines by channel ID, and saves the last valid snapshot atomically. Country selector includes ISO regions even when the catalog has no channels there.
- WorldCatalog filters closed, adult and blocklisted channels, excludes non-HTTPS and header-dependent/geo-restricted stream candidates, ranks candidates by declared maximum resolution. Metadata is not proof of authorization, availability or actual video quality.
- The native channel grid supports country and category filters, channel search, flags, catalog channel counts, HD-source filter, raster/SVG logos with a text fallback. Users explicitly select an authorized candidate; manual authorized URL and optional authorized backup remain available.
- Media3 adaptive playback, optional resolution preferences, measured video dimensions, limited retries. No forced highest bitrate; actual HD/4K requires source, connection and compatible device. Catalog ratings are source metadata, not playback measurements.
- No accounts, analytics, signing secrets or paid API required. External catalogs, logo servers and broadcasters are independent and may log access or change availability. Verify broadcast and logo permissions before public distribution.
- Build: Android Studio or Gradle 8.11.1 with SDK 36 installed: gradle :app:assembleDebug. Wrapper binaries and signing keys not committed.
- Recovery: up to three application-level retries with increasing delay, wait for network for up to two minutes, detect prolonged buffering and stalled playback, and use only explicitly authorized backup URLs. Retry budget resets after sustained playback.
- Catalog refresh while in foreground: every six hours after success or 15 minutes after failure; manual refresh retained. Health status is based on actual first rendered video frame or exhausted attempts, stored locally for 24 hours. No bulk probing of unverified broadcaster URLs; channel-wide health audit remains pending.
- Favorites: independent country and channel sets stored locally by stable IDs; star controls and separate favorites filters. Search normalizes accents and Turkish dotless I and matches channel/country/category names.
- EPG: import authorized XMLTV/XMLTV.GZ through Android file picker, validate timestamps with offset, limit decompressed file to 48 MiB, retain last valid file, match exact channel IDs, show current/next programme, schedule, progress and programme search. No default EPG feed or guaranteed channel matching; automatic EPG download is pending.
- Playback: fullscreen, volume, screen brightness, fit/fill/zoom, preferred audio and subtitle language, existing adaptive quality limits.
- Channel navigation: previous/next buttons and swipe on channel title, filtered playable list; save last selected catalog channel ID locally, reopen through source selection. No automatic startup playback or automatic authorization of other sources.
- Cast: Google Cast sender SDK 22.1.0 with default receiver, device selector and explicit transfer of a compatible active HLS/DASH/MP4 stream. Stop local playback after successful load acknowledgement, not a claim that remote video rendered. System cast settings shortcut is also available. Receiver compatibility, remote playback, notification controls and cast UX remain to be tested.
- Picture-in-picture: system PiP on supported devices, hide non-video UI, keep playback while in PiP, stop when leaving app outside PiP. Device tests pending.
- Language: Turkish, English, German, Spanish, Japanese and Arabic app UI dictionary (113 entries), persisted choice, RTL Compose layout, localized country/category labels where available and dates. Channel/programme names stay in original language. External SDK/system strings and additional catalog categories may use device/source language; translation review pending.
- Device support: adaptive channel grid, bounded player height on wide screens, TV launcher entry and TV banner; actual TV remote/focus, tablet and landscape usability need device testing.
- Performance: reuse valid six-hour catalog cache on startup/foreground, bounded logo decode sizes, stable image requests and existing lazy grid. No measured RAM or speed benchmark yet.
- Privacy: no first-party account or analytics, no backup, HTTPS-only system trust configuration, local favorites; in-app disclosure of independent providers' connection data and Cast transfer. SDK privacy and Play data-safety review still required.
- Branding: Gradle generates logo, padded 512px launcher icon and 320x180 TV banner from the exact approved PNG embedded in ../index.html (unchanged). Android launch theme and header reference the generated resources; build verification pending.
- Pending: compile and device tests, approved stream/brand rights verification and approved-source bulk health audit, automatic authorized EPG feed integration, full UI parity, SDK/system translation review, release packaging.
- No guaranteed uninterrupted service, worldwide coverage or HD for all channels.

## 0.6.0 device feedback
- Home now uses a compact black/gold reference-inspired layout, optional search field, featured player, horizontal country/category chips, two-column cards, and four bottom navigation items. Technical controls moved to profile/player settings. Channel cards use real catalog logos when available and initials otherwise; no fabricated programme thumbnails or viewer statistics.
- First launch includes six publicly listed broadcaster stream candidates (TRT World, TRT Belgesel, TRT Spor, France 24 English, DW English, NHK WORLD-JAPAN). URLs are not guaranteed playable, and rights must be checked before public distribution. Essential catalog fetches remain required; optional countries/categories/logos can fail independently. On failed refresh keep prior catalog or starter list. Device/network diagnosis and broad catalog playback validation pending.
- Updated build and physical-device testing required.

## 0.7.0 playback feedback
- Single tap selects the first catalog stream candidate without the old per-channel modal. Rights and availability still require validation. No circumvention of access restrictions.
- Active player is fixed outside the lazy channel grid; a single texture-backed PlayerView stays mounted during fullscreen transitions, and detaches on release. Decoder fallback and first-frame watchdog retry at up to 720p on decode/no-frame failure. Actual rendered video determines quality and health. Root cause of reported crash not confirmed without device logs.
- Foreground catalog refresh every 30 minutes, retry after 2 minutes on failure; keep previous playable catalog. XMLTV HTTPS source can be configured in guide and refreshes every 30 minutes in foreground. Programme artwork and progress when matching current programme data exists; no fake previews. No verified default EPG feed, no all-channel live frame capture or background continuous update.
- Build and physical device validation pending.

## 0.8.0 connectivity feedback
- Distinguish HTTP failures by response code, avoid repeated retries on permanent errors, wait longer for 429, and defer player error recovery to the main event queue with generation checks. Rank up to five same-feed public candidates by locally observed health; do not bypass geo-blocks, authentication or paywalls.
- Download upstream metadata from GitHub Pages or the same project's raw gh-pages branch; reduce catalog size to stream candidates. CI builds an embedded catalog snapshot, requiring at least 50 candidates and a current upstream blocklist; no claim of actual playback or broadcast rights. Runtime keeps the last good directory; fallback to bundled snapshot if local cache is unavailable. 
- Profile has local Android 11+ last process exit reason/time and an official broadcaster website link for the selected channel. Crash root cause remains unconfirmed without device diagnostics. Physical device playback and actual channel availability are not validated by compile checks.

## 0.9.0 home navigation and real previews
- Header: brand, all/reset, search, settings, flag-language dropdown. Country strip above playback with independent stars; complete country list via list icon. Category strip above live channel grid with persistent category favorites and list dialog. Vector Material icons replace text symbols in core navigation. No raw source URLs or verbose connection diagnostics on the home screen.
- Language selection changes app labels, country names, preferred audio, and filters known feed languages (unknown language entries remain visible). All resets content filters. Original broadcaster names and programme titles are not automatically translated; dubbing depends on stream audio tracks.
- Real preview: one visible card at a time when main playback is inactive, foreground only, silent, low resolution, 10-second maximum attempt, two-minute per-channel retry interval, 24 in-memory frames, 3-minute freshness. Default unmetered network; mobile-data previews opt-in in profile. No fake live badge or image; use EPG artwork or actual logo when live image is unavailable. Availability and permission still depend on broadcaster. Device tests required.
