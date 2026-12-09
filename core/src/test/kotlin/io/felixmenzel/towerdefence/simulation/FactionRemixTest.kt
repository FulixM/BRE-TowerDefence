package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FactionRemixTest {
    @Test
    fun `faction codes are deterministic and versioned separately from legacy Remix`() {
        val mechs = assertNotNull(RemixChallenge.parse("BRE4-G-N-111111"))
        val orcs = assertNotNull(RemixChallenge.parse("BRE4-G-N-100000"))
        val legacy = assertNotNull(RemixChallenge.parse("BRE3-G-N-111111"))
        assertNull(RemixChallenge.parse("BRE4-I-N-111111"))
        assertEquals(EnemyFaction.MECH_COLUMN, mechs.faction)
        assertEquals(EnemyFaction.SCRAP_ORCS, orcs.faction)
        assertNull(legacy.faction)
        assertEquals(mechs, RemixChallenge.parse(mechs.code))
        assertEquals(Waves.total, GameSimulation(legacy.map, seed = legacy.seed).totalWaves)

        for (wave in 1..FactionWaves.count) {
            val mechPlan = FactionWaves.plan(mechs.seed, wave)
            val orcPlan = FactionWaves.plan(orcs.seed, wave)
            assertEquals(mechPlan, FactionWaves.plan(mechs.seed, wave))
            assertTrue(mechPlan.enemies.any { it.shieldFraction > 0.0 })
            assertTrue(EnemyType.FAST in orcPlan.enemies)
            assertFalse(orcPlan.enemies.any { it.shieldFraction > 0.0 })
            assertNotEquals(mechPlan, orcPlan)
        }
        assertNotEquals(FactionWaves.plan(mechs.seed, 2), FactionWaves.plan(222222, 2))

        val record = RemixRecords(load = { "7,20,99" })
        assertNull(record.best(mechs))
        assertEquals(7, record.best(legacy)?.cleared)
    }

    @Test
    fun `both factions can be won with starter towers and with specialized builds`() {
        for (seed in listOf(111111, 100000)) {
            for (startersOnly in listOf(true, false)) {
                var game = GameSimulation(FactionWaves.map, seed = seed, mode = MissionMode.FACTION_REMIX,
                    trainingCleared = if (startersOnly) 0 else null)
                val mech = game.enemyFaction == EnemyFaction.MECH_COLUMN
                val opening = if (startersOnly) listOf(TowerType.RAPID, TowerType.CANNON, TowerType.FROST)
                    else if (mech) listOf(TowerType.SUNDER, TowerType.RAIL, TowerType.RAPID)
                    else listOf(TowerType.CANNON, TowerType.FROST, TowerType.RAPID)
                val roster = opening + listOf(TowerType.RAPID, TowerType.CANNON, TowerType.FROST)
                val sites = listOf(164.0 to 214.0, 384.0 to 214.0, 604.0 to 346.0,
                    428.0 to 170.0, 428.0 to 258.0, 648.0 to 346.0)
                for (wave in 1..FactionWaves.count) {
                    for (index in game.towers.size until roster.size) {
                        val type = roster[index]
                        if (game.gold < type.cost) break
                        val (x, y) = sites[index]
                        assertTrue(game.buildTower(type, x, y).success, "$type at $x, $y")
                    }
                    for (tower in game.towers) {
                        while (tower.upgradeCost?.let { it <= game.gold } == true) {
                            assertTrue(game.upgradeTower(tower.id).success)
                        }
                    }
                    playWave(game)
                    if (wave == 3) {
                        var encoded = ""
                        val saves = MissionSaves({ encoded }, { encoded = it })
                        saves.save(assertNotNull(game.checkpoint()))
                        val reloaded = assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
                        assertEquals(game.challenge, reloaded.challenge)
                        assertEquals(game.enemyFaction, reloaded.enemyFaction)
                        assertEquals(game.nextWaveDescription, reloaded.nextWaveDescription)
                        assertEquals(game.gold, reloaded.gold)
                        game = reloaded
                    }
                }
                assertEquals(GameState.WON, game.state, "seed=$seed, startersOnly=$startersOnly")
                assertTrue(game.lives >= 10, "seed=$seed, startersOnly=$startersOnly, lives=${game.lives}")
                val keys = mutableMapOf<String, String>()
                assertTrue(RemixRecords({ keys[it].orEmpty() }, { key, value -> keys[key] = value }).submit(game))
                assertEquals(setOf("BRE4-G-N-$seed"), keys.keys)
            }
        }
    }

    private fun playWave(game: GameSimulation) {
        assertTrue(game.startWave().success)
        repeat(GameSimulation.UPS * 90) {
            if (game.state != GameState.RUNNING) return
            game.update()
        }
        error("Wave ${game.wave} did not finish")
    }
}
