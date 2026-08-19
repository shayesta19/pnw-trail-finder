"""
Merge WTA hike stats that YOU pasted into the catalog.

WTA's robots.txt disallows ClaudeBot, so nothing here fetches wta.org -- this script reads a
local file you fill in by hand. You reading WTA pages in your own browser and copying the
numbers out is ordinary use of the site; a crawler is what they asked not to have.

    1. Open a hike page on wta.org.
    2. Copy the stats block into scripts/wta-paste.txt (see the format below).
    3. python scripts/wta_merge.py           # report only, writes scripts/wta-report.md
       python scripts/wta_merge.py --apply   # also rewrite data/trails.json

Format -- one block per hike, separated by a line of three or more dashes. Field order does
not matter and unknown lines are ignored, so pasting the whole stats block verbatim is fine:

    Mount Si
    Length: 8.0 miles, roundtrip
    Elevation Gain: 3150 ft
    Highest Point: 3900 ft
    Dogs allowed on leash
    Parking Pass/Entry Fee: Discover Pass
    ---
    id: lake-serene
    Lake Serene
    Length: 8.2 miles of trails
    Elevation Gain: 2000 ft
    Highest Point: 2521 ft

The first non-field line is the hike name. Add an explicit `id:` line when the WTA name and
the catalog name differ enough that the fuzzy match would miss or, worse, pick wrong.
"""

import argparse
import json
import pathlib
import re
from difflib import SequenceMatcher

from catalog_edit import apply_field_edits

ROOT = pathlib.Path(__file__).resolve().parent.parent
TRAILS = ROOT / "src/main/resources/data/trails.json"
PASTE = ROOT / "scripts/wta-paste.txt"
REPORT = ROOT / "scripts/wta-report.md"

NAME_FLOOR = 0.70
NOISE = {"trail", "trails", "loop", "the", "and", "to", "via", "lookout", "hike"}

# WTA writes "8.0 miles, roundtrip" / "3.4 miles of trails" / "12.0 miles, one-way".
RE_LENGTH = re.compile(r"length\s*:?\s*([\d.]+)\s*miles?\s*(?:,\s*(roundtrip|one-way))?", re.I)
RE_GAIN = re.compile(r"(?:elevation\s*)?gain\s*:?\s*([\d,]+)\s*(?:ft|feet)", re.I)
RE_HIGH = re.compile(r"highest\s*point\s*:?\s*([\d,]+)\s*(?:ft|feet)", re.I)
RE_ID = re.compile(r"^id\s*:\s*([a-z0-9-]+)\s*$", re.I)
RE_PASS = re.compile(r"(discover pass|northwest forest pass|national park pass|sno-?park|no pass|permit)", re.I)
RE_DOGS_YES = re.compile(r"dogs?\s+allowed", re.I)
RE_DOGS_NO = re.compile(r"dogs?\s+not\s+allowed|no\s+dogs", re.I)
# Any line that is purely a stat should not be mistaken for the hike name.
RE_FIELDISH = re.compile(r"^(length|elevation|highest|dogs?|parking|pass|permit|id|coordinates|"
                         r"features|season|land\s*manager)\b", re.I)


def norm(name: str) -> str:
    name = re.sub(r"\([^)]*\)", " ", name).replace("'s", "s").replace("&", "and")
    words = [w.lower() for w in re.findall(r"[A-Za-z]+", name)]
    return " ".join(w for w in words if w not in NOISE)


def name_score(a: str, b: str) -> float:
    na, nb = norm(a), norm(b)
    if not na or not nb:
        return 0.0
    if na == nb:
        return 1.0
    r = SequenceMatcher(None, na, nb).ratio()
    return max(r, 0.92) if (na in nb or nb in na) else r


def parse_blocks(text: str) -> list[dict]:
    out = []
    for raw in re.split(r"^\s*-{3,}\s*$", text, flags=re.M):
        lines = [ln.strip() for ln in raw.splitlines() if ln.strip()]
        if not lines:
            continue
        rec: dict = {"raw": raw.strip()}
        for ln in lines:
            if m := RE_ID.match(ln):
                rec["id"] = m.group(1)
                continue
            if m := RE_LENGTH.search(ln):
                rec["miles"] = float(m.group(1))
                rec["miles_kind"] = (m.group(2) or "").lower() or "unstated"
                continue
            if m := RE_GAIN.search(ln):
                rec["gain"] = int(m.group(1).replace(",", ""))
                continue
            if m := RE_HIGH.search(ln):
                rec["high"] = int(m.group(1).replace(",", ""))
                continue
            if RE_DOGS_NO.search(ln):
                rec["dogs"] = False
                continue
            if RE_DOGS_YES.search(ln):
                rec["dogs"] = True
                continue
            if m := RE_PASS.search(ln):
                rec["pass"] = m.group(1).lower()
                continue
            if "name" not in rec and not RE_FIELDISH.match(ln):
                rec["name"] = ln
        if "name" in rec or "id" in rec:
            out.append(rec)
    return out


def resolve(rec: dict, trails: list[dict]) -> tuple[dict | None, float]:
    if "id" in rec:
        for t in trails:
            if t["id"] == rec["id"]:
                return t, 1.0
        return None, 0.0
    best, score = None, 0.0
    for t in trails:
        s = name_score(rec.get("name", ""), t["name"])
        if s > score:
            best, score = t, s
    return (best, score) if score >= NAME_FLOOR else (None, score)


