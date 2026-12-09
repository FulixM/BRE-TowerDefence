# BRE Tower Defence

A Kotlin/libGDX tower-defense game. Build a defence beside the route and protect the core through increasingly difficult waves.

![Actual first-mission gameplay](docs/screenshots/first-mission.png)

## Run

Requires JDK 21 and an OpenGL-capable desktop. The first build downloads Gradle and dependencies.

```sh
./gradlew lwjgl3:run
```

On Windows use `gradlew.bat lwjgl3:run`. Build a runnable desktop JAR with `./gradlew lwjgl3:jar`; it is written to `lwjgl3/build/libs/`.

## Play

Use **Mission** to choose a route and difficulty. The mission screen previews the route, starting resources and enemy health. Place towers on free ground beside the route. Select a tower to see its stats, preview its next upgrade, change its target priority or sell it.

### Campaign maps

The campaign offers eight maps with 20 waves each. The arrows above the difficulty row open the second page in Mission Setup. Each map below has a signature assault in waves 8, 12, 16 and 20 in Classic and the original Remix rules.

| Map | Route and pressure |
| --- | --- |
| Ember Ridge | A long series of ridge turns. Keep regenerating squads under fire across multiple bends. |
| Salt Causeway | A short, exposed crossing. Fast formations reward opening coverage and slows. |
| Glass Fork | Two similarly long routes around a plateau. Choose where to intercept shield-heavy squads. |
| Iron Basin | A direct lower lane and a longer upper detour. Plan overlapping fire to break armored convoys. |

**Crosswind Pass** adds two diagonal ramps with space to build between the lanes. The **Sunder** tower strips shields quickly. **Vanguards** in the final waves carry shields and armor, so pairing Sunder with Rail covers both defenses.

**Twin Locks** adds two tight turns in the middle of the route. The **Tremor** tower (`0`) slows groups around an impact and unlocks at field rank 2. Finished missions award profile XP for cleared waves, plus a victory bonus. The profile saves locally and carries over between missions.

Choose **Remix** in mission setup to vary enemy order, spawn spacing and the position and size of the hills. Reroll for a new seed, or retry a mission to keep its seed and timings. **Copy code** shares the map, difficulty and seed. **Paste Remix code** loads those settings from the clipboard. The mission setup shows the local best for that code by waves cleared, then lives and kills. Standard Remix codes start with `BRE3`. The game also accepts older `BRE1` and `BRE2` codes under their original placement rules and stores their scores separately.

On **Glass Fork**, switch from Classic to **Faction Remix** for six waves against one seed-selected faction. The briefing identifies the enemy and its counters before you build. Mech Columns field shields and armor for Sunder and Rail to counter. Scrap Orcs use tight runner packs and armored leaders, which favor Frost and Cannon. Reroll to change the seed, or share a `BRE4-G-…` code to replay the same faction and formations. Existing Glass Fork Remix codes retain their original waves and records.

On **Twin Locks**, **Glass Fork** and **Iron Basin**, press **V** between Classic or Remix waves to switch paths. Both routes remain reserved for enemies, and purple markers show the first recorded echo impact positions. At field rank 3, choose a **Tremor** module in mission setup. Wide covers a larger area with a weaker slow. Focused covers a smaller area with a stronger slow. The chosen module applies to the whole mission, including recorded echoes.

Start each wave when ready. The bottom bar previews the next wave, and the enemy guide explains when each enemy type appears and how to counter it. Survive 20 waves to win. The five new late waves include command patrols and a final mixed assault.

The Corridor's wave 15 features **Bastion**. Two gold-marked stretches drop its violet protection. If it reaches the core, the mission ends in defeat.

On The Corridor, the **Marshal** closes wave 20. Two relays arrive just ahead of it and maintain its protection outside the marked damage windows. Remove both relays to expose it for the rest of the wave. A breach loses the mission.

Winning The Corridor campaign unlocks **Relay Hunter** permanently in your local Rail workshop. Equip it in Mission Setup to double damage spent on shields and deal 25% more damage to the Marshal's relays. Rail takes 25% longer to reload with the module. Echoes and checkpoints keep the selected module.

