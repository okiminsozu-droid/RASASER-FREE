# RaSaSeR independent Türkiye pack (V5.16)

Runtime: embedded MIT BRouter 1.7.10 and Mapsforge renderer; no separate navigation app, no paid server. Once installed, routing and uniquely indexed settlement names are resolved locally without online fallbacks. Internet-based radio, TV and optional external map actions are unchanged. Existing online map remains available before a local pack is installed.

Production steps (not yet executed for the full country):
1. Obtain a dated OSM Turkey PBF extract and retain its provenance, ODbL and SHA-256. https://download.geofabrik.de/europe/turkey.html
2. Generate turkey.map using Mapsforge Map Writer with Osmosis, matching the installed reader version. https://github.com/mapsforge/mapsforge/blob/master/docs/Getting-Started-Map-Writer.md
3. Build eight compatible RD5 segments using pinned BRouter map-creator, all required relation/turn restrictions and matching lookups.dat; use upstream build guide https://github.com/abrensch/brouter/blob/master/docs/developers/build_segments.md . Missing/incorrect segments must fail verification.
4. With pyosmium installed, run python3 build_places.py turkey.osm.pbf places.sqlite. This initial index covers named settlements, not full addresses.
5. Run python3 build_pack.py --map turkey.map --segments segments4 --places places.sqlite --out RaSaSeR-TR.zip.
6. Transfer ZIP via USB or local storage, open Türkiye offline in launcher and select file. The manifest verifies sizes, SHA-256, expected filenames and basic file parsing. It is integrity checking, not a digital signature. Do not install untrusted packs. No online download at runtime. First-install only; future signed atomic updates need development.

Data attribution: © OpenStreetMap contributors https://www.openstreetmap.org/copyright (ODbL); retain source and licensing notices. The complete country pack is not yet generated and size is unknown. Offline 3D, complete addresses, voice guidance, local speed limits and road snapping are not yet implemented.
