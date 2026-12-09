package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OperationTest {
    @Test
    fun `salt relocation is spent once and cannot be used again in the finale`() {
        val stage = choose(OperationRoute.SALT)
        val tower = assertNotNull(stage.buildTower(TowerType.RAPID, 296.0, 126.0).towerId)
        assertFalse(stage.canMoveTower)
        clearWave(stage)
        assertTrue(stage.canMoveTower)
        assertTrue(stage.moveTower(tower, 736.0, 346.0).success)
        val resumed = roundTrip(stage)
        assertFalse(resumed.operationReserveAvailable)
        assertFalse(resumed.moveTower(tower, 296.0, 126.0).success)
        val finale = assertNotNull(roundTrip(finish(resumed)).advanceOperation())
        assertEquals(BattleMap.IRON_BASIN, finale.battleMap)
        assertEquals(OperationRoute.SALT, roundTrip(finale).operationRoute)
        assertFalse(finale.operationReserveAvailable)
        assertTrue(finale.hasCommanders(6))
        finish(finale)
        assertFalse(finale.awaitingOperationAdvance)
        assertNull(finale.advanceOperation())
        assertNull(finale.checkpoint())
    }

    @Test
    fun `glass echo reserve carries into the finale or is spent only on playback`() {
        val stage = choose(OperationRoute.GLASS)
        assertTrue(stage.operationReserveAvailable)
        val unused = assertNotNull(roundTrip(finish(stage)).advanceOperation())
        val finale = roundTrip(unused)
        assertTrue(finale.operationReserveAvailable)
        assertEquals(OperationRoute.GLASS, finale.operationRoute)

        val tower = assertNotNull(finale.buildTower(TowerType.RAPID, 164.0, 214.0).towerId)
        assertTrue(finale.selectEchoTower(tower).success)
        assertTrue(finale.startWave().success)
        repeat(1200) {
            if (finale.echo.recordedCount == 0) finale.update()
        }
        assertTrue(finale.echo.recordedCount > 0)
        finishRunningWave(finale)
        val normalTime = assertNotNull(finale.echoPreviewTicks)
        assertTrue(finale.toggleEchoDelay().success)
        val queued = roundTrip(finale)
        assertEquals(normalTime + 3 * GameSimulation.UPS, queued.echoPreviewTicks)
        assertTrue(queued.operationReserveAvailable)
        assertTrue(queued.startWave().success)
        assertFalse(queued.operationReserveAvailable)
        repeat((normalTime + 3 * GameSimulation.UPS - 1).toInt()) { queued.update() }
        assertTrue(queued.shots.none { it.isEcho })
        queued.update()
        assertTrue(queued.shots.any { it.isEcho })
        finishRunningWave(queued)
        assertFalse(roundTrip(queued).canChooseEchoDelay)
    }

    private fun choose(route: OperationRoute): GameSimulation {
        val opening = GameSimulation(BattleMap.EMBER_RIDGE, mode = MissionMode.OPERATION)
        assertNull(opening.advanceOperation(route))
        val saved = roundTrip(finish(opening))
        assertEquals(GameState.WON, saved.state)
        assertTrue(saved.awaitingOperationAdvance)
        assertNull(saved.advanceOperation())
        val next = assertNotNull(saved.advanceOperation(route))
        assertEquals(route.map, next.battleMap)
        assertEquals(330, next.gold)
        assertEquals(0, next.wave)
        assertTrue(next.towers.isEmpty())
        return roundTrip(next)
    }

    private fun finish(game: GameSimulation): GameSimulation {
        while (game.state == GameState.PREPARING) clearWave(game)
        assertEquals(GameState.WON, game.state)
        return game
    }

    private fun clearWave(game: GameSimulation) {
        assertTrue(game.startWave().success)
        finishRunningWave(game)
    }

    private fun finishRunningWave(game: GameSimulation) {
        repeat(6000) {
            if (game.state != GameState.RUNNING) return
            game.update()
            game.enemies.forEach { it.takeDamage(10000.0, piercesArmor = true) }
        }
        error("Operation wave ${game.wave} did not end")
    }

    private fun roundTrip(game: GameSimulation): GameSimulation {
        var data = ""
        val saves = MissionSaves({ data }, { data = it })
        saves.save(assertNotNull(game.checkpoint()))
        return assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
    }
}
