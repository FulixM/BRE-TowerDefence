# Balance and player experience

Preparation is untimed so players can inspect the route and plan investments. Coverage at bends rewards placement. Support towers extend or amplify damage, while attack towers handle isolated targets or groups. Partial resale makes it possible to rework a defence at a cost.

For current values, see [Tower.kt](../core/src/main/kotlin/io/felixmenzel/towerdefence/simulation/Tower.kt), [Enemy.kt](../core/src/main/kotlin/io/felixmenzel/towerdefence/simulation/Enemy.kt), [Mission.kt](../core/src/main/kotlin/io/felixmenzel/towerdefence/simulation/Mission.kt), and [Waves.kt](../core/src/main/kotlin/io/felixmenzel/towerdefence/simulation/Waves.kt).

## Automated campaign checks

[BalanceSimulationTest](../core/src/test/kotlin/io/felixmenzel/towerdefence/simulation/BalanceSimulationTest.kt) holds the executable plans and coordinates. It checks that an undefended base and a lone upgraded Pulse lose, a mixed defence can win on both maps at every difficulty, and repeated runs produce identical outcomes.

The reference plans use public commands and earned gold. They build in a fixed order between waves, then upgrade in construction order. The short Switchback probe stops after four towers and continues buying upgrades. Each wave has a simulated timeout.

## Endless

Enemy health multiplies by 1.28 per wave during ordinary play. Spawn gaps
shrink from 48 ticks to a floor of 14 ticks. The roster grows from 10 to 70
enemies per wave, and a Commander appears every fifth wave.

A 13-tower mixed defence on The Corridor on Normal kept all 20 lives through
wave 9. It finished wave 11 with eight lives and fell in wave 12. Towers and
upgrades used only starting gold and combat earnings.

## Shifting Front on Twin Locks

Two rear guards use the previous route in each shift. They spawn 5th and 9th in wave 3, then 6th and 10th in wave 6. The total enemy roster and spawn cadence stay the same.

| Normal difficulty and recorded tower | Rear guards hit at original timing | Rear guards hit with +3s |
| --- | ---: | ---: |
| Wave 3, Rapid | 2 | 0 |
| Wave 3, Rail | 0 | 2 |
| Wave 6, Rapid | 1 | 2 |

These are fixed build orders in `FrontlineTest` using earned gold. With the delayed Rail in wave 3 and delayed Rapid in wave 6, the relocated tower hits more distinct enemies on the new main route and the defense takes no leaks.

## Confluence

The two entries give a forward tower coverage on one approach. The shared lane gives a central defense time to engage either approach and the rear guard. Confluence uses flat ground so both build orders can be compared with the same range rules.

| Normal difficulty build | Waves cleared | Base lives |
| --- | ---: | ---: |
| Pulse, Cannon, Frost and Rail at the junction and along the shared lane | 6 | 20/20 |
| Forward Pulse, shared support and a Pulse relocation before wave 4 | 6 | 20/20 |

In `ConfluenceTest`, the same wave 3 checkpoint starts the two versions of wave 4. With the Pulse held in place, one enemy reaches the core. After relocation, the Pulse hits eight distinct enemies on the new approach and its echo hits one of the two rear guards before the merge. The relocated defense has no leaks in this probe.

## Expanded Classic campaign

The reference defenses buy towers and upgrades with earned gold. Each route
was played from wave 1 through wave 20 with the new signature assaults.

| Map and route | Normal lives | Veteran lives |
| --- | ---: | ---: |
| Ember Ridge | 20/20 | 12/12 |
| Salt Causeway | 20/20 | 4/12 |
| Glass Fork, lower | 20/20 | 3/12 |
| Glass Fork, upper | 20/20 | 6/12 |
| Iron Basin, lower | 20/20 | 10/12 |
| Iron Basin, upper | 20/20 | 12/12 |

On Salt Causeway, Pulse and Frost buy time on the approach and a second line
covers the final ramp. The Iron Basin lower route calls for early upgrades at
the exit of the shortcut and reinforcements near the core from wave 15.

## Crosswind Pass and Vanguard

Crosswind Pass trades long right-angle bends for two diagonal ramps. The reference plan covers the entry before investing near the middle lane. On Veteran it survives the full campaign with seven lives without echo assistance.

Vanguards arrive in the final two waves. Sunder removes shielding faster, while Rail handles armor. Regular damage remains useful once the shield is gone.

## Original fifteen-wave campaign on Corridor and Switchback

The final formations rotate the main threats to reward different parts of a mixed defence. Enemy health keeps rising, but more slowly than in the opening. The original ten waves retain their timing, composition and health.

In deterministic probes, both reference plans won at all difficulties. Relaxed and Normal retained all lives. Veteran finished with ten lives on each map after losing two in the Armored Column. Limiting the plan to eight towers still wins both maps on Normal but loses in waves 12–13 on Veteran.

## Historical results from the ten-wave expanded roster

The reference plans beat both maps at every difficulty without losing lives. They finished with 419 gold on Relaxed, 447 on Normal, and 411 on Veteran. The four-tower Switchback plan won on Relaxed with 22 lives, lost in wave 10 on Normal, and lost in wave 9 on Veteran.

These probes show that a mixed defence works and early expansion matters. Player sessions are needed to compare alternative builds and assess how easily players discover effective placements.

## Historical results with the three-tower roster

Corridor / Normal baseline:

| Strategy | Result | Last wave | Lives | Gold remaining |
| --- | --- | ---: | ---: | ---: |
| No defense | Defeat | 3 | 0 | 285 |
| One Pulse, upgraded whenever affordable | Defeat | 6 | 0 | 686 |
| Mixed 12-position build plan, then upgrades | Victory | 10 | 20 | 410 |

Full mixed plans by mission:

| Map | Difficulty | Full mixed plan | Lives remaining | Gold remaining | Simulation ticks | Undefended base |
| --- | --- | --- | ---: | ---: | ---: | --- |
| Corridor | Relaxed | Victory | 30 | 354 | 11,526 | Defeat |
| Corridor | Normal | Victory | 20 | 410 | 13,783 | Defeat |
| Corridor | Veteran | Victory | 12 | 370 | 16,080 | Defeat |
| Switchback | Relaxed | Victory | 30 | 354 | 15,485 | Defeat |
| Switchback | Normal | Victory | 20 | 410 | 16,437 | Defeat |
| Switchback | Veteran | Victory | 12 | 370 | 20,355 | Defeat |

Four-tower Switchback probe:

| Difficulty | Four-tower result | Lives remaining | Escaped enemies |
| --- | --- | ---: | ---: |
| Relaxed | Victory | 25 | 5 |
| Normal | Victory | 5 | 15 |
| Veteran | Defeat | 0 | 12 |