# WTA is the *Washington* Trails Association, so its hike pages will not have the Oregon
# entries. Templating those would just invite blocks that can never be filled in.
OREGON_REGIONS = {"Oregon Cascades", "Oregon Coast", "Willamette Valley", "Crater Lake"}


def write_template(trails: list[dict], scope: str) -> None:
    picked = [t for t in trails if scope == "all" or t["region"] not in OREGON_REGIONS]
    blocks = []
    for t in picked:
        blocks.append(
            f"id: {t['id']}\n"
            f"{t['name']}\n"
            f"Length: {t['roundTripMiles']} miles, roundtrip\n"
            f"Elevation Gain: {t['elevationGainFt']} ft\n"
            f"Highest Point: {t['highPointElevationFt']} ft"
        )
    header = (
        "# Paste WTA stats over these values. Everything below is the catalog's CURRENT\n"
        "# hand-entered guess, so a line you do not touch reports as 'no change'.\n"
        "# Delete blocks you have not checked -- an unedited block is not evidence.\n"
        f"# {len(picked)} Washington trails.\n\n"
    )
    PASTE.write_text(header + "\n---\n".join(blocks) + "\n", encoding="utf-8")
    print(f"wrote {PASTE.relative_to(ROOT)} with {len(picked)} blocks")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="rewrite data/trails.json")
    ap.add_argument("--file", type=pathlib.Path, default=PASTE)
    ap.add_argument("--template", choices=("wa", "all"),
                    help="write a skeleton wta-paste.txt prefilled with current values")
    args = ap.parse_args()

    if args.template:
        write_template(json.loads(TRAILS.read_text(encoding="utf-8")), args.template)
        return 0

    if not args.file.exists():
        print(f"nothing to merge -- create {args.file.relative_to(ROOT)} first.")
        print(__doc__.split("Format --")[1].rstrip())
        return 1

    trails = json.loads(TRAILS.read_text(encoding="utf-8"))
    records = parse_blocks(args.file.read_text(encoding="utf-8"))
    print(f"{len(records)} pasted blocks, {len(trails)} catalog trails")

    applied, skipped, unresolved, edits = [], [], [], {}
    for rec in records:
        trail, score = resolve(rec, trails)
        if not trail:
            unresolved.append((rec, score))
            continue
        diffs = []
        # WTA's "roundtrip" is directly comparable; "one-way" needs doubling to match the
        # field's meaning, and an unstated length is not worth guessing about.
        if "miles" in rec:
            miles = rec["miles"] * 2 if rec["miles_kind"] == "one-way" else rec["miles"]
            if rec["miles_kind"] == "unstated" and abs(miles - trail["roundTripMiles"]) > 0.05:
                skipped.append((trail["id"], "length given without roundtrip/one-way"))
            elif abs(miles - trail["roundTripMiles"]) > 0.05:
                diffs.append(("roundTripMiles", trail["roundTripMiles"], round(miles, 1)))
        for key, field in (("gain", "elevationGainFt"), ("high", "highPointElevationFt")):
            if key in rec and rec[key] != trail[field]:
                diffs.append((field, trail[field], rec[key]))
        if "dogs" in rec and rec["dogs"] != trail["dogsAllowed"]:
            diffs.append(("dogsAllowed", trail["dogsAllowed"], rec["dogs"]))
        if "pass" in rec:
            needs = rec["pass"] not in ("no pass",)
            if needs != trail["permitRequired"]:
                # A Discover Pass is a parking fee, not a permit that rations entry. Flag it
                # rather than applying, because the two mean different things to the chain.
                skipped.append((trail["id"], f"pass '{rec['pass']}' vs permitRequired="
                                             f"{str(trail['permitRequired']).lower()}"))
        if diffs:
            applied.append((trail, score, diffs))
            edits.setdefault(trail["id"], {}).update({f: v for f, _, v in diffs})

    if args.apply and edits:
        n = apply_field_edits(TRAILS, edits)
        print(f"rewrote {n} field(s) across {len(edits)} trail(s)")

    write_report(applied, skipped, unresolved, args.apply)
    print(f"changed {len(applied)}, flagged {len(skipped)}, unresolved {len(unresolved)}")
    print(f"report: {REPORT.relative_to(ROOT)}")
    return 0


def write_report(applied, skipped, unresolved, did_apply: bool) -> None:
    L = ["# WTA reconciliation report\n",
         "Source: hike stats pasted by hand from wta.org into `scripts/wta-paste.txt`. "
         "Nothing here was crawled.\n",
         f"Mode: **{'APPLIED to trails.json' if did_apply else 'report only'}**\n"]
    if applied:
        L.append("## Corrections\n")
        L.append("| trail | field | catalog | WTA | match |")
        L.append("|---|---|--:|--:|--:|")
        for trail, score, diffs in applied:
            for field, old, new in diffs:
                L.append(f"| {trail['name']} | {field} | {old} | {new} | {score:.2f} |")
        L.append("")
    if skipped:
        L.append("## Flagged, not applied\n")
        for tid, why in skipped:
            L.append(f"- **{tid}** -- {why}")
        L.append("")
    if unresolved:
        L.append("## Could not match to a catalog trail\n")
        L.append("Add an `id:` line to the block to force the match.\n")
        for rec, score in unresolved:
            L.append(f"- \"{rec.get('name', '?')}\" (best score {score:.2f})")
        L.append("")
    if not (applied or skipped or unresolved):
        L.append("Catalog already agrees with everything pasted.\n")
    REPORT.write_text("\n".join(L) + "\n", encoding="utf-8")


if __name__ == "__main__":
    raise SystemExit(main())
