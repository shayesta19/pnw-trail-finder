"""
Fetch OpenStreetMap features covering every trail in data/trails.json.

Why this exists: the catalog's mileage, gain, elevations and coordinates were hand-entered
approximations. OSM is ODbL-licensed and explicitly open to programmatic access, so it is a
legitimate source for correcting them -- unlike WTA and AllTrails, both of which disallow
ClaudeBot by name in robots.txt.

The 102 trails are grouped into ~16 bounding boxes and each box is fetched once, rather than
querying per trail. The public Overpass instance allows two concurrent slots and queues the
rest, so 102 round trips takes hours and is rude besides; 16 takes minutes.

This script only FETCHES and caches. Matching and correction live in osm_match.py, so a bad
matching heuristic can be re-tried without re-querying Overpass.

    python scripts/osm_fetch.py            # fetch missing clusters, skip cached
    python scripts/osm_fetch.py --refetch  # ignore the cache

Cached responses land in scripts/.cache/osm/cluster-<n>.json.
"""

import argparse
import json
import pathlib
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
TRAILS = ROOT / "src/main/resources/data/trails.json"
CACHE = ROOT / "scripts/.cache/osm"

OVERPASS = "https://overpass-api.de/api/interpreter"
# Overpass asks for a contact address so they can reach you about a misbehaving script.
UA = "pnw-trail-finder/0.1 (https://github.com/shayesta; shayesta1024@gmail.com)"

DELAY_S = 5.0        # between clusters; the instance grants only two concurrent slots
PAD_DEG = 0.08       # bbox padding, since the stored coordinates are themselves guesses
MAX_SPAN_LAT = 0.6
MAX_SPAN_LON = 0.9


def clusters(trails: list[dict]) -> list[dict]:
    """Greedily group trails into boxes no larger than MAX_SPAN, so each is one cheap query."""
    out: list[dict] = []
    for t in sorted(trails, key=lambda a: (a["lat"], a["lon"])):
        for c in out:
            n, s = max(c["n"], t["lat"]), min(c["s"], t["lat"])
            e, w = max(c["e"], t["lon"]), min(c["w"], t["lon"])
            if n - s <= MAX_SPAN_LAT and e - w <= MAX_SPAN_LON:
                c.update(n=n, s=s, e=e, w=w)
                c["ids"].append(t["id"])
                break
        else:
            out.append({"n": t["lat"], "s": t["lat"], "e": t["lon"], "w": t["lon"], "ids": [t["id"]]})
    return out


def query_for(c: dict) -> str:
    bbox = f"{c['s'] - PAD_DEG},{c['w'] - PAD_DEG},{c['n'] + PAD_DEG},{c['e'] + PAD_DEG}"
    # Tags and a centre point only. Full geometry would be far larger and is not needed to
    # decide "does OSM agree this summit is 4167 ft and that dogs are allowed".
    return f"""
[out:json][timeout:180];
(
  node[natural=peak][name]({bbox});
  node[waterway=waterfall][name]({bbox});
  way[waterway=waterfall][name]({bbox});
  way[natural=water][name]({bbox});
  relation[natural=water][name]({bbox});
  way[highway~"^(path|footway|track|bridleway|steps)$"][name]({bbox});
);
out tags center;
""".strip()


def fetch(query: str, attempt: int = 0) -> dict:
    req = urllib.request.Request(
        OVERPASS,
        data=urllib.parse.urlencode({"data": query}).encode(),
        headers={"User-Agent": UA, "Content-Type": "application/x-www-form-urlencoded"},
    )
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            body = resp.read().decode()
    except (urllib.error.HTTPError, urllib.error.URLError, TimeoutError) as e:
        code = getattr(e, "code", None)
        if attempt < 4 and (code in (429, 504) or code is None):
            back = 30 * (attempt + 1)
            print(f"    rate limited, waiting {back}s ({e})", file=sys.stderr)
            time.sleep(back)
            return fetch(query, attempt + 1)
        raise

    try:
        data = json.loads(body)
    except json.JSONDecodeError:
        # Overpass reports quota errors as an HTML page with HTTP 200. Treating that as
        # "no features here" is exactly the silent failure this project is meant to avoid.
        raise RuntimeError(f"non-JSON response (likely rate limited): {body[:200]}") from None

    # A JSON response can still carry a server-side error in `remark`.
    remark = data.get("remark", "")
    if remark and not data.get("elements"):
        if attempt < 4:
            back = 30 * (attempt + 1)
            print(f"    remark, waiting {back}s: {remark[:120]}", file=sys.stderr)
            time.sleep(back)
            return fetch(query, attempt + 1)
        raise RuntimeError(f"Overpass remark: {remark[:200]}")
    return data


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--refetch", action="store_true", help="ignore cached responses")
    ap.add_argument("--only", type=int, help="fetch a single cluster index")
    args = ap.parse_args()

    CACHE.mkdir(parents=True, exist_ok=True)
    groups = clusters(json.loads(TRAILS.read_text(encoding="utf-8")))
    print(f"{len(groups)} clusters\n")

    failed = 0
    for i, c in enumerate(groups):
        if args.only is not None and i != args.only:
            continue
        out = CACHE / f"cluster-{i}.json"
        if out.exists() and not args.refetch:
            print(f"[{i}] cached ({len(c['ids'])} trails)")
            continue
        print(f"[{i}] {len(c['ids'])} trails, bbox {c['s']:.2f},{c['w']:.2f},{c['n']:.2f},{c['e']:.2f}")
        try:
            data = fetch(query_for(c))
        except Exception as e:  # noqa: BLE001 - one bad cluster should not end the run
            print(f"    FAILED {e}", file=sys.stderr)
            failed += 1
            continue
        elements = data.get("elements", [])
        out.write_text(
            json.dumps({"bbox": {k: c[k] for k in "nsew"}, "ids": c["ids"], "elements": elements}),
            encoding="utf-8",
        )
        print(f"    {len(elements)} features, {out.stat().st_size // 1024} KB")
        time.sleep(DELAY_S)

    print(f"\nfailed {failed}")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
