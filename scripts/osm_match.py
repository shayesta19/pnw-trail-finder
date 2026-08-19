"""
Match cached OSM features to catalog trails and report -- or apply -- the corrections.

Run scripts/osm_fetch.py first. This step is offline and cheap to re-run, so the matching
heuristic can be tuned without touching the Overpass instance again.

    python scripts/osm_match.py            # report only, writes scripts/osm-report.md
    python scripts/osm_match.py --apply    # also rewrite data/trails.json

What gets corrected, and what deliberately does not:

  highPointElevationFt  APPLIED from a matched `natural=peak` node's `ele` tag. A surveyed
                        summit elevation is exactly what this field means, so OSM wins over
                        a hand-entered guess with no argument.
  lat / lon             REPORTED, never applied. The field sits beside trailheadElevationFt,
                        so it means the trailhead -- while the feature OSM matches is the summit
                        or the lake. Park Butte's trailhead is a legitimate 3.3 km from Park
                        Butte, so "correcting" it would silently redefine the column. That
                        matters: the real SNOTEL client is meant to find the nearest station by
                        these coordinates.
  dogsAllowed           REPORTED, never applied. OSM's `dog` tag is sparse and often describes
                        one way of many, so a single `dog=no` should not silently reject a
                        trail that the ranker would otherwise return.
  roundTripMiles        REPORTED as OSM's named-way count only. A hike is many ways, and
                        out-and-back versus loop is not recoverable from tags, so any number
                        computed here would be a guess wearing a citation.
"""

import argparse
import json
import math
import pathlib
import re
from difflib import SequenceMatcher

from catalog_edit import apply_field_edits

ROOT = pathlib.Path(__file__).resolve().parent.parent
TRAILS = ROOT / "src/main/resources/data/trails.json"
CACHE = ROOT / "scripts/.cache/osm"
REPORT = ROOT / "scripts/osm-report.md"

M_TO_FT = 3.280839895
NAME_FLOOR = 0.62        # below this a name pair is not the same place
SEARCH_KM = 12.0         # how far from the stored point to consider a candidate at all
DISTANCE_FIX_KM = 3.0    # beyond this, worth eyeballing: trailhead, or a typo?
NOISE = {"trail", "trails", "loop", "path", "the", "and", "to", "via", "route", "way"}
# Landform words that name a *kind* of place rather than which one. Two names sharing only
# these are not thereby the same place.
GENERIC = {
    "lake", "lakes", "creek", "falls", "fall", "mountain", "mount", "mt", "peak", "ridge",
    "butte", "point", "pass", "basin", "river", "park", "hill", "rock", "bridge", "meadow",
    "meadows", "valley", "glacier", "arm", "divide", "canyon", "gorge", "bay", "island",
    "state", "camp", "hut", "lookout", "dome", "summit", "north", "south", "east", "west",
    "upper", "lower", "big", "little", "old", "new",
}

# A hike named for a lake sits AT the lake -- it does not top out on the peak of the same
# name 3 km away. Sharing a distinctive token is not enough: "Colchuck Lake" and "Colchuck
# Peak" both contain "colchuck", and taking the peak's elevation put the lake at 8,704 ft.
# So a peak's `ele` is only usable when the trail is itself named for a high point.
SUMMIT_WORDS = {"peak", "mountain", "mount", "mt", "butte", "hill", "dome", "ridge",
                "lookout", "point", "rock", "divide", "benchmark", "knob", "tower", "si"}
# Above this, a disagreement is far more likely to be a bad match than a bad guess, so it is
# reported for review rather than applied. The honest deltas all came in well under it.
MAX_AUTO_DELTA_FT = 500


def norm(name: str) -> str:
    name = re.sub(r"#\d+", " ", name)                  # OSM trail numbers: 'Artist Ridge Trail #669'
    name = re.sub(r"\([^)]*\)", " ", name)
    name = name.replace("'s", "s").replace("’s", "s").replace("&", "and")
    words = [w.lower() for w in re.findall(r"[A-Za-z]+", name)]
    return " ".join(w for w in words if w not in NOISE)


def name_score(a: str, b: str) -> float:
    """Token-aware similarity.

    Character similarity alone is not safe here: 'Chain Lakes Loop' and 'Maiden Lake' share
    enough letters to clear any sensible ratio floor, and matching them moved a trailhead 5 km.
    So a pair must agree on a *distinctive* token -- the part of the name that is not a generic
    landform word -- before its character ratio is even consulted.
    """
    na, nb = norm(a), norm(b)
    if not na or not nb:
        return 0.0
    if na == nb:
        return 1.0

    ta, tb = set(na.split()), set(nb.split())
    da, db = ta - GENERIC, tb - GENERIC
    if da and db:
        if not (da & db):
            return 0.0                      # 'chain' vs 'maiden': different places
    elif not (ta <= tb or tb <= ta):
        # Both names are entirely generic ('Blue Lake', 'Park Butte'). Nothing distinguishes
        # them but the words themselves, so demand one be a subset of the other.
        return 0.0

    ratio = SequenceMatcher(None, na, nb).ratio()
    if na in nb or nb in na:
        ratio = max(ratio, 0.92)
    jaccard = len(ta & tb) / len(ta | tb)
    return max(ratio, jaccard)