Commanders in waves 17 and 19 cut damage to their two nearby escorts in half. A green link marks the protection. It breaks if the commander falls or moves too far away.

Open **Mission Setup → Workshop** to turn Classic campaign milestones into permanent research. Spend points on tower damage, reload, targeting range or starting gold. Higher difficulties also record mastery on easier ones. [Progression rules](docs/progression.md)

New missions show a 20-by-12 grid of build squares. The preview snaps to the square centre, with green for available squares and red for blocked or occupied squares. In build mode, corner marks show free squares and hatching marks unavailable ones. Click anywhere inside an occupied square to select that tower. Existing saves keep their original tower positions.

In Classic and new Remix missions, build on a terrace or summit to shoot farther downhill.
Base tower range is 6% shorter. Direct shots gain 10% per level downhill or lose 10% per level uphill.
Impact splash and chain jump distances stay fixed. Range previews mark reachable points along the active route, where + and − signs mark uphill and downhill transitions.
Classic maps have fixed hill layouts. Remix uses the seed for hill layout while keeping the map's routes.
Quick missions and missions resumed from older saves retain their original terrain and range.

Choose **Quick mission / 6 waves** in Mission Setup for a fixed 330-gold start and mixed squads on The Corridor. Quick missions have separate local bests for each difficulty.

### Training and developer sessions

A new profile starts with Pulse, Cannon and Frost. Five six-wave training
missions unlock Rail, Sunder, Arc and Venom, Inferno and Beacon, then Tremor.
Return to the next lesson from the Mission menu. Existing profiles keep their
previous tower access.

Open an isolated developer session with
`./gradlew :lwjgl3:run -PbreDev` or `java -Dbre.dev=true -jar <game.jar>`.
Press **F12**, enable **All towers**, and restart with the selected roster.
The session uses temporary progress and records no rewards or checkpoints.

### Operation

Choose **Mission → Operation** for a run through three battlefields with six
waves each. Win at Ember Ridge, then choose a route and its tactical reserve.

| Route | Threat | One-time reserve |
| --- | --- | --- |
| Salt Causeway | Fast squads on a short crossing | Relocate one tower after clearing a wave |
| Glass Fork | Shielded squads on a route you can switch | Delay the next playback of a recorded echo by three seconds |

Both routes lead to an Iron Basin finale with armored convoys and a Commander.
An unused reserve carries into the finale. Each stage starts with a fresh base,
330 gold, and an empty grid. The game saves between waves and at stage
transitions. Field XP is credited when the operation ends.

### Expansion

Choose **Mission → Expansion** to defend the Frontier. The first wave uses
the sector around your core. After each of the first three waves, open one
more strip of the map. The enemy entry moves to the new strip, and your towers
keep their positions. The new strip opens four columns of build squares.

| Sector | Trade-off |
| --- | --- |
| Supply Road | A short approach and 45 bonus gold |
| Switchback | A longer approach and different build squares |

The choice is required before the next wave starts. The game saves the route
and sectors between waves. Clear wave four to win.

### Endless

Choose **Mission → Endless**, then pick any of the eight campaign maps. Start
with 330 gold and hold the core as long as you can. Enemy health grows by 28%
per wave through the playable range. More enemies spawn with shorter gaps,
they move faster, and a Commander leads every fifth wave. Wave clear bonuses
stop increasing after wave 20.

The game saves between waves and tracks the highest cleared wave separately
for each map and difficulty. The wave report shows the last 20 waves. Endless
uses the standard tower roster and awards field XP at the end of a run.

Once a **Cannon** reaches level 3, you can specialize it once. Wide trades firing rate for splash radius. Rapid fires more often with a smaller blast. Echoes retain each shot's recorded radius.

Before wave 8, opt into **Elite [B]** to face three opening enemies with 60% more health. Yellow brackets mark Elites. Clearing that wave awards 90 extra gold.

The game keeps one local checkpoint between waves. Choose **Continue** at startup to restore your towers, wave state and pending echo. If you quit during combat, you resume from before that wave. Open **Wave report [L]** to see escapes and echo hits wave by wave.

