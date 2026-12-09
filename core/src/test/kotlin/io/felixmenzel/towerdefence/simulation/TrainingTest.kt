package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TrainingTest {
    @Test
    fun `fresh training roster survives checkpoints and legacy saves retain access`() {
        val game = GameSimulation(mode = MissionMode.TRAINING, trainingCleared = 0)
        assertEquals(setOf(TowerType.RAPID, TowerType.CANNON, TowerType.FROST),
            TowerType.entries.filter(game::isUnlocked).toSet())
        assertFalse(game.buildTower(TowerType.RAIL, 150.0, 230.0).success)
        assertTrue(game.buildTower(TowerType.RAPID, 150.0, 230.0).success)
        val restored = roundTrip(game)
        assertEquals(game.checkpoint(), restored.checkpoint())
        assertFalse(restored.isUnlocked(TowerType.RAIL))
        val legacy = GameSimulation(fieldRank = 2)
        assertTrue(legacy.buildTower(TowerType.RAIL, 150.0, 230.0).success)
        assertTrue(TowerType.entries.all(roundTrip(legacy)::isUnlocked))
    }

    @Test
    fun `seeded legacy remix preserves the opening while classic and training gain a map formation`() {
        val openings = listOf(
            Triple(BattleMap.SALT_CAUSEWAY, 2, EnemyType.FAST),
            Triple(BattleMap.GLASS_FORK, 3, EnemyType.SHIELDED),
            Triple(BattleMap.IRON_BASIN, 4, EnemyType.PLATED),
        )
        for ((map, wave, type) in openings) {
            val classic = MissionMode.CAMPAIGN.plan(map, wave, null)
            assertEquals(Waves.enemyCount(wave), classic.enemies.size)
            assertTrue(type in classic.enemies)
            assertTrue(classic.intervals.max() > classic.intervals.min())
            assertEquals(classic, MissionMode.TRAINING.plan(map, wave, null))
            assertEquals(Waves.plan(wave, 583471, map), MissionMode.CAMPAIGN.plan(map, wave, 583471))
        }
    }

    private fun roundTrip(game: GameSimulation): GameSimulation {
        var data = ""
        val saves = MissionSaves({ data }, { data = it })
        saves.save(assertNotNull(game.checkpoint()))
        return assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
    }
}
