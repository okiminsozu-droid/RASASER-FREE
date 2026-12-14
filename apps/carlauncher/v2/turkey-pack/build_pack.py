#!/usr/bin/env python3
"""Assemble a local RaSaSeR TR pack from already generated map, RD5 and name data.
Does not fetch from any network. Names index schema: places(search_name TEXT, lat REAL, lon REAL).
"""
import argparse, hashlib, json, pathlib, sqlite3, zipfile, os

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--map", type=pathlib.Path, required=True)
    p.add_argument("--segments", type=pathlib.Path, required=True)
    p.add_argument("--places", type=pathlib.Path, required=True)
    p.add_argument("--out", type=pathlib.Path, required=True)
    p.add_argument("--provenance", type=pathlib.Path)
    a=p.parse_args()
    files={"turkey.map":a.map,"places.sqlite":a.places}
    for lon in range(25,41,5):
        for lat in (35,40):
            name=f"E{lon}_N{lat}.rd5"
            files["segments4/"+name]=a.segments/name
    manifest={"format":1,"country":"TR","router":"brouter-1.7.10","files":{}}
    if a.provenance:
        manifest["provenance"]=json.loads(a.provenance.read_text(encoding="utf-8"))
    manifest["attribution"]="© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright"
    for name,path in files.items():
        limit=(1200 if name=="turkey.map" else 300)*1024*1024
        size=path.stat().st_size
        if not 201<=size<=limit: raise ValueError(f"invalid size: {name}")
        h=hashlib.sha256()
        with path.open("rb") as f:
            for b in iter(lambda:f.read(1024*1024),b""):h.update(b)
        manifest["files"][name]={"size":size,"sha256":h.hexdigest()}
    with sqlite3.connect(a.places.resolve().as_uri()+"?mode=ro",uri=True) as db:
        if db.execute("pragma quick_check").fetchone()[0]!="ok":raise ValueError("invalid places DB")
        if not db.execute("select search_name,lat,lon from places limit 1").fetchone(): raise ValueError("empty places index")
    with a.map.open("rb") as f:
        if f.read(20)!=b"mapsforge binary OSM": raise ValueError("invalid map header")
    a.out.parent.mkdir(parents=True,exist_ok=True)
    temp=a.out.with_suffix(a.out.suffix+".part")
    try:
        with zipfile.ZipFile(temp,"w",compression=zipfile.ZIP_DEFLATED,compresslevel=3,allowZip64=True) as z:
            raw=json.dumps(manifest,separators=(",",":"),ensure_ascii=False).encode("utf-8")
            if len(raw)>32768: raise ValueError("manifest too large")
            z.writestr("manifest.json",raw)
            for name,path in files.items():z.write(path,name)
        os.replace(temp,a.out)
    finally:temp.unlink(missing_ok=True)
    print(a.out,a.out.stat().st_size,"bytes; map/routing data © OpenStreetMap contributors (ODbL)")
if __name__=="__main__":main()
