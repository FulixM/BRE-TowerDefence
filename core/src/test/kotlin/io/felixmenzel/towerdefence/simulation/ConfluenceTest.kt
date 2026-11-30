package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfluenceTest {
    @Test
    fun `confluence is a frontline mission with both approaches reserved`() {
        val map = BattleMap.CONFLUENCE
        assertFailsWith<IllegalArgumentException> { GameSimulation(map, mode = MissionMode.CAMPAIGN) }
        assertFailsWith<IllegalArgumentException> { GameSimulation(map, mode = MissionMode.QUICK) }
        assertFailsWith<IllegalArgumentException> { GameSimulation(map, seed = 123456, mode = MissionMode.FRONTLINE) }
        assertNull(RemixChallenge.parse("BRE3-${map.code}-N-123456"))

        val game = GameSimulation(map, mode = MissionMode.FRONTLINE)
        assertFalse(game.useUpperRoute)
        assertFalse(game.buildTower(TowerType.RAPID, 120.0, 126.0).success)
        assertFalse(game.buildTower(TowerType.RAPID, 120.0, 434.0).success)
        assertEquals(game.startingGold, game.gold)
    }

    @Test
    fun `a mixed defense around the junction wins all six waves`() {
        val game = GameSimulation(BattleMap.CONFLUENCE, mode = MissionMode.FRONTLINE)
        assertEquals(6, game.totalWaves)

        build(game, TowerType.RAPID, 428.0, 302.0)
        build(game, TowerType.CANNON, 560.0, 346.0)
        build(game, TowerType.FROST, 648.0, 346.0)
        playWave(game)
        build(game, TowerType.RAIL, 780.0, 346.0)

        while (game.state == GameState.PREPARING) {
            val nextWave = game.wave + 1
            assertEquals(nextWave >= 4, game.useUpperRoute)
            assertEquals(nextWave == 4, game.hasRearGuard)
            upgradeAffordable(game)
            playWave(game)
        }

        assertEquals(GameState.WON, game.state)
        assertFalse(game.confluenceMedalEarned)
        assertEquals(6, game.waveReports.size)
        assertFalse(game.startWave().success)
        assertTrue(game.lives >= 10, "The central defense should finish with a reserve of lives")
    }

    @Test
    fun `a relocated forward tower covers the new approach while its echo defends the old one`() {
        val game = GameSimulation(BattleMap.CONFLUENCE, mode = MissionMode.FRONTLINE)
        val pulse = build(game, TowerType.RAPID, 208.0, 214.0)
        build(game, TowerType.CANNON, 560.0, 346.0)
        assertTrue(game.upgradeTower(pulse).success)
        playWave(game)
        build(game, TowerType.FROST, 428.0, 302.0)
        playWave(game)
        build(game, TowerType.RAIL, 780.0, 346.0)
        assertTrue(game.selectEchoTower(pulse).success)
        playWave(game)

        val beforeShift = assertNotNull(game.checkpoint())
        val firstShot = assertNotNull(game.echoPreviewTicks)
        val held = assertNotNull(GameSimulation.restore(beforeShift))
        val heldShots = traceShift(held, beforeShift.nextEnemyId)
        assertTrue(heldShots.forwardHits.isEmpty())
        assertFalse(held.confluenceMedalEarned)

        val wrongTower = assertNotNull(GameSimulation.restore(beforeShift))
        val cannon = assertNotNull(wrongTower.towerAt(560.0, 346.0))
        assertTrue(wrongTower.moveTower(cannon.id, 208.0, 390.0).success)
        assertFalse(traceShift(wrongTower, beforeShift.nextEnemyId).forwardHits.isEmpty())
        assertFalse(wrongTower.confluenceMedalEarned)

        val movedOriginal = assertNotNull(GameSimulation.restore(beforeShift))
        assertTrue(movedOriginal.moveTower(pulse, 208.0, 390.0).success)
        val originalShots = traceShift(movedOriginal, beforeShift.nextEnemyId)
        assertTrue(
            movedOriginal.waveReports.last().leaked < held.waveReports.last().leaked,
            "Moving the tower without a delay should prevent a leak",
        )
        assertTrue(originalShots.rearGuardHits.isNotEmpty())
        assertTrue(movedOriginal.confluenceMedalEarned)

        assertTrue(game.moveTower(pulse, 208.0, 390.0).success)
        assertTrue(game.toggleEchoDelay().success)
        val moved = roundTrip(game)
        assertTrue(moved.hasRearGuard)
        assertTrue(moved.useUpperRoute)
        assertFalse(moved.canMoveTower)
        assertTrue(moved.echoDelayed)
        assertEquals(firstShot + 3 * GameSimulation.UPS, moved.echoPreviewTicks)
        assertEquals(pulse, moved.towerAt(208.0, 390.0)?.id)

        val movedShots = traceShift(moved, beforeShift.nextEnemyId)
        assertTrue(movedShots.forwardHits.isNotEmpty(), "The tower should hit the main column before the merge")
        assertTrue(movedShots.rearGuardHits.isNotEmpty(), "The echo should hit the rear guard on the old approach")
        assertEquals(GameState.PREPARING, moved.state)
        assertTrue(moved.confluenceMedalEarned)
        val reloaded = roundTrip(moved)
        assertTrue(reloaded.confluenceMedalEarned)
        assertEquals(moved.damageParts(TowerType.RAPID, wholeRun = false), reloaded.damageParts(TowerType.RAPID, wholeRun = false))
        val (health, shield) = reloaded.damageParts(TowerType.RAPID, wholeRun = true)
        assertTrue(health > 0.0)
        assertEquals(health + shield, assertNotNull(reloaded.damageByTowerType(wholeRun = true)[TowerType.RAPID]), 0.00001)

        while (moved.state == GameState.PREPARING) {
            upgradeAffordable(moved)
            playWave(moved)
        }

        assertEquals(GameState.WON, moved.state)
        assertEquals(6, moved.waveReports.size)
        assertTrue(moved.lives >= 10, "The forward defense should finish with a reserve of lives")
    }

    @Test
    fun `older checkpoints preserve damage without inventing a split`() {
        val game = GameSimulation(BattleMap.CONFLUENCE, mode = MissionMode.FRONTLINE)
        build(game, TowerType.RAPID, 428.0, 302.0)
        build(game, TowerType.CANNON, 560.0, 346.0)
        playWave(game)

        val checkpoint = assertNotNull(game.checkpoint())
        val oldCheckpoint = checkpoint.copy(
            healthWave = emptyMap(), healthRun = emptyMap(),
            shieldWave = emptyMap(), shieldRun = emptyMap(),
        )
        val oldGame = roundTrip(oldCheckpoint)
        assertTrue(checkpoint.damageRun.isNotEmpty())
        assertEquals(checkpoint.damageRun, oldGame.damageByTowerType(wholeRun = true))
        assertEquals(0.0 to 0.0, oldGame.damageParts(TowerType.RAPID, wholeRun = true))
    }

    private fun traceShift(game: GameSimulation, firstEnemyId: Long): ShiftShots {
        val forwardHits = mutableSetOf<Long>()
        val rearGuardHits = mutableSetOf<Long>()
        val rearGuardIds = setOf(firstEnemyId + 4, firstEnemyId + 8)
        playWave(game) {
            for (shot in game.shots) {
                if (shot.tick != game.tick || shot.fromX != 208.0 || shot.toX >= 320.0) continue
                when {
                    shot.isEcho && shot.fromY == 214.0 && shot.toY < 225.0 ->
                        rearGuardHits.addAll(shot.hitEnemyIds.filter { it in rearGuardIds })
                    !shot.isEcho && shot.fromY == 390.0 && shot.toY > 355.0 ->
                        forwardHits.addAll(shot.hitEnemyIds.filter { it !in rearGuardIds })
                }
            }
        }
        return ShiftShots(forwardHits, rearGuardHits)
    }

    private fun build(game: GameSimulation, type: TowerType, x: Double, y: Double): Long {
        val result = game.buildTower(type, x, y)
        return assertNotNull(result.towerId, "$type at ($x, $y): ${result.message}")
    }

    private fun upgradeAffordable(game: GameSimulation) {
        for (tower in game.towers) {
            while (tower.upgradeCost?.let { it <= game.gold } == true) {
                assertTrue(game.upgradeTower(tower.id).success)
            }
        }
    }

    private fun playWave(game: GameSimulation, afterTick: () -> Unit = {}) {
        assertTrue(game.startWave().success)
        repeat(90 * GameSimulation.UPS) {
            if (game.state != GameState.RUNNING) return
            game.update()
            afterTick()
        }
        error("Wave ${game.wave} did not finish within 90 seconds")
    }

    private fun roundTrip(game: GameSimulation) = roundTrip(assertNotNull(game.checkpoint()))

    private fun roundTrip(checkpoint: MissionCheckpoint): GameSimulation {
        var encoded = ""
        val saves = MissionSaves({ encoded }, { encoded = it })
        saves.save(checkpoint)
        return assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
    }

    private data class ShiftShots(val forwardHits: Set<Long>, val rearGuardHits: Set<Long>)
}
