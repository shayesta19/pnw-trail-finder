"""
Surgical field edits to data/trails.json.

Round-tripping through json.dumps would reformat all 102 entries -- inline `features` arrays
expanded, `-121.7000` collapsed to `-121.7` -- and bury three real corrections in a thousand
lines of churn. The whole point of a reconciliation report is that the change is reviewable,
so edits are applied as text replacements against the specific field lines that changed and
everything else stays byte for byte identical.
"""

import json
import pathlib
import re


def apply_field_edits(path: pathlib.Path, edits: dict[str, dict[str, object]]) -> int:
    """Rewrite only the named fields of the named trails. Returns the number of lines changed.

    `edits` maps trail id -> {field: new_value}. Raises if a trail or field is not found, so a
    typo fails loudly rather than silently editing nothing.
    """
    # newline="" both ways: without it Python rewrites every line ending to the platform
    # default on save, and a two-field correction shows up as a 1,838-line diff.
    with open(path, encoding="utf-8", newline="") as fh:
        lines = fh.readlines()

    # Index each trail id to the span of lines belonging to its object.
    starts: dict[str, int] = {}
    for i, line in enumerate(lines):
        m = re.match(r'\s*"id":\s*"([^"]+)"', line)
        if m:
            starts[m.group(1)] = i
    order = sorted(starts.items(), key=lambda kv: kv[1])

    changed = 0
    for tid, fields in edits.items():
        if tid not in starts:
            raise KeyError(f"no trail with id {tid!r} in {path.name}")
        begin = starts[tid]
        after = [i for _, i in order if i > begin]
        end = after[0] if after else len(lines)

        for field, value in fields.items():
            pattern = re.compile(rf'^(\s*"{re.escape(field)}":\s*)(.+?)(,?)\s*$')
            for i in range(begin, end):
                m = pattern.match(lines[i].rstrip("\r\n"))
                if not m:
                    continue
                eol = lines[i][len(lines[i].rstrip("\r\n")):]  # keep this file's ending
                new = f"{m.group(1)}{json.dumps(value)}{m.group(3)}{eol}"
                if new != lines[i]:
                    lines[i] = new
                    changed += 1
                break
            else:
                raise KeyError(f"trail {tid!r} has no field {field!r}")

    with open(path, "w", encoding="utf-8", newline="") as fh:
        fh.write("".join(lines))
    return changed