def km(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = math.radians(lat2 - lat1), math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def centre(e: dict) -> tuple[float, float] | None:
    if "lat" in e and "lon" in e:
        return e["lat"], e["lon"]
    if "center" in e:
        return e["center"]["lat"], e["center"]["lon"]
    return None


def kind(tags: dict) -> str:
    if tags.get("natural") == "peak":
        return "peak"
    if tags.get("waterway") == "waterfall":
        return "waterfall"
    if tags.get("natural") == "water":
        return "water"
    if tags.get("highway"):
        return "path"
    return "other"


def load_features() -> list[dict]:
    feats = []
    for f in sorted(CACHE.glob("cluster-*.json")):
        for e in json.loads(f.read_text(encoding="utf-8"))["elements"]:
            c = centre(e)
            if not c or "name" not in e.get("tags", {}):
                continue
            feats.append({"name": e["tags"]["name"], "tags": e["tags"],
                          "lat": c[0], "lon": c[1], "kind": kind(e["tags"]), "id": e.get("id")})
    return feats


def elevation_ft(tags: dict) -> int | None:
    raw = tags.get("ele")
    if not raw:
        return None
    try:
        return round(float(str(raw).split()[0]) * M_TO_FT)
    except ValueError:
        return None


def match(trail: dict, feats: list[dict]) -> dict:
    near = [f for f in feats if km(trail["lat"], trail["lon"], f["lat"], f["lon"]) <= SEARCH_KM]
    scored = []
    for f in near:
        s = name_score(trail["name"], f["name"])
        if s >= NAME_FLOOR:
            scored.append({**f, "score": s, "km": km(trail["lat"], trail["lon"], f["lat"], f["lon"])})
    scored.sort(key=lambda x: (-x["score"], x["km"]))
    best = {"peak": None, "anchor": None, "paths": [], "all": scored}
    for f in scored:
        if f["kind"] == "peak" and elevation_ft(f["tags"]) and not best["peak"]:
            best["peak"] = f
        if f["kind"] in ("peak", "water", "waterfall") and not best["anchor"]:
            best["anchor"] = f
        if f["kind"] == "path":
            best["paths"].append(f)
    return best


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="rewrite data/trails.json")
    args = ap.parse_args()

    if not list(CACHE.glob("cluster-*.json")):
        print("no cache -- run scripts/osm_fetch.py first")
        return 1

    trails = json.loads(TRAILS.read_text(encoding="utf-8"))
    feats = load_features()
    print(f"{len(feats)} named OSM features, {len(trails)} trails")

    rows, changes, unmatched, dog_flags, edits = [], [], [], [], {}
    for t in trails:
        m = match(t, feats)
        if not m["all"]:
            unmatched.append(t)
            continue

        applied = []
        # --- summit elevation -------------------------------------------------
        osm_ele = elevation_ft(m["peak"]["tags"]) if m["peak"] else None
        delta = osm_ele - t["highPointElevationFt"] if osm_ele else None
        is_summit_hike = bool(set(norm(t["name"]).split()) & SUMMIT_WORDS)
        held = None
        if osm_ele and delta:
            if not is_summit_hike:
                held = "not a summit hike -- trail is named for a lake, basin or pass"
            elif abs(delta) > MAX_AUTO_DELTA_FT:
                held = f"delta {delta:+,} ft exceeds the {MAX_AUTO_DELTA_FT} ft auto limit"
            else:
                applied.append(("highPointElevationFt", t["highPointElevationFt"], osm_ele))
                edits.setdefault(t["id"], {})["highPointElevationFt"] = osm_ele

        # --- coordinates: reported for review, never rewritten -----------------
        a = m["anchor"]
        moved = a["km"] if a and a["km"] > DISTANCE_FIX_KM else None

        # --- reported only ----------------------------------------------------
        dogs = {f["tags"]["dog"] for f in m["all"] if "dog" in f["tags"]}
        if dogs:
            osm_allows = not dogs <= {"no"}
            if osm_allows != t["dogsAllowed"]:
                dog_flags.append((t["id"], t["dogsAllowed"], sorted(dogs)))
        sac = sorted({f["tags"]["sac_scale"] for f in m["all"] if "sac_scale" in f["tags"]})

        rows.append({
            "id": t["id"], "name": t["name"],
            "osm": (m["peak"] or a or m["all"][0])["name"],
            "score": (m["peak"] or a or m["all"][0])["score"],
            "km": round((m["peak"] or a or m["all"][0])["km"], 1),
            "ele_old": t["highPointElevationFt"], "ele_new": osm_ele, "delta": delta,
            "held": held,
            "moved": moved, "paths": len(m["paths"]), "sac": ",".join(sac),
            "dogs": ",".join(sorted(dogs)),
        })
        if applied:
            changes.append((t["id"], applied))

    if args.apply and edits:
        n = apply_field_edits(TRAILS, edits)
        print(f"rewrote {n} field(s) across {len(edits)} trail(s)")

    write_report(rows, changes, unmatched, dog_flags, args.apply)
    print(f"matched {len(rows)}, unmatched {len(unmatched)}, "
          f"trails changed {len(changes)}, dog conflicts {len(dog_flags)}")
    print(f"report: {REPORT.relative_to(ROOT)}")
    return 0


