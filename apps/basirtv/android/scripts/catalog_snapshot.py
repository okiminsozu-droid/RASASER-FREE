"""Build a compact fallback directory from upstream public metadata, not a playback audit."""
import json
import pathlib
import urllib.request
import urllib.parse
import concurrent.futures

BASES = ("https://iptv-org.github.io/api/", "https://raw.githubusercontent.com/iptv-org/api/refs/heads/gh-pages/")
LIMIT = 48 * 1024 * 1024

def fetch(key):
    for base in BASES:
        try:
            request = urllib.request.Request(base + key + ".json", headers={"User-Agent": "BASIR-TV/0.8", "Accept": "application/json"})
            with urllib.request.urlopen(request, timeout=15) as response:
                assert urllib.parse.urlsplit(response.geturl()).scheme == "https"
                body = response.read(LIMIT + 1)
            assert len(body) <= LIMIT
            data = json.loads(body)
            assert isinstance(data, list)
            return data
        except Exception as error:
            print(key, base, type(error).__name__)
    raise RuntimeError("Unavailable endpoint: " + key)

def secure(value):
    try:
        url = urllib.parse.urlsplit(value or "")
        return url.scheme == "https" and bool(url.hostname) and url.username is None
    except ValueError:
        return False

def main():
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        requests = {key: pool.submit(fetch, key) for key in ("blocklist", "channels", "streams", "countries", "categories", "logos", "feeds")}
        data = {}
        for key, future in requests.items():
            try:
                data[key] = future.result()
            except Exception:
                if key in ("blocklist", "channels", "streams"):
                    raise
                data[key] = []
    denied = {r.get("channel") for r in data["blocklist"]}
    channels = {r["id"]: r for r in data["channels"] if r.get("id") and not r.get("closed") and not r.get("is_nsfw") and r["id"] not in denied}
    streams = []
    for row in data["streams"]:
        label = (" ".join(row.get("labels") or []) + " " + (row.get("title") or "")).lower()
        if row.get("channel") not in channels or not secure(row.get("url")) or row.get("referrer") or row.get("user_agent") or "geo-blocked" in label or "paid" in label:
            continue
        streams.append({key: row.get(key) for key in ("channel", "feed", "title", "url", "quality", "labels")})
    ids = {r["channel"] for r in streams}
    assert len(ids) >= 50, "Insufficient usable directory entries"
    data["streams"] = streams
    data["channels"] = [channels[id] for id in sorted(ids)]
    data["logos"] = [r for r in data["logos"] if r.get("channel") in ids and secure(r.get("url")) and r.get("in_use", True)]
    data["feeds"] = [{"channel":r.get("channel"),"id":r.get("id"),"languages":r.get("languages",[])} for r in data["feeds"] if r.get("channel") in ids]
    output = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/world_catalog.json"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"Snapshot: {len(ids)} channel candidates, {len(streams)} stream candidates, {len(data['logos'])} logo entries, {output.stat().st_size} bytes. Playback not verified.")

if __name__ == "__main__":
    main()
