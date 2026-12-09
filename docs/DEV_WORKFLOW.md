# Dev workflow: the agent playbook

How to build, test and run many worker agents on this repo without melting the laptop. Everything here is about the
pipeline; none of it changes the mod or what a test checks. The same checks run as before: the whole server suite before
anything is merged, the same gallery views, the same reviews. What changed is that the same work costs less.

## The machine

A MacBook Pro (Apple M5, 10 cores, 16 GB RAM) that overheats. What is heavy:

| What | Memory | CPU |
|---|---|---|
| A game test server (`runGameTest`, `runGalleryPlans`) | up to 4.5 GB (4 GB heap) | 2 to 10 cores |
| A game window (`gallery`, `runDevGallery`, client game tests) | 2 to 3 GB | several cores and the GPU |
| A Gradle daemon | 0.3 to 1.2 GB (shrinks when idle) | 1 to 2 cores while compiling |

**At most 2 or 3 heavy workers at once.** The build enforces part of it: game test servers and game windows started by
this build take a **machine-wide slot** (file locks in `~/.gradle/a1016_02-slots`, shared by every worktree), at most
**2 servers and 1 window** at a time. A build that finds them taken prints who holds them and waits. `-Pslots.servers=<n>`
and `-Pslots.windows=<n>` change the limits for one build (CI never waits: it runs one build).

## Commands

| To | Run |
|---|---|
| Compile while editing (seconds; no game) | `./gradlew compileGametestJava` |
| Just the jar, no game tests (seconds when warm) | `tools/build.sh [<branch>]` (`tools/build-cool.sh`: throttled) |
| The local check before a commit or merge | `tools/check.sh` (unit tests + the game tests of what you changed) |
| Run some game tests | `./gradlew runGameTest -Ptests=SelfCreated3FindTests` |
| ... one test | `./gradlew runGameTest -Ptests=SelfCreated3FindTests.someMethod` |
| ... several groups | `./gradlew runGameTest -Ptests=VerifyScCostTests,verify_v12` (all in one test server) |
| A when-asked survey | `./gradlew runGameTest -Ptests=<Class.method> -Pask=sc3fill=4` |
| The whole suite, the jar (what CI runs; the gate before a merge) | `./gradlew build` (or `tools/check.sh --all`) |
| The suite again with nothing changed | `./gradlew runGameTest -Prerun` (otherwise it is up to date) |
| Gallery screenshots, every exhibit and view in one window | `./gradlew gallery -Pgallery=00,16` (`all` for all) |
| A real-terrain client run | `./gradlew gallery -Pask=sc2real -Pask.sc2real.only=<kinds,...>` |

