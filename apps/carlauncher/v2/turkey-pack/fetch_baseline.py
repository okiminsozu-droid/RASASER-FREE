#!/usr/bin/env python3
"""Fetch published baseline datasets once; record exact hashes and HTTP provenance."""
import hashlib, json, pathlib, urllib.request, datetime, sys
root=pathlib.Path(sys.argv[1]);root.mkdir(parents=True,exist_ok=True)
sources=[("turkey.map","https://download.mapsforge.org/maps/v5/europe/turkey.map",1200),
("turkey.osm.pbf","https://download.geofabrik.de/europe/turkey-latest.osm.pbf",1200)]
for lon in range(25,41,5):
    for lat in (35,40):
        name=f"E{lon}_N{lat}.rd5"
        sources.append(("segments4/"+name,"https://brouter.de/brouter/segments4/"+name,300))
records=[]
for name,url,limit in sources:
    target=root/name;target.parent.mkdir(parents=True,exist_ok=True)
    temp=target.with_suffix(target.suffix+".part")
    h=hashlib.sha256();size=0
    try:
        req=urllib.request.Request(url,headers={"User-Agent":"RaSaSeR-Offline-MapBuilder/1.0 (GitHub project)"})
        with urllib.request.urlopen(req,timeout=90) as r, temp.open("wb") as out:
            if not r.geturl().startswith("https://"):raise ValueError("HTTPS required")
            expected=r.headers.get("Content-Length")
            lastmodified=r.headers.get("Last-Modified","")
            while True:
                data=r.read(1024*1024)
                if not data:break
                size+=len(data)
                if size>limit*1024*1024:raise ValueError("download too large")
                out.write(data);h.update(data)
            if expected and size!=int(expected):raise ValueError("incomplete download")
            if size<201:raise ValueError("empty download")
        temp.replace(target)
    finally:temp.unlink(missing_ok=True)
    records.append({"file":name,"url":url,"last_modified":lastmodified,"size":size,"sha256":h.hexdigest()})
    print(name,size,h.hexdigest(),flush=True)
(root/"provenance.json").write_text(json.dumps({"kind":"published-baseline","retrieved_utc":datetime.datetime.now(datetime.timezone.utc).isoformat(),"sources":records},ensure_ascii=False),encoding="utf-8")
