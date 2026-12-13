# BASİR TV — Android 0.2.0

Stages 4–10, native Android implementation; compilation and device verification pending.
The existing ../index.html is preserved.

## Native playback and global catalog
- Kotlin, Compose, Media3 1.8.0; Android SDK 26+, JDK 17, compile SDK 36.
- CatalogRepository downloads IPTV-org metadata (countries, channels, categories, logos, streams, blocklist), combines by channel ID, and saves the last valid snapshot atomically. Country selector includes ISO regions even when the catalog has no channels there.
- WorldCatalog filters closed, adult and blocklisted channels, excludes non-HTTPS and header-dependent/geo-restricted stream candidates, ranks candidates by declared maximum resolution. Metadata is not proof of authorization, availability or actual video quality.
- The native channel grid supports country and category filters, channel search, flags, catalog channel counts, HD-source filter, raster/SVG logos with a text fallback. Users explicitly select an authorized candidate; manual authorized URL and optional authorized backup remain available.
- Media3 adaptive playback, optional resolution preferences, measured video dimensions, limited retries. No forced highest bitrate; actual HD/4K requires source, connection and compatible device. Catalog ratings are source metadata, not playback measurements.
- No accounts, analytics, signing secrets or paid API required. External catalogs, logo servers and broadcasters are independent and may log access or change availability. Verify broadcast and logo permissions before public distribution.
- Build: Android Studio or Gradle 8.11.1 with SDK 36 installed: gradle :app:assembleDebug. Wrapper binaries and signing keys not committed.
- Pending: compile and device tests, approved stream/brand rights verification, advanced reconnect and automatic health checks, persistent country/channel favorites, EPG, full UI parity, six-language strings, final app icon, TV launcher, release packaging.
- No guaranteed uninterrupted service, worldwide coverage or HD for all channels.
