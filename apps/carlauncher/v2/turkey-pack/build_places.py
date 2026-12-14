#!/usr/bin/env python3
"""Create a small Turkish place-name index from a local OSM PBF, using pyosmium.
Named settlements only; does not claim full street/house-number search.
"""
import argparse, pathlib, sqlite3, osmium
def norm(s):
    return " ".join(s.replace("I","ı").replace("İ","i").lower().split())
class Places(osmium.SimpleHandler):
    def __init__(self, db):
        super().__init__()
        self.db=db;self.batch=[]
    def node(self,n):
        if n.tags.get("place") not in {"city","town","village","hamlet","suburb","quarter","neighbourhood"} or not n.location.valid():return
        lat,lon=n.location.lat,n.location.lon
        if not 35<=lat<=42.5 or not 25<=lon<=45:return
        for name in {n.tags.get("name"),n.tags.get("name:tr")} - {None,""}:
            self.batch.append((norm(name),lat,lon))
        if len(self.batch)>=10000:self.flush()
    def flush(self):
        self.db.executemany("insert or ignore into places values(?,?,?)",self.batch)
        self.batch.clear()
def main():
    p=argparse.ArgumentParser();p.add_argument("pbf",type=pathlib.Path);p.add_argument("out",type=pathlib.Path);a=p.parse_args()
    if a.out.exists():raise FileExistsError(a.out)
    with sqlite3.connect(a.out) as db:
        db.execute("create table places(search_name text not null,lat real not null,lon real not null,primary key(search_name,lat,lon)) without rowid")
        handler=Places(db);handler.apply_file(str(a.pbf));handler.flush();db.commit()
        print(db.execute("select count(*) from places").fetchone()[0],"named settlement entries")
if __name__=="__main__":main()