Enemy health appears green and turns coral when critical. Cyan bars show remaining shield. Amber segments indicate persistent damage resistance, which Rail bypasses. A lilac plus shows active healing. The enemy guide includes the same symbols.

| Input | Action |
| --- | --- |
| Damage | Expand the top-right HUD for actual health and shield damage by tower type (wave or mission) |
| Mouse | Choose/build/select towers and use HUD buttons |
| Shift + click | Place the selected tower and keep building while you can afford another in grid missions |
| Hover Upgrade | Preview the additional route coverage in gold |
| 1–9 / 0 | Choose a tower in catalogue order |
| M | Open mission setup |
| G | Read the enemy guide and pause the current wave |
| E | Arm or disarm the selected tower as the wave recorder |
| U | Upgrade selected tower |
| X | Overdrive the selected tower during a Classic wave, once per wave |
| Z / Undo | Refund the last untouched build placed during preparation, before the next wave starts |
| T | Cycle the selected tower’s target priority |
| Space | Start the next wave; pause/resume during combat |
| P | Pause/resume |
| F | Toggle 1x / 2x speed |
| F8 / SFX | Toggle combat sounds (saved in the local profile) |
| Right-click / Esc | Cancel placement or selection; Esc otherwise pauses |
| R | Request restart; confirm with Enter/R or cancel with Esc |

During a Classic wave, select a tower and activate **Overdrive [X]** to halve its reload times for five seconds. Each wave has one charge, so save it for a packed group or an exposed boss.

Before starting a wave, select a tower and use **Record [E]**. Its shots replay at the same times and positions in the next wave, even if you sell the tower. Enemies can move past a point before the echo fires. Purple rings mark upcoming impacts.

## Verify

Run the test closest to the change.

| Change | Command |
| --- | --- |
| Wave echo | `./gradlew --quiet --console=plain :core:test --tests '*WaveEchoTest'` |
| Campaign balance | `./gradlew --quiet --console=plain :core:test --tests '*BalanceSimulationTest'` |
| HUD, input or rendering | `./gradlew --quiet --console=plain :lwjgl3:smokeTest` |
| Full build and tests | `./gradlew --quiet --console=plain build` |

The desktop smoke test needs a display. On headless Linux, prefix the command with `xvfb-run -a`. The screenshot is written to `lwjgl3/build/reports/desktop-smoke.png`. PR CI runs the full build and the desktop smoke test, and uploads available diagnostics on failure.

## Structure

- `core/.../simulation`: plain Kotlin rules, movement, combat, waves and economy; no graphics dependencies in these classes.
- `core/.../ui`: input, HUD, viewport, pause and mission screens.
- `core/.../rendering`: procedural battlefield, unit silhouettes and tick-driven combat effects.
- `lwjgl3`: desktop launcher, packaging and rendered smoke check.
- `assets`: original template graphics retained; procedural battlefield art and a bundled, openly licensed DejaVu Sans Latin font (license in `assets/fonts/LICENSE.txt`). No runtime asset downloads.

See [AGENTS.md](AGENTS.md) for entry points, [game-design.md](docs/game-design.md) for design decisions, [balance.md](docs/balance.md) for campaign probes, and [verification.md](docs/verification.md) for first-mission verification.


### Shifting Front

Open **Mission → Shifting Front** and choose a map.

| Map | Waves | Front changes |
| --- | ---: | --- |
| Twin Locks | 8 | Waves 3 and 6 |
| Confluence | 6 | Wave 4 |

Confluence has two separate entries leading to one shared lane. Build near the junction to cover both approaches, or put a tower up front and record it in wave 3. Use **Move tower (1)** before wave 4 to cover the new approach while the echo fires from the old position. Earn the Confluence medal by clearing wave 4 after the moved tower hits the main column and its echo hits the rear guard, both before the junction. The wave report shows the result and the mission card keeps the medal across runs.

Before each shift, cyan marks the new main route and amber marks the route used by two rear guards. The violet marker shows the echo’s origin. The echo button shows the time of the first shot after wave start. You can move one tower and use one **+3s** echo delay per mission.
