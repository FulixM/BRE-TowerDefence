package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EndlessModeTest {
    @Test
    fun `waves quickly add health and pressure with command escorts every fifth wave`() {
        val game = GameSimulation(mode = MissionMode.ENDLESS)
        assertTrue(BattleMap.campaignMaps.all { MissionMode.ENDLESS.supports(it, null) })
        assertFalse(MissionMode.ENDLESS.supports(BattleMap.CONFLUENCE, null))
        assertFalse(MissionMode.ENDLESS.supports(BattleMap.CORRIDOR, 583471))
        assertEquals(10, EndlessWaves.plan(1).enemies.size)
        assertEquals(28, EndlessWaves.plan(10).enemies.size)
        assertTrue(EndlessWaves.health(10) > 9.0)
        assertTrue(EndlessWaves.health(20) > 100.0)
        assertTrue(EndlessWaves.speed(10) > EndlessWaves.speed(1))
        assertTrue(EndlessWaves.plan(10).intervals.first() < EndlessWaves.plan(1).intervals.first())
        assertFalse(game.hasCommanders(4))
        assertTrue(game.hasCommanders(5))
        assertTrue(game.hasCommanders(25))
        assertTrue(EndlessWaves.health(10000).isFinite())
        assertTrue(EndlessWaves.health(10000) > EndlessWaves.health(9999))
    }

    @Test
    fun `a run continues past wave twenty and restores recent reports and its record independently`() {
        val game = GameSimulation(BattleMap.GLASS_FORK, mode = MissionMode.ENDLESS)
        assertTrue(game.switchRoute().success)
        repeat(35) { clearWave(game, leakFirst = it == 0) }

        assertEquals(GameState.PREPARING, game.state)
        assertEquals(35, game.clearedWaves)
        assertEquals((16..35).toList(), game.waveReports.map { it.wave })
        assertEquals(1, game.leakedEnemies)
        assertEquals(EndlessWaves.resolvedEnemies(35) - 1, game.kills)
        assertTrue(game.nextWaveDescription.isNotEmpty())

        var checkpoint = ""
        val saves = MissionSaves({ checkpoint }, { checkpoint = it })
        saves.save(assertNotNull(game.checkpoint()))
        val loaded = assertNotNull(saves.load())
        val restored = assertNotNull(GameSimulation.restore(loaded))
        assertEquals(loaded, restored.checkpoint())
        assertTrue(restored.useUpperRoute)

        val storage = mutableMapOf<String, String>()
        val records = RemixRecords({ storage[it].orEmpty() }, { key, value -> storage[key] = value })
        assertTrue(records.submit(restored))
        assertEquals(35, records.endlessBest(BattleMap.GLASS_FORK, Difficulty.NORMAL)?.cleared)
        assertFalse(records.submit(restored))
        assertNull(records.endlessBest(BattleMap.GLASS_FORK, Difficulty.VETERAN))
        assertNull(records.endlessBest(BattleMap.CORRIDOR, Difficulty.NORMAL))
        assertNull(records.quickBest(Difficulty.NORMAL))
        assertEquals(ResearchProgress(), ResearchProgress().afterMission(restored))

        assertTrue(restored.startWave().success)
        assertEquals(36, restored.wave)
        repeat(4800) {
            if (restored.state == GameState.RUNNING) restored.update()
        }
        assertEquals(GameState.LOST, restored.state)
        assertEquals(35, restored.clearedWaves)
        assertFalse(records.submit(restored))
    }

    private fun clearWave(game: GameSimulation, leakFirst: Boolean) {
        assertTrue(game.startWave().success)
        if (leakFirst) {
            game.update()
            game.enemies.single().update(60.0)
            game.update()
        }
        repeat(6000) {
            if (game.state == GameState.PREPARING) return
            game.update()
            game.enemies.forEach { it.takeDamage(1e12, piercesArmor = true) }
        }
        error("Wave ${game.wave} failed to finish")
    }
}
