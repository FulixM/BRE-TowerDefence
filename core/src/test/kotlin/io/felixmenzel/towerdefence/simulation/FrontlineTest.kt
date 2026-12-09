package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FrontlineTest {
    @Test
    fun `front switches twice and rear guards take the old route`() {
        val game = GameSimulation(BattleMap.TWIN_LOCKS, Difficulty.RELAXED, mode = MissionMode.FRONTLINE)
        assertEquals(8, game.totalWaves)
        for (wave in 1..6) {
            val switches = wave == 3 || wave == 6
            assertEquals(switches, game.hasRearGuard)
            assertEquals(wave in 3..5, game.useUpperRoute)
            assertFalse(game.switchRoute().success)
            assertTrue(game.startWave().success)
            val rearSlots = when (wave) {
                3 -> setOf(4, 8)
                6 -> setOf(5, 9)
                else -> emptySet()
            }
            var slot = 0
            while (game.state == GameState.RUNNING) {
                game.update()
                game.enemies.singleOrNull()?.let { enemy ->
                    enemy.update(210.0 / enemy.speed)
                    val upper = if (slot in rearSlots) !game.useUpperRoute else game.useUpperRoute
                    assertEquals(upper, enemy.y > 300.0, "Wave $wave, spawn ${slot + 1}")
                    enemy.takeDamage(10000.0)
                    slot++
                }
            }
            assertEquals(Waves.enemyCount(wave), slot)
            assertEquals(GameState.PREPARING, game.state)
        }
    }

    @Test
    fun `one move preserves tower identity and lets a delayed echo replay from its old square after loading`() {
        val game = GameSimulation(BattleMap.TWIN_LOCKS, mode = MissionMode.FRONTLINE)
        val tower = assertNotNull(game.buildTower(TowerType.RAPID, 275.0, 240.0).towerId)
        assertTrue(game.upgradeTower(tower).success)
        assertTrue(game.selectEchoTower(tower).success)
        assertTrue(game.startWave().success)
        while (game.state == GameState.RUNNING) game.update()

        val before = assertNotNull(game.echo.firstRecordedDelay)
        val recordedShot = assertNotNull(game.echo.nextShot(preparing = true))
        assertFalse(game.moveTower(tower, 220.0, 450.0).success)
        assertTrue(game.moveTower(tower, 275.0, 365.0).success)
        assertEquals(tower, game.towers.single().id)
        assertEquals(2, game.towers.single().level)
        assertFalse(game.moveTower(tower, 275.0, 240.0).success)
        assertTrue(game.toggleEchoDelay().success)
        assertEquals(before + 3 * GameSimulation.UPS, game.echoPreviewTicks)
        var encoded = ""
        val saves = MissionSaves({ encoded }, { encoded = it })
        saves.save(assertNotNull(game.checkpoint()))
        val resumed = assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
        assertEquals(game.damageByTowerType(true), resumed.damageByTowerType(true))
        assertEquals(game.damageByTowerType(false), resumed.damageByTowerType(false))
        assertFalse(resumed.canMoveTower)
        assertTrue(resumed.echoDelayed)
        val due = assertNotNull(resumed.echoPreviewTicks)
        assertTrue(resumed.startWave().success)
        assertTrue(resumed.damageByTowerType(false).isEmpty())
        repeat(due.toInt() - 1) { resumed.update() }
        assertFalse(resumed.shots.any { it.isEcho })
        resumed.update()
        val replayed = resumed.shots.single { it.isEcho }
        assertEquals(recordedShot.fromX, replayed.fromX)
        assertEquals(recordedShot.fromY, replayed.fromY)
        assertEquals(false, resumed.echoDelayed)
    }

    @Test
    fun `timing and relocation give different results on the two fronts`() {
        val waveThreeRapid = prepareShift(3, TowerType.RAPID)
        val waveThreeRail = prepareShift(3, TowerType.RAIL)
        val waveSixRapid = prepareShift(6, TowerType.RAPID)

        assertEquals(setOf(4, 8), playShift(waveThreeRapid, delay = false).rearGuardHits)
        assertEquals(emptySet(), playShift(waveThreeRapid, delay = true).rearGuardHits)
        assertEquals(emptySet(), playShift(waveThreeRail, delay = false).rearGuardHits)
        assertEquals(setOf(4, 8), playShift(waveThreeRail, delay = true).rearGuardHits)
        assertEquals(setOf(5), playShift(waveSixRapid, delay = false).rearGuardHits)
        assertEquals(setOf(5, 9), playShift(waveSixRapid, delay = true).rearGuardHits)

        for (save in listOf(waveThreeRail, waveSixRapid)) {
            val moved = playShift(save, delay = true)
            val stayed = playShift(save, delay = true, relocate = false)
            assertTrue(moved.mainRouteHits > stayed.mainRouteHits)
            assertEquals(0, moved.leaks)
        }
    }

    private fun prepareShift(wave: Int, type: TowerType): MissionCheckpoint {
        val game = GameSimulation(BattleMap.TWIN_LOCKS, mode = MissionMode.FRONTLINE)
        val origin = if (wave == 3) Waypoint(275.0, 240.0) else Waypoint(325.0, 390.0)
        val recorded = assertNotNull(game.buildTower(type, origin.x, origin.y).towerId)
        assertTrue(game.buildTower(TowerType.RAPID, 150.0, 245.0).success)
        while (game.wave < wave - 1) {
            game.upgradeTower(recorded)
            if (game.wave == wave - 2) assertTrue(game.selectEchoTower(recorded).success)
            assertTrue(game.startWave().success)
            while (game.state == GameState.RUNNING) game.update()
            assertEquals(GameState.PREPARING, game.state)
            when (game.wave) {
                1 -> if (game.gold >= TowerType.CANNON.cost) {
                    assertTrue(game.buildTower(TowerType.CANNON, 485.0, 240.0).success)
                }
                2 -> if (game.gold >= TowerType.CANNON.cost) {
                    assertTrue(game.buildTower(TowerType.CANNON, 485.0, 360.0).success)
                }
                3 -> if (game.gold >= TowerType.RAIL.cost) {
                    assertTrue(game.buildTower(TowerType.RAIL, 625.0, 235.0).success)
                }
            }
        }
        return assertNotNull(game.checkpoint())
    }

    private fun playShift(save: MissionCheckpoint, delay: Boolean, relocate: Boolean = true): ShiftResult {
        val game = assertNotNull(GameSimulation.restore(save))
        val towerId = game.towers.first().id
        val destination = if (game.wave == 2) Waypoint(275.0, 365.0) else Waypoint(325.0, 215.0)
        if (relocate) assertTrue(game.moveTower(towerId, destination.x, destination.y).success)
        if (delay) assertTrue(game.toggleEchoDelay().success)
        val tower = game.towers.first()
        val rearSlots = if (game.wave == 2) setOf(4, 8) else setOf(5, 9)
        val rearGuardHits = mutableSetOf<Int>()
        val mainRouteHits = mutableSetOf<Int>()
        assertTrue(game.startWave().success)
        while (game.state == GameState.RUNNING) {
            game.update()
            for (shot in game.shots) {
                if (shot.tick != game.tick) continue
                val slots = shot.hitEnemyIds.map { (it - save.nextEnemyId).toInt() }
                if (shot.isEcho) rearGuardHits.addAll(slots.filter { it in rearSlots })
                else if (shot.fromX == tower.x && shot.fromY == tower.y) {
                    mainRouteHits.addAll(slots.filter { it !in rearSlots })
                }
            }
        }
        val report = game.waveReports.last()
        assertTrue(report.cleared)
        return ShiftResult(rearGuardHits, mainRouteHits.size, report.leaked)
    }

    private data class ShiftResult(val rearGuardHits: Set<Int>, val mainRouteHits: Int, val leaks: Int)

    @Test
    fun `damage includes only depleted resources and attributes poison and replay to their type`() {
        val target = Enemy(1, listOf(Waypoint(12.0, 20.0), Waypoint(200.0, 20.0)), 0.0, 100.0, EnemyType.SHIELDED)
        val amounts = mutableMapOf<TowerType, Pair<Double, Double>>()
        target.onTowerDamage = { type, health, shield ->
            val (previousHealth, previousShield) = amounts[type] ?: (0.0 to 0.0)
            amounts[type] = (previousHealth + health) to (previousShield + shield)
        }
        applyTowerHit(TowerType.SUNDER, target, 50.0)
        applyTowerHit(TowerType.VENOM, target, 6.0)
        target.update(1.0)
        val echo = WaveEcho()
        val tower = Tower(10.0, 20.0, 100.0, 1000.0, 1L, id = 1, type = TowerType.RAIL)
        echo.toggleTower(tower.id)
        echo.startWave(1)
        echo.record(tower, Shot(10.0, 20.0, 12.0, 20.0, TowerType.RAIL, 2, emptyList()))
        echo.startWave(3)
        echo.replay(4, listOf(target), mutableListOf())
        assertEquals(35.0 to 45.0, amounts[TowerType.SUNDER])
        assertEquals(12.0 to 0.0, amounts[TowerType.VENOM])
        assertEquals(53.0 to 0.0, amounts[TowerType.RAIL])
        assertEquals(0.0, target.health)
    }
}
