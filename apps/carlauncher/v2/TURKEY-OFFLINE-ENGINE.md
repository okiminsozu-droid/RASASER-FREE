# Türkiye offline V5.15 — first integration

OsmAnd technical reference: https://osmand.net/docs/technical/osmand-file-formats/osmand-obf/
OsmAnd uses separate routing, render, address and POI indexes; its code and UI are not copied. Review its published license before reuse: https://osmand.net/docs/legal/license/.

- Routing: BRouter 1.7.10, MIT, pinned 4d2639af77ea5ed9c30d3e400764eb6f9e8522da. Built from upstream source at CI; MIT license packaged as an asset. Car profile and matching lookup table packaged. RD5 files stay outside APK.
- Rendering: osmdroid-mapsforge 6.1.18, existing 2D dashboard retained. Mapsforge dependencies LGPL; comply with corresponding license notices/source and relinking requirements before public distribution.
- Data: OSM ODbL, attribution mandatory. Public Mapsforge Turkey map and eight regional BRouter tiles cover Turkey's bounding box and neighboring areas; not a Turkey-only optimized graph.
- Downloads explicit, one file at a time, bounded and checked, atomic rename. No automatic hundreds-of-MB download.
- First version only local 2D vector rendering and coordinate-to-coordinate routing, not offline address search, voice turn guidance, offline speed limits, road snapping, or native offline 3D. Existing online features unchanged. Location must still be known from authorized GPS/network/phone.
- CI real route smoke: Izmir to Manisa. More device tests required for Turkey cross-region routes, restrictions, routing memory, data installation, cancellation, and automatic driving.
- Next: produce compact Turkey-only motorcar graph and map from https://download.geofabrik.de/europe/turkey.html ; retain access, conditional restrictions, one-way, turn relations, ferry, road geometry, names, maxspeed. Use topology-preserving simplification and measure real size/coverage. Do not promise 64 MB or delete required topology. No live traffic/radar claims offline.
