# Self-created 2, round 4: it was not there yesterday

Supersedes parts of `docs/SELF_CREATED_2_R3.md` (D-108, D-109, D-110's night signs, D-111's tiers, T1 to T6, R3-P's
"sign by session 3"). Everything round 3 built inside the places (shapes, answers, books, depths) stays.

## Status

Plan. Tasks and waves at the end.

## What Mariano said (2026-12-09, after 1.6.0-self-created.2; his words are the brief)

1. He likes that there are many more structures, but they are spammed: a new world, a 3 minute walk, 4 structures;
   about 8 of the kinds within a few minutes of joining.
2. Breadcrumbs should be barely noticeable: "someone would follow them not knowing they are breadcrumbs but suspecting
   it". Now they are obvious. "The breadcrumbs directly are a piece of shit."
3. "Structures should develop while the game is developing, the more the player plays the more might be generated."
4. The whole goal is panic. Spam reads as a badly made mod. "There is no horror logic left."
5. It no longer feels like you are not alone; it feels like structures generated at world generation. Too predictable,
   too obvious. He likes the liminal places themselves.
6. The bigger the structure, the further it should be from spawn.
7. Not a revert: "I'm not saying before was better."

## Diagnosis

Round 3 answered "impossible to find" (R3's item 4) with three things that together removed the horror:
1. **From creation** (D-108): every place exists from minute one, so nothing ever changes; the world reads as a
   structure mod's worldgen, not as someone else's doing.
2. **Density** (D-109 and what shipped past it: 17 and 18 at 14 / 5, 20 at 24 / 10, rays 6 / 416 / 448): 3.3 places a
   km², the nearest within 640 of spawn in 90 % of worlds. A sprint of 3 minutes covers about 1 000 blocks.
3. **Loud** (D-110, D-111): noon-lit chunk squares readable at 200 at night; three crumb lines a place, dead straight,
   glowstone, lit holes every 16, dead ground. Shipped spacings 16 / 24 / 32, tighter than the plan's 16 / 32 / 56.

Round 2's failure stays true: a stage gate on worldgen alone leaves the land of the first hours empty forever. So the
fix is neither R2 nor R3: places must be able to **arrive in land that already exists**.

## Decisions

| ID | Decision | Why |
| --- | --- | --- |
| D-125 | **Places arrive with play.** Every candidate site has an arrival hour (below). Worldgen builds a site only if the world's clock has reached it; otherwise the site is kept as *pending*. A pending site whose hour has come is built at runtime into the existing land, out of everyone's view, far from every base (the *arrival*, R4-1). Supersedes D-108 ("from creation") and amends D-093 ("nothing generated at runtime") for the places and their crumbs only | His item 3 and 5. "It was not there yesterday" is the base mod's whole grammar (he was here while you were away) at the scale of the places |
| D-126 | **Nothing in the first hours.** No place and no crumb, by worldgen or arrival, before the world is at Traces **and** has 2.0 played hours. A new world's first walk is vanilla | His item 1. Dread needs a baseline of normal |
| D-127 | **Far fewer.** Final density (every site arrived) about 1 place a km² of land from 900 to 3 000 from spawn (was 3.3), none within 600 of spawn, no two places within 640 of each other (the kit's spacing rule, `Decided.NEAR`, raised from 96: candidates may stay dense, the rule thins them deterministically) | His item 1 and 4 |
| D-128 | **Bigger is farther and later.** Each kind and size has a size class with a minimum distance from spawn and a minimum arrival hour (table below) | His item 6; and a huge thing near home in hour 3 has nowhere left to go |
| D-129 | **It comes closer.** Among sites of one size class, the arrival hour rises as the distance to spawn falls inside the class's band: far ones first, the ones nearest home last | Escalation the player can feel across sessions |
| D-130 | **Arrivals are aimed and rationed.** At most one arrival per 2 played hours and per in-game day; the scheduler prefers a due site within 300 of where a participant has walked in the last 3 played hours (and still out of view now), so an arrival is met, not wasted. If the ration allows, the last arrival is over 4 played hours old and no due site is near a path, it advances the hour of a deferred site near a path whose class's earliest hour has passed. The first arrival of a world is forced between hour 2.5 and 4 the same way: among small sites near a travelled path, the one farthest from home (D-129 holds) | D-107's lesson holds (rarity alone is not the goal: meeting it is), without spam |
| D-131 | **Crumbs v2: his original brief.** One line a place at most, for about half the places; single old blocks only (round 3's *far* tier objects), 96 to 144 apart, wandering up to 12 either side of the line, no glowstone, no lit holes, no dead ground, no canopy holes, no mid or near tier; a redstone torch on at most one in three; the line starts 96 from the place and is at most 480 long. A crumb line exists only for a place that exists (worldgen with it, or laid at its arrival) | His item 2 and R3's item 7, read again: "a path you hardly notice, very far apart ... could pass for normal, but a bit suspicious" |
| D-132 | **Quiet signs.** The lighting fault is one chunk-aligned 16 x 16 at the way in only (no lit floors, no lit strips of sea, no line of lit squares), level lowered so it reads at 64 to 96 at night and not at 200. The day cuts stay. Apex lights stay on the large and huge classes only | His item 5: "way too obvious" |
| D-133 | **Old worlds.** Chunks already generated keep what they have. Decisions already kept as *made* stay made (their crumbs stay v1). New decisions follow this round. Mariano tests on a new world | D-117 |

## A site's states (R4-0; exact, because three askers race)

1. **Undecided.** Nobody asked yet.
2. **Decided, start chunk not generated.** The siting answer is kept (as today), with its class and arrival hour.
   `h >= a` is evaluated **when the start chunk generates**, never earlier: `/locate`, a crumb or a test asking first
   must not freeze it either way.
3. **Deferred.** The start chunk generated while `h < a` (or the clock shut): no start. Saved as its own flag in
   `Sc2Data` (today's `Decided` cannot tell). Only an arrival can build it.
4. **Built** (by worldgen in state 2 with `h >= a`, or by an arrival from state 3): known, as today.
5. **Refused for good** (siting, or an arrival's permanent refusal).

In states 2 and 3 the site is invisible to `/locate`, the crumbs, `Remains.known`, the answers and the director, but it
**does** count for the spacing rule. Large and huge sites are **worldgen-only** unless the spike (R4-X) clears them: a
deferred large or huge site is refused for good.

Every number of this round (clock-open hour, the hours' table, the ration, the path radius, distances) is config
(`sections.sc34`, opaque keys, versioned), so a playtest can retune without a rebuild.

## The clock

`h`: the world's played hours, counted on the server thread while at least one participant is online (not while the
server is empty; dev fast mode divides as for the director). Saved with the world (`Sc2Data`), published in `Snapshot`
(with the stage, as today, every 100 ticks). R4-0: use the director's played-time clock if one already exists and is
world-level; otherwise add it. The clock is *open* when the stage is at least Traces and `h` is at least 2.0 (D-126).

## Size classes, distance, arrival hour (D-128, D-129)

| class | what (R4-0 maps every kind and variant) | min distance from spawn and origin | earliest hour | band (for D-129) |
| --- | --- | --- | --- | --- |
| small | 16 at 63, 20 at 64, 17's notch form | 600 | 2.0 | 600 to 1 400 |
| medium | 16 at 95, 16d, 17, 18, 20 at 96 and 128 | 1 000 | 4 | 1 000 to 2 200 |
| large | 16 at 127, 20 at 192, 19 | 1 800 | 8 | 1 800 to 3 600 |
| huge | 16 at 191 | 3 000 | 14 | 3 000 to 5 000 |

A site whose shape is of a class that may not stand at its distance takes the largest size that may (a kind with no
smaller size is refused there).

**Arrival hour** of a site, fixed when it is decided (kept in `Decided`, never recomputed):

`a = earliest(class) + 26 * (0.65 * r + 0.35 * n)`, where `r` is a hash of the site's seed in [0, 1) and `n` is the
site's nearness in its band (1 at the band's near edge, 0 at its far edge and beyond). So the last sites arrive at
about hour 28 to 40, the near ones late.

- **Worldgen** (a chunk generating now): the site is built iff the clock is open and `h >= a`. Else it is *pending*:
  no start, its decision kept with its arrival hour, shape and box.
- **Arrival** (R4-1): a pending site with `h >= a` is *due*.

## Arrivals (R4-1; the runtime build)

- **When.** D-130's ration. Checked every 200 ticks. Nothing while asleep (`Remains.awake` false), the switch off,
  Ending D's last minute.
- **Which.** Due pending sites, ordered: within 300 of a participant's travelled path of the last 3 played hours
  first (a coarse per-region trail kept in memory and saved small), then by arrival hour.
- **Where it may.** Never: any participant within 320 of the box (horizontally) or the box inside any participant's
  view distance plus 32; any base (`Bases`) within 256 of the box; any block a player placed or broke in the box or within 8 of it, by the mod's own tracker (`TrapContext.placedByPlayer` and what 32c
  uses for "never within 8 of a block a player placed"; `TraceService`'s vetoes apply): refused for good; any chunk of
  the box with vanilla `InhabitedTime` over a threshold R4-1 sets after checking how 26.3 accrues it (it must not
  refuse land a player merely walked through); the Nether, the End. A site not buildable now waits.
- **How.** The shape is the one `Decided` made over the noise (the same blocks worldgen would write), built through a
  real `StructureStart` attached to its chunks with their references (`Live.startOf` and `Live.placeStart` are
  worldgen's own path on a `ServerLevel`), so whatever reads vanilla starts (spawn overrides, `Visits`, 33's spawning,
  `/locate`) sees an arrived place as a generated one. Written chunk by chunk under tickets, a time budget and chunks a tick set from the spike's measurements (R4-X; first guess 1 chunk a tick); ungenerated chunks of the
  box are generated first, a few a tick. Progress is saved per chunk (resumable after a restart; a half-built place is
  finished before anything else). If a participant comes within 192 while it builds, the rest is written at once.
  Vegetation the box cuts (a tree's top with no trunk, leaves over the box) is removed as worldgen leaves none. Light
  is settled before the place is made known.
- **After.** The place becomes known exactly as a worldgen one (`Sc2Data.Known`, `Remains.known`, the answers, the
  visits, `/locate` through `Decided`). Its crumb line, if it has one, is laid then (R4-C's runtime path), each crumb
  out of view and never in an inhabited chunk.
- **Cost bound.** No tick over 25 ms from an arrival; a 191 never arrives at runtime in land a player has stood within
  96 of (it is refused there: too big to appear unseen).
- **Source rule.** `Live`'s "never game code" test is amended: the arrival's builder is the one allowed game caller.

## Crumbs v2 (R4-C; D-131)

- Line: from the place's sign point toward the world spawn (pinned in the decision); present for a hash-chosen 50 % of
  places; 19 gets none. Starts 96 from the sign, ends at 480 or 256 short of spawn.
- Crumbs: round 3's far-tier object of the place's kind only. Spacing 96 to 144 (hash), up to 12 across the line.
  A redstone torch on at most one in three (never two running); 20's keep the plain torch on one in three. Nothing else
  lights. No dead ground, no cleared canopy, no pillar forms over water (a point over water is skipped).
- Footing rules as round 3.
- New line version 2; version 1 lines already fixed in a world are finished as begun (D-117). Config `sc32` v2:
  `a` 1, `c` 480, `d`/`e`/`f` 96 / 120 / 144 read as min / mid / max spacing, `g`/`h` unused, plus `o` lineShare 0.5,
  `p` across 12, `q` torchEvery 3, `r` startAt 96; `upgrade()` with `keepOrNew`.
- 32b and 32c keep their rules; 32c's spur uses v2 spacing.
- Runtime laying for an arrived place (called by R4-1): the same crumbs written live, each only when out of view.

## Signs (R4-S; D-132)

`Fault`'s lighting fault: one 16 x 16 at the way in, for every kind; level tuned so the gallery's `n64` shows it and
`n200` does not. Each kind that changes blocks takes a new shape version (old starts keep theirs). 20's lit floor, 16d's
lit sea, 19's lit pairs, 16's lit strip: gone in the new versions. Apex light: large and huge only.

## Densities (R4-0; D-127)

Start from: 17 random spread 30 / 12; 18 32 / 14; 20 44 / 18; rays 4, first 640, step 832; 19 from 1 800. The kit's
spacing rule at 640 (D-127); candidates may stay near round 3's density if the rule and the hours give F2. R4-0 measures and moves them to hold the targets.

## Targets (measured; `world.SelfCreated4FindTests`, when asked, 20 default worlds)

- **F1 the first walk.** In a new world (clock shut): zero places and zero crumbs generated, any path. And with
  the clock open at `h` 2.0: zero places within 600 of spawn in every world.
- **F2 not too many.** Every site arrived: 0.7 to 1.3 places a km² of land from 900 to 3 000; at most 2 places within
  1 000 of spawn in 95 % of worlds; no two places within 640.
- **F3 by the hour.** The explorer model (R3's T4 player, sessions of 60 minutes from home, arrivals simulated with
  D-130's rules): a place met (within 96 of its box) by nobody before hour 2.0; by hour 6 by at least 60 %; by hour 12
  by at least 90 %. Places within 1 500 of home at hour 5 / 15 / 30: median 1 / 3 / 6 (within one either way).
- **F4 the three minute sprint.** At `h` 10, a straight 1 000-block run from a random point 600 to 3 000 out: passes
  within 96 of a box in at most 20 % of runs; within 48 of 2 or more crumbs in at most 15 %.
- **F5 bigger is farther.** No site of a class nearer than its minimum; the median distance rises with the class.
- **F6 the crumbs.** Every v2 line: spacing 96 to 144, at most 5 crumbs, none within 96 of the sign, no two torches
  running.

Round 3's T1 to T6 are retired (their tests re-targeted or deleted with a note, never loosened to pass).

## Pacing (R4-P)

Re-measure R3-P's tables with the new presence: `sc01 p` and the reach values re-derived (places are rarer and later),
`keepOrNew`. Must hold: D-070's first hour, DESIGN 4b's rates, D-107's second wave (0.40 to 0.55 a played hour from
Proximity), the hunts' clock. An arrival counts as one of the wave's moments for the 30-minute gap and buys quiet as an
answer does. "A sign by session 3 for 80 %" is replaced by F3. If a bound breaks, move `sc01` first, then ask.

## Spoilers

As D-103: ids and config keys opaque; nothing here is told to Mariano beyond "done", the jar and what to check.

## Tasks

| task | branch | owns | wave | model |
| --- | --- | --- | --- | --- |
| R4-0 kit | `sc4/kit` | the clock, the arrival hour and pending state in `Decided` / `Snapshot` / `Sc2Structure` / `Sc2Data`, size classes and distances in every kind's siting and config, structure set numbers, the 256 rule, `SelfCreated4FindTests` (F1, F2, F5), R3's find tests re-targeted | 1 | opus |
| R4-X spike | `sc4/spike` | measure only: each kind at each size built live into real generated terrain (`-Pask=sc2real`): ms a chunk on the server thread, light settle, what the box edges, fluids, caves and trees look like; says which classes may arrive at runtime and at what budget. Throwaway code, a report appended here | 1 | opus |
| R4-1 arrivals | `sc4/arrivals` | `world.sc2.arrive/**`: the scheduler, the trail, the runtime builder, its saves, the `Live` source rule, its tests and a gallery exhibit; F3 | 2 | opus |
| R4-C crumbs | `sc4/crumbs` | `world.sc2.s32/**` v2, `sc32` v2, the runtime laying entry point, F4's crumb half, F6 | 1 | opus |
| R4-S signs | `sc4/signs` | `kit.Fault` and each kind's sign blocks, new shape versions, the gallery's night views | 2 | opus |
| R4-P pace | `sc4/pace` | `sc01` and the pacing tests | 3 | opus |
| R4-A review, fixes | `sc4/fix-*` | a fresh reader over the merged branch against this file | 4 | opus (review), opus (fixes) |
| R4-V verify, jar | | `tools/check.sh`, CI's full suite, the jar | 5 | sonnet |

After wave 1 (R4-0 and R4-C merged and green): a preview jar. Until R4-1 lands, land generated before a site's hour
stays empty (the arrivals fill it).

Each task: branch from `self-created` (wave 2 and later from `self-created` after the earlier wave's merge), unit tests
and the changed packages' game tests locally (`tools/check.sh`, `--max-workers=2`), an "As built" section appended
here, merged into `self-created`. Never `main`.
