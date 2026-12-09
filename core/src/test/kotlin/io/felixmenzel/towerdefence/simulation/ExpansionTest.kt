package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExpansionTest {
    @Test
    fun `growth preserves towers and reroutes each new wave from the unlocked sector`() {
        val game = GameSimulation(mode = MissionMode.EXPANSION)
        assertEquals(538, game.frontierX)
        assertNotNull(game.placementError(428.0, 390.0))
        assertFalse(game.expand(ExpansionTile.STRAIGHT).success)
        val towerId = assertNotNull(game.buildTower(TowerType.RAPID, 604.0, 214.0).towerId)
        assertTrue(game.upgradeTower(towerId).success)
        val original = game.towers.single()
        val originalPath = game.path
        clearWave(game)
        val waiting = roundTrip(game)
        assertTrue(waiting.needsExpansion)
        assertFalse(waiting.startWave().success)

        val gold = waiting.gold
        assertTrue(waiting.expand(ExpansionTile.STRAIGHT).success)
        assertEquals(gold + 45, waiting.gold)
        assertEquals(362, waiting.frontierX)
        assertNull(waiting.placementError(428.0, 390.0))
        assertFalse(waiting.expand(ExpansionTile.LOOP).success)
        assertEquals(originalPath, waiting.path.takeLast(originalPath.size))
        val reloaded = roundTrip(waiting)
        assertEquals(waiting.path, reloaded.path)
        assertEquals(original.id, reloaded.towers.single().id)
        assertEquals(original.level, reloaded.towers.single().level)

        for ((index, tile) in listOf(ExpansionTile.LOOP, ExpansionTile.STRAIGHT).withIndex()) {
            assertTrue(reloaded.startWave().success)
            reloaded.update()
            val enemy = reloaded.enemies.single()
            assertTrue(enemy.x in reloaded.path.first().x..reloaded.path.first().x + 2.0)
            finishWave(reloaded)
            assertTrue(reloaded.needsExpansion)
            assertTrue(reloaded.expand(tile).success)
            assertEquals(186 - 176 * index, reloaded.frontierX)
        }
        assertEquals(waiting.path, reloaded.path.takeLast(waiting.path.size))
        clearWave(reloaded)
        assertEquals(GameState.WON, reloaded.state)
        assertFalse(reloaded.needsExpansion)
        assertFalse(reloaded.expand(ExpansionTile.LOOP).success)
        reloaded.restart()
        assertEquals(originalPath, reloaded.path)
        assertEquals(538, reloaded.frontierX)
        assertTrue(reloaded.expansionTiles.isEmpty())
    }

    @Test
    fun `the two tiles trade immediate gold for a longer path and different legal squares`() {
        val game = GameSimulation(mode = MissionMode.EXPANSION)
        clearWave(game)
        val road = roundTrip(game)
        assertTrue(road.expand(ExpansionTile.STRAIGHT).success)
        val bend = roundTrip(game)
        assertTrue(bend.expand(ExpansionTile.LOOP).success)

        assertEquals(road.frontierX, bend.frontierX)
        assertTrue(bend.path.size > road.path.size)
        assertEquals(45, road.gold - bend.gold)
        assertNull(road.placementError(428.0, 390.0))
        assertNotNull(bend.placementError(428.0, 390.0))
    }

    private fun clearWave(game: GameSimulation) {
        assertTrue(game.startWave().success)
        finishWave(game)
    }

    private fun finishWave(game: GameSimulation) {
        repeat(3000) {
            if (game.state != GameState.RUNNING) return
            game.update()
            game.enemies.forEach { it.takeDamage(10000.0, piercesArmor = true) }
        }
        error("Wave ${game.wave} did not finish")
    }

    private fun roundTrip(game: GameSimulation): GameSimulation {
        var data = ""
        val saves = MissionSaves({ data }, { data = it })
        saves.save(assertNotNull(game.checkpoint()))
        return assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
    }
}