def write_report(rows, changes, unmatched, dog_flags, applied: bool) -> None:
    L = []
    L.append("# OSM reconciliation report\n")
    L.append("Source: OpenStreetMap via Overpass, ODbL. Generated by `scripts/osm_match.py`.\n")
    L.append(f"Mode: **{'APPLIED to trails.json' if applied else 'report only'}**\n")
    L.append(f"- matched: {len(rows)} / {len(rows) + len(unmatched)}")
    L.append(f"- trails with at least one corrected field: {len(changes)}")
    L.append(f"- dog-access conflicts (reported, never applied): {len(dog_flags)}")
    L.append(f"- unmatched: {len(unmatched)}\n")

    eles = [r for r in rows if r["delta"] and not r["held"]]
    if eles:
        eles.sort(key=lambda r: -abs(r["delta"]))
        L.append("## Summit elevation corrected\n")
        L.append("My hand-entered guess against the `ele` tag on the matched peak node.\n")
        L.append("| trail | OSM peak | mine (ft) | OSM (ft) | delta |")
        L.append("|---|---|--:|--:|--:|")
        for r in eles:
            L.append(f"| {r['name']} | {r['osm']} | {r['ele_old']:,} | {r['ele_new']:,} | {r['delta']:+,} |")
        L.append("")
        errs = [abs(r["delta"]) for r in eles]
        L.append(f"Median error {sorted(errs)[len(errs)//2]:,} ft, worst {max(errs):,} ft.\n")

    held = [r for r in rows if r["held"]]
    if held:
        held.sort(key=lambda r: -abs(r["delta"] or 0))
        L.append("## Elevation NOT applied\n")
        L.append("A peak matched by name, but taking its elevation would have been wrong or "
                 "unverifiable. Left exactly as it was -- check by hand if you care.\n")
        L.append("| trail | OSM peak | mine (ft) | OSM (ft) | why not |")
        L.append("|---|---|--:|--:|---|")
        for r in held:
            L.append(f"| {r['name']} | {r['osm']} | {r['ele_old']:,} | {r['ele_new']:,} "
                     f"| {r['held']} |")
        L.append("")

    moved = [r for r in rows if r["moved"]]
    if moved:
        moved.sort(key=lambda r: -r["moved"])
        L.append("## Coordinates worth eyeballing\n")
        L.append(f"Stored point is more than {DISTANCE_FIX_KM} km from the named feature. "
                 "Reported, not changed -- a trailhead legitimately sits below the summit it "
                 "climbs, so only the large distances here suggest a typo.\n")
        L.append("| trail | OSM feature | distance |")
        L.append("|---|---|--:|")
        for r in moved:
            L.append(f"| {r['name']} | {r['osm']} | {r['moved']:.1f} km |")
        L.append("")

    if dog_flags:
        L.append("## Dog access: OSM disagrees\n")
        L.append("Reported only. OSM tags one way at a time and is sparse here, so this is a "
                 "prompt to check the agency rule, not a correction.\n")
        L.append("| trail | catalog says | OSM tags |")
        L.append("|---|---|---|")
        for tid, cur, tags in dog_flags:
            L.append(f"| {tid} | dogsAllowed={str(cur).lower()} | {', '.join(tags)} |")
        L.append("")

    if unmatched:
        L.append("## No confident OSM match\n")
        L.append("Left exactly as they were.\n")
        for t in unmatched:
            L.append(f"- {t['name']} ({t['id']}) -- {t['region']}")
        L.append("")

    L.append("## Every matched trail\n")
    L.append("| trail | OSM name | score | dist | named ways | sac_scale |")
    L.append("|---|---|--:|--:|--:|---|")
    for r in sorted(rows, key=lambda r: r["id"]):
        L.append(f"| {r['name']} | {r['osm']} | {r['score']:.2f} | {r['km']} km | "
                 f"{r['paths']} | {r['sac'] or '--'} |")
    REPORT.write_text("\n".join(L) + "\n", encoding="utf-8")


if __name__ == "__main__":
    raise SystemExit(main())