- **`-Ptests`** takes a test id glob (`*`, `?`), a prefix, or a CamelCase class name (optionally `.method`), turned into
  the id the way Fabric names tests (`SelfCreated3FindTests` is `a1016_02_gametest:self_created3find_tests*`). Several
  patterns run in one test server (the game test mod's mixin); a server starts in about 6 seconds. No more `JAVA_TOOL_OPTIONS` or init scripts.
- **`-Pask=<name>[=<value>],...`** sets `-Da1016_02.<name>=<value>` (default `true`) on the test servers and the client
  test run: the surveys and the other switches that only run when asked. A value with commas: `-Pask.<name>=<value>`.
  The surveys stay registered in the suite as before (without their switch they pass at once and cost nothing).
- **Up to date.** `runGameTest` is skipped when nothing it reads changed since its last passing run: the classes and
  resources on its classpath, `src/main/java` (some tests read the sources as text), `-Ptests` and `-Pask`. A failed run
  is never up to date. So a second `./gradlew build` with no change takes seconds, not 8 to 12 minutes, and prints
  `> Task :runGameTest UP-TO-DATE` instead of the "GAME TESTS COMPLETE" lines. **To repeat the suite on purpose** (a
  verifier's "three runs in a row", hunting a flaky test): `./gradlew build -Prerun` each time; every one of
  those runs the whole suite again. `--rerun-tasks` reruns every task, compilation included: for a from-scratch check.
- **Where things are.** Report: `build/gametest-report.xml` (JUnit XML: failure names and messages). After a passing run
  the logs, world and survey files are in `build/run/gameTest-last/`; after a failing run they stay in
  `build/run/gameTest/` (`logs/latest.log`).
- **The gallery window** opens behind what you are using and does not take the focus (SDL hints; Fabric's client game
  tests render at a fixed size and ignore focus, so the PNGs are the same). `-Pgallery.focus` brings back the old way.
  There is no headless path for the window on macOS; `./gradlew runGalleryPlans` (no window) still renders the plans.

## Cost per test

Every game test run writes `build/gametest-cpu.csv` (`-part<N>` per shard): per test, the server thread's CPU spent on
it (`cpu_ms`, setup included), its ticks and its wall time on the server thread, with the run's totals (the whole
process's CPU too) in `#` lines at the end. The JUnit report's `time` is the whole batch's wall time (vanilla runs up
to 50 tests together), so it is not a test's cost. World generation, light and IO run on other threads and are not
credited to a test: a test whose `wall_ms` is far above its `cpu_ms` is waiting on them.

**Budgets relative to the machine.** The CPU-time budgets of VerifyScCostTests, VerifySc2CostTests and VerifyV12DigTests
were written on the Mac; GitHub's runners spend 3 to 4 times as much on the same code. `core/CostBudget` times a fixed
reference workload (allocation, maps and lists of positions, int and double math, block state checks) once per test
server on the server thread (`CpuClock`, warmed up, the 5th percentile of 200 short rounds) and divides it by the Mac's
(`MAC_REFERENCE_US`): the machine factor. A budget is `budget * max(1, factor)`, never looser than written on the Mac or
anything faster. The log line `[verify] cost reference` gives the factor; every failure message states it and the
effective budgets. Counts, sizes and tick limits are not scaled. If the Mac changes, re-measure the constant there.

## Shards

Off by default (one server). `./gradlew runGameTest -Pshards=2` (or `build -Pshards=2`) without `-Ptests` splits the
suite by registered class into **2 test servers that run at the same time** (`runGameTestPart2`, `runGameTestPart3`):
less time, more heat while it runs, balanced by `gradle/gametest-weights.properties`
(server-thread CPU seconds per class from `build/gametest-cpu*.csv`, else batch wall seconds from the reports). Reports: `build/gametest-report-part*.xml`; logs: `build/run/gameTestPart*-last/`.
- More than 2 shards also needs `-Pslots.servers=<n>` and `--max-workers=<n>`.
- `-Prerun` runs the game tests again with nothing changed (with shards, `--rerun` only reaches `runGameTest` itself,
  which then runs just vanilla's `always_pass` after them).
- After a full run, `./gradlew updateGameTestWeights` rewrites the weights so the shards stay even; commit it.
- A test selection may list several globs separated by commas (the game test mod's `GameTestSelectionMixin`).

## Test layers

A test lives in the lowest layer that can check it. Starting a game test server costs seconds and a world costs minutes,
so a check that needs neither doesn't pay for them.

| Layer | Where | Runs with | Needs | Cost |
|---|---|---|---|---|
| 1. Logic | `src/test` | `./gradlew test` | nothing from Minecraft, or only plain classes (BlockPos, Vec3...) | milliseconds |
| 2. Registries | `src/test` + `testing.Mc` | `./gradlew test` | blocks, items, entity types, codecs, vanilla data registries, the mod's registered content (`Mc.boot()`), its initializer (`Mc.mod()`) | ~3 s once per run |
| 3. World | `src/gametest` | `./gradlew runGameTest` | a level, blocks placed, entities, players, ticks, chunks, worldgen, the mod's datapack (data/) | a server; minutes for the suite |

- Write logic as plain functions of their inputs (seed in, result out) and test it in layer 1. A random choice takes its
  seed or `RandomSource` as an argument, so the test is deterministic.
- Property checks: `testing.Sweep` runs a check over many seeded inputs, the same on every run; a failure names its case.
- Unit tests may use the game tests' helpers and fixtures (`src/gametest` is on their classpath).
- A unit test moved down from a game test class `X` goes in `XUnit` in the same package, with every assertion kept.
- The unit layer's JVM takes a machine-wide slot (at most 2, `-Pslots.units=<n>`), like the test servers.

## Writing tests

Most of a test round's time is waiting for the game test suite, so every new test is written to cost little:

1. **Decide apart from the world.** A feature's choices (where, when, which, how big) are plain functions of their
   inputs (seed or `RandomSource`, heights, state) returning a result; the world only carries the result out. Test the
   choices in the unit layer (`./gradlew test`, `testing.Mc`, `testing.Sweep`), as exhaustively as you like.
2. **One small game test per wiring.** A game test checks that the real world calls the function and applies its result
   (one representative case), not every case again. A new game test needs a reason a unit test can't do it.
3. **Never wait a fixed number of ticks.** Wait on the condition the check reads: `succeedWhen`/`until`, light settled
   (`Live.settleLight`), chunks loaded (`TestChunks.load`, which also runs the chunk system's queued work so a new
   entity is visible). A fixed wait passes on a fast machine and fails on a busy CI runner.
4. **Leave nothing behind.** No static state without a reset, no chunk tickets left on, no entities outside the test's
   area. Run order changes between runs and shards.
5. **Read in recorded data, not regenerated worlds.** When a check needs the generator's answers in bulk, record them
   once into a fixture under `src/test/resources` (with a when-asked game test that re-records it) and check against
   that in the unit layer (see `SelfCreated2HeightsTests`'s oracle).
6. **Look at the cost before merging.** `build/gametest-cpu.csv` (and CI's job summary: the 10 most expensive tests of
   each shard) shows what a new test costs. Over a second of server-thread CPU, or a `wall_ms` far above its `cpu_ms`
   (waiting on world generation or light), needs a look before it goes in.

## CI

**CI is the gate for the whole game test suite.** Locally, run `tools/check.sh`: the unit tests plus the game tests of
the packages your branch changed, in one test server (`--dry-run` shows what it would run, `--all` runs everything,
`--cool` throttles). A change to shared code (core, resources, mixins, build files) runs only the unit tests locally
and leaves the suite to CI. Before merging into self-created or main, CI must be green on the branch: push it (main,
self-created and PRs run by themselves) or `gh workflow run build.yml --ref <branch>`, then `gh run watch`.

`.github/workflows/build.yml`: job **build** (the jar and the unit tests) and job **game tests** in two shards on two
runners at once (`./gradlew runGameTest -Pshard=<i>/2`), plus the classes that check the mod's CPU cost against a budget
(VerifyScCostTests, VerifySc2CostTests, VerifyV12DigTests) alone on a third runner (`-Pshard=cost`): on a shared runner,
heavy world generation running before them could push them over their budget. It runs on pull requests, on pushes to `main` and
`self-created`, and by hand (a "quick" switch runs only the build job). A push to any other branch runs nothing, so a
commit never runs twice as push and PR; tags never run; docs-only changes don't run; a newer push cancels the run still
going. Gradle and Loom's Minecraft setup are cached. The repo is public: Actions minutes are free.

## What runs where

- `./gradlew build` compiles, builds the jar and runs **the unit tests and the whole server suite** (`test` and `runGameTest` are wired into `check`).
  CI (`.github/workflows/build.yml`) runs exactly that on every push. Nothing was taken out of it.
- The client game tests (the gallery, the real-terrain runs) open a window and are never part of `build`.

## Rules for workers

1. **Work the fix out completely before testing.** Read, reason, write the whole change; compile with
   `./gradlew compileGametestJava` as you go. A test run is for a finished piece, not for each small edit.
2. **Iterate with `-Ptests`** on the classes you own. When your piece is done, run `tools/check.sh`, then commit.
   Never run the whole suite locally: CI runs it on the merged branch (the gate before a merge).
3. **One game window at a time, machine-wide.** Put every exhibit id and view you need into **one** gallery run.
   Don't re-run the gallery for a small tweak; batch the tweaks.
4. **Own your files.** Each worker gets its own classes, test classes, test environments and doc sections. The shared
   seams are set up front by the orchestrator: the gametest `fabric.mod.json` entries, design-table rows, registration
   lists. Only append to a list you share; `tools/merge-worker.sh` merges the gametest `fabric.mod.json` itself. Don't
   edit shared docs: put the text for them in your report.
5. **Commit after each piece**, with a neutral message (no attribution lines, nothing about the secret layer's contents).
6. **Keep your context lean.** `grep` first, read line ranges, `tail` logs, read failures from the JUnit report.
7. **Stop cleanly.** Don't leave a game or a test server running. Never `./gradlew --stop` (it stops every worker's
   daemons, busy ones included). Your idle daemon exits by itself after 10 minutes.
8. **Report** in at most 15 lines: branch and last commit; what changed (files); the tests you ran (`-Ptests` subsets,
   then the whole suite: "N of N passed"); gallery PNG paths if any; anything left open or that needs a decision.

## For the orchestrator

- **Start a round** with at most 3 heavy workers. Before they start: decide who owns which files, register every new
  test class in the gametest `fabric.mod.json` in one commit (empty classes if need be), name the test environments,
  add the design-table rows and doc sections the workers will fill.
- **Merge** a finished branch: `tools/merge-worker.sh <branch> [<into>] [--build]` (default into `self-created`). It merges
  in the worktree that has `<into>` checked out (if clean) or in `.claude/worktrees/merge-<into>`, kept between merges so
  its build stays incremental. The gametest `fabric.mod.json` merges as a union (valid JSON, both sides' entries); other
  conflicts stop for a person. `--build` then runs the whole suite on the merged code.
- **Release**: `tools/release.sh --from <history-branch> -m "<neutral message>" [--version <v>] [--tag <t>]` builds the
  history branch (whole suite, then the jar), puts its tree on `self-created` as one commit with that message (the
  history branch keeps every commit), tags it, and prints the push and `gh release create` commands. `--push` runs them:
  only on Mariano's word.
- **Clean up**: `tools/clean-worktrees.sh` lists finished worktrees (clean, merged, unlocked, not in use); `--yes` removes
  them. Branches always stay. `tools/stop-idle-daemons.sh --yes` stops idle Gradle daemons at the end of a round.

## Measured (2026-10-29, this Mac, with another worker's server or window running too)

CPU is the CPU seconds of the build's whole process tree (Gradle, its daemon, the test server).

| | Before | After |
|---|---|---|
| Compile in a fresh worktree | 13 s, 47 CPU s | 6 s, 13 CPU s (classes from the shared build cache) |
| `./gradlew build`, the whole suite (1222 tests) | 696 s, 1809 CPU s; the first try died at 9 min, test server out of heap | 552 s, 1709 CPU s, 1222 of 1222 |
| `./gradlew build` again, nothing changed | 696 s, 1809 CPU s (the suite ran again) | 4 s, 11 CPU s (2 s with a warm daemon) |
| A 13-test subset | 98 s, 138 CPU s (init script) | 98 s the first time; up to date (1 s) when repeated |
| Two workers at once (that subset each) | peak 2.6 GB, 253 CPU s | peak 2.3 GB, 256 CPU s |
| A third and fourth worker's suites | two more test servers (up to 4.4 GB each) | they wait for a slot |
| An idle daemon | 820 to 880 MB | 610 to 700 MB, and it exits after 10 minutes |
| One gallery window (`-Pgallery=00`, 19 PNGs) | 88 s, 101 CPU s; the window was in front 77 of 88 s | 86 s, 91 CPU s; never in front; same 21 files, same sizes |

A gallery window costs about 20 s before its first view (Gradle, the game, the world) and 20 s more for the first
view's chunks; each further view takes 2 to 5 s. So one run with every id and view is far cheaper than one run each. Two
runs of the same exhibit never give byte-identical PNGs (two runs of the same build differed in up to 70 % of their pixels), so compare them by eye.

## The settings, and why

- `gradle.properties`: daemon heap 1 GB, metaspace capped at 512 MB, `G1PeriodicGCInterval` and the heap free ratios so
  an idle daemon gives heap back to the OS; daemons exit after 10 minutes idle (the default is 3 hours); at most 2 Gradle
  workers per build;
  the configuration cache; the **build cache** (`~/.gradle/caches/build-cache-1`, shared by every worktree: a fresh
  worktree fetches compiled classes instead of compiling them again).
- The test server: a 4 GB heap (the JVM's own default on a 16 GB machine, pinned so every machine runs the suite alike)
  and a GC log in its run folder (`gc.log`). The biggest batches (`world/sc2_heights` above all) keep 2.5 to 3.4 GB live, mostly vanilla's light engine copying its section maps (tens of MB each) for the
  many chunks those tests load; G1 then spends a while in full collections, and one run out of several ran out of heap.
  The parallel collector measured worse (more pauses and CPU), so G1 stays. A 5 GB heap would end the thrashing at about
  1 GB more per server; that is a trade for the owner to make, not taken here.
- `-Xmx4g` and the slots together cap what the game tests can take: 2 servers, about 9 GB, whatever the number of workers.
- Minecraft 26.x ships unobfuscated, so Loom does not remap it; its shared cache lives in `~/.gradle/caches/fabric-loom`
  and a worktree's own `.gradle/loom-cache` is small.
- The cost tests' budgets read the server thread's CPU time (`CpuClock` in the gametest sources), not wall time: the
  same budgets, measuring the same code, without the time a busy machine keeps the thread waiting.
