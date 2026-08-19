# pnw-trail-finder

A Spring Boot service that takes a natural language hiking query, extracts hard and soft
constraints, and runs a cost-ordered tool chain over snow, weather, road, and closure data. Returns
ranked trails with the values that were checked.

> **Status: compiles, tests pass, runs.** JDK 21 is installed now. `mvn test` is green (15 tests)
> and `mvn spring-boot:run` serves the UI at <http://localhost:8080>. See
> [Getting it running](#getting-it-running).

## The idea

Ask a language model "is Snow Lake melted out this weekend" and it answers from the season rather
than the year. July at 5,000 ft in a heavy snow year is still snow. The interesting problem is not
generating a plausible trail list -- it is refusing to return a trail that violates something the
hiker actually required.

So the pipeline splits into one probabilistic step and one deterministic one:

```
query -> [ constraint extraction ] -> hard + soft constraints
                                          |
                                          v
                              [ cost-ordered tool chain ]  <- SNOTEL, NWS, USFS, NPS
                                          |
                                          v
                              [ ranker ] -> trails + evidence
```

Only extraction involves a model. Everything downstream is testable code, which means a
hard-constraint violation can be attributed to either a misread query or a mishandled lookup rather
than to the system as an opaque whole.

### Hard vs soft

A **hard constraint** rejects a trail: under 6 miles, snow free, road passable in a sedan, dogs
allowed, no active closure. A **soft constraint** only reorders: prefers waterfalls, prefers the
Snoqualmie Pass area, prefers shorter. Soft constraints can never remove a trail.

Keeping these apart is what makes the eval's headline metric unambiguous -- returning a trail that
violates a hard constraint is a failure with no room for interpretation.

### Cost ordering

`ConstraintDomain` assigns each data source a cost, and `CostOrderedToolChain` runs them cheapest
first. Two things follow:

1. **A source nobody asked about is never queried.** No rain in the query means no forecast call.
2. **Each stage only sees survivors of the cheaper stages.** The free in-memory catalog filter
   usually removes most of the list, so per-trail network sources run a handful of times instead of
   once per trail.

Every response reports what this saved under `diagnostics`, because a claim about cost-ordered tool
use should come with its numbers attached.

### Failing closed

When a lookup returns no data, the constraint is marked **not satisfied** and the trail is dropped.
Failing open -- letting a trail through on a silently missing snow reading -- is exactly the bug the
eval exists to catch, so the code will not do it.

## Layout

| Package | What lives there |
|---|---|
| `domain` | `Trail`, `HardConstraint` / `SoftConstraint` (sealed), `CheckedValue`, `RankedTrail` |
| `extract` | `ConstraintExtractor` interface and the rule-based implementation |
| `conditions` | The four data source interfaces and their record types |
| `fixtures` | Deterministic stand-ins for those sources |
| `tools` | One `FactTool` per `ConstraintDomain` |
| `chain` | `CostOrderedToolChain`, `TrailRanker` |
| `search` | `TrailSearchService`, response records |
| `api` | REST controller |

## API

```http
POST /api/search
Content-Type: application/json

{
  "query": "day hike under 6 miles near Snoqualmie Pass this weekend, no snow, dog friendly, my Civic has to make it",
  "asOf": "2026-08-12",
  "limit": 5
}
```

`asOf` pins "today" so results are reproducible -- important, since answers here depend heavily on
the date. `GET /api/trails` returns the catalog a search was drawn from.

Each returned trail carries a `checks` array: every hard constraint, the value observed for it, and
the source it came from (`SNOTEL:SNQ:WA:SNTL`, `catalog`, `USFS:FR-42`). Rejected trails come back
too, with the first constraint they failed -- "why isn't my favourite trail here" is the question
people actually ask.

## The catalog

`data/trails.json` holds 150 trails across Washington and Oregon, built from the personal list in
`Hikes and trails in Washington and Oregon .txt`. The list has been extended once since, with two
saved-list exports carrying real mileage, difficulty and `[CLOSED]` flags; re-run the classification
in the source file whenever it grows again. Everything on that list is represented, but a few
entries needed a judgement call to become searchable rows:

- **Duplicates were merged.** The list names Hidden Lake and Hidden Lake Lookout, Cascade Pass and
  Sahale Arm, Tolmie Peak and Eunice Lake, Skyline Lake and Skyline Lake Snowshoe. Each pair is one
  trail.
- **Places became their signature hike.** A search over a catalog cannot rank "Leavenworth" or
  "Poulsbo" against a mileage constraint, so an area entry maps to a representative trail there and
  keeps the source name in parentheses: Leavenworth to Icicle Ridge, Stevens Pass to Lanham Lake,
  San Juan to Mount Constitution, Cannon Beach to the Clatsop Loop, Columbia River Gorge to Eagle
  Creek, Lake Chelan to Chelan Butte, Poulsbo to the Big Valley Trail, Crater Lake to Garfield Peak.
- **Areas already covered became regions,** not rows. Mountain Loop Highway, Mount Rainier, Olympic
  National Park and the Mount Baker ski area each name a region or are served by hikes already in
  the list, so they add nothing as separate entries.
- **Silver Falls kept two rows,** the full Trail of Ten Falls and the short South Falls loop, because
  the list names both and they are genuinely different hikes.

Adding Oregon and the drier east side pulled in four `Agency` values (`OR_STATE_PARKS`, `MUNICIPAL`,
`TRIBAL`, `PRIVATE`) and seventeen new region names, twenty-four in all. Regions matter beyond display: the extractor will
only recognise a region the catalog already knows, so a new region name is what makes "hikes in the
Columbia River Gorge" rank the gorge above everything else.

Five entries from the saved-list exports were left out as out of scope: three routes on Mount
Washington in New Hampshire, Mount Katahdin in Maine, Mamquam Falls in British Columbia, a
63-mile road bike loop, and Spirit Falls, which the list itself marks as private property.

`[CLOSED]` flags became **non-blocking** advisories rather than closures. The export carries no
dates and no cause, and several of the flagged trails are plainly seasonal road or snow closures
the road gate already models -- marking them blocking would reject trails on a guess. Flip
`blocking` to true in `data/alerts.json` to make the chain drop them outright.

Trail attributes are approximate and hand-entered -- see the note on fixture data below.

### Correcting the hand-entered numbers

`scripts/` holds two reconciliation tools. Both default to reporting and only touch
`trails.json` when passed `--apply`, so a bad match is visible before it is permanent.

| Script | Source | What it corrects |
|---|---|---|
| `osm_fetch.py` + `osm_match.py` | OpenStreetMap via Overpass (ODbL) | `highPointElevationFt` from surveyed peak nodes; `lat`/`lon` when the stored point is plainly wrong |
| `wta_merge.py` | WTA stats **you** paste into `scripts/wta-paste.txt` | `roundTripMiles`, `elevationGainFt`, `highPointElevationFt`, `dogsAllowed` |

```
python scripts/osm_fetch.py      # ~16 Overpass queries, cached under scripts/.cache/
python scripts/osm_match.py      # writes scripts/osm-report.md
python scripts/osm_match.py --apply
```

**On WTA and AllTrails.** Both were the obvious sources and neither is available to a crawler
here: `wta.org/robots.txt` and `alltrails.com/robots.txt` each carry `User-agent: ClaudeBot`
followed by `Disallow: /`, AllTrails additionally naming `Claude-User` and `Claude-SearchBot`
and disallowing every `/api*` path to everyone. WTA also sets `Content-Signal: ai-train=no,
use=reference`. So `wta_merge.py` fetches nothing -- it parses a file you fill in from your own
browser, which is ordinary use of a site rather than the crawling it asked not to have.

What OSM is *not* used for is as telling. `dogsAllowed` is reported and never applied, because
the `dog` tag is sparse and describes one way out of the many that make up a hike -- a stray
`dog=no` should not silently reject a trail. `roundTripMiles` is left alone entirely: a hike is
many OSM ways, out-and-back versus loop is not recoverable from tags, and any mileage computed
from that would be a guess wearing a citation. Those two fields are what the WTA paste route is
for.

## Fixture data

The four sources are backed by stand-ins, toggled by `trailfinder.sources`.

Snow and weather use a seasonal cosine peaking end of July rather than fixed or random values. A
flat stand-in would make the tool chain look pointless -- every query returning the same answer
whatever the date -- so the fixtures at least behave the way the real feeds do. Roads and alerts
come from JSON with seasonal gate windows and date-bounded closures.

**Not real data.** In particular the SNOTEL station ids are placeholders, and the trail-to-station
mapping is hardcoded rather than a nearest-station query. Two of the nineteen stations -- the Puget
lowland and Oregon coast entries -- stand for no real station at all: nobody sites a SNOTEL at 500
ft, but an unmapped station makes the snow tool fail closed, and "no snow reading" is the wrong
answer to give about Discovery Park. Trail mileage, gain, elevations and drive times are hand-entered
approximations, good enough to exercise the constraint logic and not good enough to plan by. Swapping
in live clients means implementing four interfaces in `conditions/ConditionSources.java` and
changing nothing above that line.

Set `trailfinder.fixtures.snow-year-offset-ft` to shift the modelled snow line and simulate a heavy
or light snow year without touching any other input.

## Getting it running

Needs **JDK 21** (Spring Boot 3.5). To install:

```
winget install --id EclipseAdoptium.Temurin.21.JDK --exact --silent \
  --accept-package-agreements --accept-source-agreements
```

Temurin 21 is on the PATH on this machine, so `mvn` picks it up with no further setup:

```powershell
mvn test
mvn spring-boot:run
```

If another JDK ever takes over `JAVA_HOME`, point Maven back at 21 for this project only rather than
changing it system wide:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12-hotspot"
```

No API key is needed. The rule-based extractor is the default and everything runs without
credentials.

## Where this is going

**Done:** domain model, rule-based extraction, four tools, cost-ordered chain with pruning and
per-stage tracing, ranking, REST layer, fixture sources, unit tests for extraction and the chain,
and a 102-trail catalog covering Washington and Oregon.

~~**Compile and run it.**~~ Done -- the suite is green and the service serves the UI.

**Next, roughly in order:**

1. **LLM extractor.** `ConstraintExtractor` has one implementation. The second needs an `LlmClient`
   seam so the prompt-building and JSON-parsing logic stays unit-testable with a fake, leaving only
   the HTTP call needing a key.
3. **Eval harness.** Generate queries with known hard constraints, run them through the service,
   measure the fraction of returned trails violating at least one. Baseline: a single-shot LLM with
   no tools. The rule-based extractor is a useful third data point -- if the model cannot beat
   regexes on constraint recall, it is not earning its place in the pipeline.
4. **Integration test** over the real catalog and fixtures, end to end through the controller.
5. **Split out `trails-mcp`** (project 10) once the `ConditionSources` interfaces have stopped
   moving. Real SNOTEL, NWS, USFS, and NPS clients live there, wrapped as MCP tools.

### Known gaps

- No `Trail` catalog validation -- a bad `snotelStationId` or `roadId` in the JSON fails silently at
  request time as "no data" rather than at startup. With 102 trails referencing 19 stations and 33
  roads by string, this is now the most likely way to break the catalog. Cross-checked by hand for
  the current data; it wants a startup check.
- `RuleBasedConstraintExtractor` has no notion of negation beyond the dog case.
- Ranking weights are hardcoded guesses, currently unjustified by anything measured.
