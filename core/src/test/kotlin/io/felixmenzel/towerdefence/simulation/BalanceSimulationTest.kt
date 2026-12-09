package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Budget-constrained campaign checks, not a replacement for human playtesting. */
class BalanceSimulationTest {
    @Test
    fun `an undefended base loses before completing the mission`() {
        val game = playCampaign { }

        assertEquals(GameState.LOST, game.state)
        assertEquals(0, game.lives)
        assertTrue(game.wave < game.totalWaves)
    }

    @Test
    fun `one fully upgraded pulse tower cannot carry the campaign alone`() {
        val game = playCampaign { simulation ->
            if (simulation.towers.isEmpty()) {
                assertTrue(simulation.buildTower(TowerType.RAPID, 370.0, 270.0).success)
            }
            val tower = simulation.towers.single()
            while (tower.upgradeCost?.let { it <= simulation.gold } == true) {
                assertTrue(simulation.upgradeTower(tower.id).success)
            }
        }

        assertEquals(GameState.LOST, game.state)
    }

    @Test
    fun `a mixed defense can complete the campaign using earned gold`() {
        val game = playCampaign(::fortify)

        assertEquals(GameState.WON, game.state)
        assertEquals(game.totalWaves, game.wave)
        assertTrue(game.lives > 0)
        assertTrue(game.gold >= 0)
        assertEquals(TowerType.entries.filter(game::isUnlocked).toSet(), game.towers.map { it.type }.toSet())
        assertTrue(game.towers.any { it.level > 1 })
    }

    @Test
    fun `the same build orders produce the same campaign outcome`() {
        val first = playCampaign(::fortify)
        val second = playCampaign(::fortify)

        assertEquals(first.state, second.state)
        assertEquals(first.tick, second.tick)
        assertEquals(first.gold, second.gold)
        assertEquals(first.lives, second.lives)
        assertEquals(first.towers.map { it.level }, second.towers.map { it.level })
    }

    @Test
    fun `all maps are winnable on every difficulty with a budget legal mixed defense`() {
        for (battleMap in BattleMap.campaignMaps) {
            for (difficulty in Difficulty.entries) {
                val game = playCampaign(GameSimulation(battleMap, difficulty)) {
                    val plan = if (battleMap == BattleMap.CORRIDOR) buildPlan.toMutableList().apply {
                        // Cover the western bend and the Marshal approach from separate grid squares.
                        this[1] = Placement(TowerType.RAPID, 381.0, 286.0)
                        this[2] = Placement(TowerType.CANNON, 530.0, 226.0)
                        this[12] = Placement(TowerType.SUNDER, 470.0, 252.0)
                    } else planFor(battleMap)
                    val reinforcements = if (it.wave >= Bastion.WAVE - 1) lateReinforcements(battleMap) else emptyList()
                    fortifyUsing(it, plan + reinforcements)
                }

                val mission = "$battleMap / $difficulty / wave ${game.wave}, leaks ${game.leakedEnemies}"
                assertEquals(GameState.WON, game.state, mission)
                assertEquals(game.totalWaves, game.wave, mission)
                assertTrue(game.lives > 0, mission)
                assertTrue(game.gold >= 0, mission)
                assertEquals(TowerType.entries.filter(game::isUnlocked).toSet(), game.towers.map { it.type }.toSet(), mission)
                assertTrue(game.towers.any { it.level > 1 }, mission)
            }
        }
    }

    @Test
    fun `the quick mission has a winning mixed defense on every difficulty`() {
        val quickPlan = buildPlan.toMutableList().apply {
            this[2] = Placement(TowerType.CANNON, 486.0, 270.0)
        }
        for (difficulty in Difficulty.entries) {
            val game = playCampaign(GameSimulation(difficulty = difficulty, mode = MissionMode.QUICK)) {
                fortifyUsing(it, quickPlan)
            }
            assertEquals(GameState.WON, game.state, difficulty.title)
            assertEquals(6, game.wave)
        }
    }

    @Test
    fun `twin locks remix can be cleared on veteran using the unlocked tremor`() {
        val plan = twinLocksPlan + Placement(TowerType.TREMOR, 545.0, 350.0)
        val game = playCampaign(GameSimulation(BattleMap.TWIN_LOCKS, Difficulty.VETERAN, seed = 583471, fieldRank = 2)) {
            fortifyUsing(it, plan)
        }
        assertEquals(GameState.WON, game.state)
        assertTrue(game.towers.any { it.type == TowerType.TREMOR })
    }

    @Test
    fun `the upper lock can carry a full classic mission using its own placements`() {
        val game = GameSimulation(BattleMap.TWIN_LOCKS)
        assertTrue(game.switchRoute().success)
        val upperPlan = twinLocksPlan.toMutableList()
        upperPlan[1] = Placement(TowerType.RAPID, 275.0, 365.0)
        upperPlan[2] = Placement(TowerType.CANNON, 330.0, 395.0)
        upperPlan[3] = Placement(TowerType.FROST, 482.0, 375.0)
        upperPlan[5] = Placement(TowerType.ARC, 490.0, 493.0)

        playCampaign(game) { fortifyUsing(it, upperPlan) }

        assertEquals(GameState.WON, game.state)
        assertTrue(game.useUpperRoute)
        assertTrue(game.lives > 0)
    }

    @Test
    fun `an undefended base loses on every mission option`() {
        for (battleMap in BattleMap.campaignMaps) {
            for (difficulty in Difficulty.entries) {
                val game = playCampaign(GameSimulation(battleMap, difficulty)) { }

                assertEquals(GameState.LOST, game.state, "$battleMap / $difficulty")
                assertEquals(0, game.lives)
            }
        }
    }

    @Test
    fun `veteran punishes stopping defense expansion on switchback`() {
        fun play(difficulty: Difficulty) = playCampaign(GameSimulation(BattleMap.SWITCHBACK, difficulty), throughWave = 10) {
            fortifyUsing(it, switchbackPlan.take(4))
        }
        val relaxed = play(Difficulty.RELAXED)
        val normal = play(Difficulty.NORMAL)
        val veteran = play(Difficulty.VETERAN)

        assertEquals(10, relaxed.wave)
        assertEquals(GameState.PREPARING, relaxed.state)
        assertEquals(GameState.LOST, normal.state)
        assertTrue(normal.leakedEnemies > relaxed.leakedEnemies)
        assertTrue(veteran.wave < normal.wave)
        assertEquals(GameState.LOST, veteran.state)
    }

    @Test
    fun `late waves before the finale reward expanding beyond a smaller defense on veteran`() {
        for (map in listOf(BattleMap.CORRIDOR, BattleMap.SWITCHBACK)) {
            val beforeFinale = Bastion.WAVE - 1
            fun play(difficulty: Difficulty) = playCampaign(GameSimulation(map, difficulty), throughWave = beforeFinale) {
                fortifyUsing(it, planFor(map).take(8))
            }

            val normal = play(Difficulty.NORMAL)
            assertEquals(GameState.PREPARING, normal.state, "$map on Normal")
            assertEquals(beforeFinale, normal.wave)
            val veteran = play(Difficulty.VETERAN)
            assertEquals(GameState.LOST, veteran.state, "$map on Veteran")
            assertTrue(veteran.wave > 10, "$map should survive the opening with this plan")
        }
    }

    @Test
    fun `switchback build orders have a reproducible outcome`() {
        fun play() = playCampaign(GameSimulation(BattleMap.SWITCHBACK, Difficulty.NORMAL)) {
            fortifyUsing(it, switchbackPlan)
        }
        val first = play()
        val second = play()

        assertEquals(GameState.WON, first.state)
        assertEquals(first.state, second.state)
        assertEquals(first.tick, second.tick)
        assertEquals(first.gold, second.gold)
        assertEquals(first.lives, second.lives)
        assertEquals(first.kills, second.kills)
        assertEquals(first.leakedEnemies, second.leakedEnemies)
        assertEquals(first.towers.map { it.level }, second.towers.map { it.level })
    }

    @Test
    fun `two different mixed defenses win the eight wave shifting front`() {
        val forward = twinLocksPlan.toMutableList().apply {
            this[2] = Placement(TowerType.CANNON, 330.0, 395.0)
            this[3] = Placement(TowerType.FROST, 482.0, 375.0)
        }
        for (plan in listOf(twinLocksPlan, forward)) {
            val game = playCampaign(GameSimulation(BattleMap.TWIN_LOCKS, mode = MissionMode.FRONTLINE)) {
                fortifyUsing(it, plan)
            }
            assertEquals(GameState.WON, game.state)
            assertEquals(8, game.wave)
        }
    }

    @Test
    fun `each new detour can carry a full veteran campaign`() {
        for ((map, plan) in listOf(BattleMap.GLASS_FORK to glassForkDetour, BattleMap.IRON_BASIN to ironBasinDetour)) {
            val game = GameSimulation(map, Difficulty.VETERAN)
            assertTrue(game.switchRoute().success)
            playCampaign(game) {
                val reinforcements = if (it.wave >= Bastion.WAVE - 1) lateReinforcements(map) else emptyList()
                fortifyUsing(it, plan + reinforcements)
            }

            assertEquals(GameState.WON, game.state, map.title)
            assertEquals(game.totalWaves, game.wave, map.title)
            assertTrue(game.useUpperRoute)
            assertTrue(game.lives > 0, map.title)
        }
    }

    @Test
    fun `both operation routes can win using earned gold`() {
        for ((route, routePlan) in listOf(OperationRoute.SALT to saltCausewayPlan, OperationRoute.GLASS to glassForkPlan)) {
            val opening = GameSimulation(BattleMap.EMBER_RIDGE, mode = MissionMode.OPERATION)
            playCampaign(opening) { fortifyUsing(it, emberRidgePlan) }
            val branch = assertNotNull(opening.advanceOperation(route))
            playCampaign(branch) { fortifyUsing(it, routePlan) }
            val finale = assertNotNull(branch.advanceOperation())
            playCampaign(finale) { fortifyUsing(it, ironBasinPlan) }
            assertEquals(GameState.WON, finale.state, route.name)
        }
    }

    @Test
    fun `both expansion strategies can win with earned gold`() {
        for (tile in ExpansionTile.entries) {
            val game = GameSimulation(mode = MissionMode.EXPANSION)
            playCampaign(game) {
                if (it.needsExpansion) assertTrue(it.expand(tile).success)
                val plan = listOf(
                    Placement(TowerType.RAPID, 604.0, 214.0),
                    Placement(TowerType.CANNON, 692.0, 346.0),
                    Placement(TowerType.FROST, 648.0, 214.0),
                    Placement(TowerType.RAIL, 780.0, 258.0),
                    Placement(TowerType.RAPID, 824.0, 390.0),
                    Placement(TowerType.SUNDER, 736.0, 390.0),
                )
                fortifyUsing(it, plan)
            }
            assertEquals(GameState.WON, game.state, tile.name)
        }
    }

    @Test
    fun `a fresh profile can win all five training missions with its available towers`() {
        val profile = FieldProfile(trainingCleared = 0)
        for ((index, map) in Training.maps.withIndex()) {
            val game = GameSimulation(map, mode = MissionMode.TRAINING, trainingCleared = profile.trainingCleared)
            val layout = if (map == BattleMap.CORRIDOR) buildPlan.toMutableList().apply {
                this[1] = Placement(TowerType.RAPID, 381.0, 286.0)
                this[2] = Placement(TowerType.CANNON, 530.0, 226.0)
            } else planFor(map)
            playCampaign(game) { fortifyUsing(it, layout.filter { placement -> it.isUnlocked(placement.type) }) }
            assertEquals(GameState.WON, game.state, map.title)
            profile.applyTraining(profile.trainingAfterMission(game))
            assertEquals(index + 1, profile.trainingCleared)
            assertEquals(index + 1, profile.trainingAfterMission(game))
        }
        assertTrue(TowerType.entries.all { Training.unlocked(it, profile.trainingCleared, 1) })
    }

    private fun playCampaign(prepare: (GameSimulation) -> Unit): GameSimulation =
        playCampaign(GameSimulation(), prepare = prepare)

    private fun playCampaign(
        game: GameSimulation,
        throughWave: Int = game.totalWaves,
        prepare: (GameSimulation) -> Unit,
    ): GameSimulation {
        while (game.state == GameState.PREPARING && game.wave < throughWave) {
            prepare(game)
            assertTrue(game.gold >= 0, "Build orders must never spend unavailable gold")
            assertTrue(game.startWave().success)
            var waveTicks = 0
            while (game.state == GameState.RUNNING) {
                game.update()
                waveTicks++
                assertTrue(waveTicks <= GameSimulation.UPS * 120, "A wave must finish within two simulation minutes")
            }
        }
        return game
    }

    private fun fortify(game: GameSimulation) {
        val plan = if (game.mode == MissionMode.CAMPAIGN && game.wave == Marshal.WAVE - 1) {
            buildPlan + lateReinforcements(BattleMap.CORRIDOR)
        } else buildPlan
        fortifyUsing(game, plan)
    }

    private fun fortifyUsing(game: GameSimulation, plan: List<Placement>) {
        // Fill the central bends first, then cover the exit. Commands enforce every cost.
        for ((index, placement) in plan.withIndex()) {
            if (index < game.towers.size) continue
            if (game.gold < placement.type.cost) break
            assertTrue(game.buildTower(placement.type, placement.x, placement.y).success, "Invalid build-plan position: $placement")
        }
        // Earlier investments earn range/damage upgrades without free money or direct state edits.
        for (tower in game.towers) {
            while (tower.upgradeCost?.let { it <= game.gold } == true) {
                assertTrue(game.upgradeTower(tower.id).success)
            }
        }
    }

    private fun planFor(battleMap: BattleMap): List<Placement> = when (battleMap) {
        BattleMap.CORRIDOR -> buildPlan
        BattleMap.SWITCHBACK -> switchbackPlan
        BattleMap.CROSSWIND -> crosswindPlan
        BattleMap.TWIN_LOCKS -> twinLocksPlan
        BattleMap.EMBER_RIDGE -> emberRidgePlan
        BattleMap.SALT_CAUSEWAY -> saltCausewayPlan
        BattleMap.GLASS_FORK -> glassForkPlan.toMutableList().apply {
            // Prioritize splash and slow for shield escorts before buying the first Rail.
            add(6, removeAt(4))
        }
        BattleMap.IRON_BASIN -> ironBasinPlan
        BattleMap.CONFLUENCE -> error("Confluence is a Shifting Front map")
    }

    private data class Placement(val type: TowerType, val x: Double, val y: Double)

    private val switchbackPlan = listOf(
        Placement(TowerType.RAPID, 320.0, 330.0),
        Placement(TowerType.RAPID, 440.0, 225.0),
        Placement(TowerType.CANNON, 580.0, 310.0),
        Placement(TowerType.FROST, 320.0, 240.0),
        Placement(TowerType.RAIL, 650.0, 290.0),
        Placement(TowerType.ARC, 554.0, 219.0),
        Placement(TowerType.VENOM, 440.0, 344.0),
        Placement(TowerType.INFERNO, 555.0, 438.0),
        Placement(TowerType.BEACON, 625.0, 340.0),
        Placement(TowerType.CANNON, 810.0, 320.0),
        Placement(TowerType.RAPID, 160.0, 230.0),
        Placement(TowerType.CANNON, 580.0, 80.0),
        Placement(TowerType.SUNDER, 675.0, 443.0),
    )

    private val buildPlan = listOf(
        Placement(TowerType.RAPID, 240.0, 240.0),
        Placement(TowerType.RAPID, 370.0, 270.0),
        Placement(TowerType.CANNON, 530.0, 270.0),
        Placement(TowerType.FROST, 670.0, 180.0),
        Placement(TowerType.RAIL, 370.0, 430.0),
        Placement(TowerType.ARC, 230.0, 350.0),
        Placement(TowerType.VENOM, 680.0, 350.0),
        Placement(TowerType.INFERNO, 555.0, 307.0),
        Placement(TowerType.BEACON, 530.0, 400.0),
        Placement(TowerType.CANNON, 160.0, 230.0),
        Placement(TowerType.RAPID, 450.0, 430.0),
        Placement(TowerType.CANNON, 700.0, 30.0),
        Placement(TowerType.SUNDER, 435.0, 265.0),
    )

    private fun lateReinforcements(map: BattleMap) = when (map) {
        BattleMap.CORRIDOR -> listOf(
            Placement(TowerType.ARC, 765.0, 158.0),
            Placement(TowerType.RAIL, 555.0, 165.0),
            Placement(TowerType.CANNON, 775.0, 38.0),
        )
        BattleMap.SWITCHBACK -> listOf(
            Placement(TowerType.ARC, 777.0, 258.0),
            Placement(TowerType.RAIL, 670.0, 206.0),
            Placement(TowerType.CANNON, 781.0, 155.0),
        )
        BattleMap.CROSSWIND -> listOf(
            Placement(TowerType.ARC, 636.0, 270.0),
            Placement(TowerType.RAIL, 670.0, 79.0),
            Placement(TowerType.CANNON, 800.0, 195.0),
        )
        BattleMap.TWIN_LOCKS -> listOf(
            Placement(TowerType.ARC, 679.0, 493.0),
            Placement(TowerType.RAIL, 850.0, 385.0),
            Placement(TowerType.CANNON, 775.0, 505.0),
        )
        BattleMap.EMBER_RIDGE,
        BattleMap.SALT_CAUSEWAY,
        BattleMap.GLASS_FORK -> emptyList()
        BattleMap.IRON_BASIN -> listOf(
            Placement(TowerType.INFERNO, 824.0, 390.0),
            Placement(TowerType.CANNON, 868.0, 390.0),
            Placement(TowerType.SUNDER, 824.0, 258.0),
            Placement(TowerType.RAIL, 868.0, 434.0),
            Placement(TowerType.ARC, 736.0, 214.0),
            Placement(TowerType.RAPID, 868.0, 258.0),
        )
        BattleMap.CONFLUENCE -> error("Confluence is a Shifting Front map")
    }

    private val crosswindPlan = listOf(
        Placement(TowerType.RAPID, 125.0, 229.0),
        Placement(TowerType.INFERNO, 482.0, 295.0),
        Placement(TowerType.FROST, 475.0, 432.0),
        Placement(TowerType.RAPID, 318.0, 180.0),
        Placement(TowerType.SUNDER, 604.0, 346.0),
        Placement(TowerType.CANNON, 394.0, 278.0),
        Placement(TowerType.CANNON, 700.0, 225.0),
        Placement(TowerType.RAPID, 194.0, 205.0),
        Placement(TowerType.VENOM, 552.0, 205.0),
        Placement(TowerType.BEACON, 600.0, 105.0),
        Placement(TowerType.CANNON, 752.0, 90.0),
        Placement(TowerType.ARC, 414.0, 429.0),
        Placement(TowerType.RAIL, 285.0, 352.0),
    )

    private val twinLocksPlan = listOf(
        Placement(TowerType.RAPID, 150.0, 245.0),
        Placement(TowerType.RAPID, 275.0, 240.0),
        Placement(TowerType.CANNON, 330.0, 220.0),
        Placement(TowerType.FROST, 482.0, 223.0),
        Placement(TowerType.RAIL, 380.0, 363.0),
        Placement(TowerType.ARC, 495.0, 356.0),
        Placement(TowerType.VENOM, 580.0, 228.0),
        Placement(TowerType.INFERNO, 603.0, 345.0),
        Placement(TowerType.BEACON, 720.0, 374.0),
        Placement(TowerType.CANNON, 785.0, 374.0),
        Placement(TowerType.RAPID, 127.0, 365.0),
        Placement(TowerType.CANNON, 603.0, 417.0),
        Placement(TowerType.SUNDER, 730.0, 490.0),
    )

    // Fire across the return lanes from both sides of the ridge.
    private val emberRidgePlan = listOf(
        Placement(TowerType.RAPID, 384.0, 390.0),
        Placement(TowerType.RAPID, 516.0, 214.0),
        Placement(TowerType.CANNON, 428.0, 346.0),
        Placement(TowerType.INFERNO, 472.0, 390.0),
        Placement(TowerType.FROST, 340.0, 390.0),
        Placement(TowerType.RAIL, 604.0, 258.0),
        Placement(TowerType.SUNDER, 560.0, 214.0),
        Placement(TowerType.ARC, 428.0, 390.0),
        Placement(TowerType.BEACON, 208.0, 302.0),
        Placement(TowerType.VENOM, 604.0, 214.0),
        Placement(TowerType.INFERNO, 736.0, 258.0),
        Placement(TowerType.CANNON, 780.0, 214.0),
    )

    // Stagger firing positions on the long approach and protect the final ramp.
    private val saltCausewayPlan = listOf(
        Placement(TowerType.RAPID, 296.0, 126.0),
        Placement(TowerType.RAPID, 736.0, 346.0),
        Placement(TowerType.RAIL, 560.0, 346.0),
        Placement(TowerType.CANNON, 340.0, 126.0),
        Placement(TowerType.CANNON, 472.0, 302.0),
        Placement(TowerType.FROST, 692.0, 214.0),
        Placement(TowerType.INFERNO, 164.0, 170.0),
        Placement(TowerType.BEACON, 516.0, 346.0),
        Placement(TowerType.ARC, 648.0, 214.0),
        Placement(TowerType.SUNDER, 692.0, 346.0),
        Placement(TowerType.VENOM, 384.0, 126.0),
        Placement(TowerType.RAIL, 736.0, 214.0),
        Placement(TowerType.ARC, 780.0, 390.0),
        Placement(TowerType.INFERNO, 736.0, 390.0),
        Placement(TowerType.SUNDER, 604.0, 214.0),
        Placement(TowerType.RAPID, 824.0, 302.0),
        Placement(TowerType.CANNON, 648.0, 346.0),
        Placement(TowerType.RAIL, 692.0, 170.0),
        Placement(TowerType.ARC, 472.0, 346.0),
    )

    // A forward group slows either branch while the investment at the rejoin stays useful.
    private val glassForkPlan = listOf(
        Placement(TowerType.RAPID, 164.0, 214.0),
        Placement(TowerType.RAPID, 384.0, 214.0),
        Placement(TowerType.CANNON, 604.0, 346.0),
        Placement(TowerType.FROST, 428.0, 170.0),
        Placement(TowerType.RAIL, 428.0, 258.0),
        Placement(TowerType.INFERNO, 648.0, 346.0),
        Placement(TowerType.VENOM, 472.0, 258.0),
        Placement(TowerType.ARC, 736.0, 302.0),
        Placement(TowerType.SUNDER, 604.0, 390.0),
        Placement(TowerType.BEACON, 384.0, 258.0),
        Placement(TowerType.CANNON, 780.0, 346.0),
        Placement(TowerType.RAPID, 560.0, 214.0),
        Placement(TowerType.RAIL, 780.0, 302.0),
        Placement(TowerType.CANNON, 428.0, 302.0),
        Placement(TowerType.ARC, 560.0, 346.0),
        Placement(TowerType.INFERNO, 780.0, 434.0),
        Placement(TowerType.SUNDER, 648.0, 390.0),
        Placement(TowerType.RAIL, 384.0, 302.0),
        Placement(TowerType.RAPID, 824.0, 346.0),
        Placement(TowerType.CANNON, 824.0, 434.0),
    )

    private val glassForkDetour = glassForkPlan.toMutableList().apply {
        this[1] = Placement(TowerType.RAPID, 384.0, 346.0)
        this[3] = Placement(TowerType.FROST, 428.0, 346.0)
        this[11] = Placement(TowerType.RAPID, 384.0, 478.0)
    }

    // Concentrate fire across the causeway exit, with an entry tower thinning each squad.
    private val ironBasinPlan = listOf(
        Placement(TowerType.RAPID, 164.0, 214.0),
        Placement(TowerType.RAPID, 604.0, 258.0),
        Placement(TowerType.CANNON, 560.0, 258.0),
        Placement(TowerType.RAIL, 516.0, 302.0),
        Placement(TowerType.FROST, 648.0, 302.0),
        Placement(TowerType.INFERNO, 428.0, 170.0),
        Placement(TowerType.ARC, 604.0, 302.0),
        Placement(TowerType.VENOM, 516.0, 258.0),
        Placement(TowerType.SUNDER, 736.0, 258.0),
        Placement(TowerType.BEACON, 384.0, 346.0),
        Placement(TowerType.CANNON, 780.0, 258.0),
        Placement(TowerType.ARC, 780.0, 390.0),
        Placement(TowerType.RAIL, 560.0, 302.0),
    )

    private val ironBasinDetour = ironBasinPlan.toMutableList().apply {
        this[1] = Placement(TowerType.RAPID, 340.0, 390.0)
        this[2] = Placement(TowerType.CANNON, 648.0, 390.0)
        this[4] = Placement(TowerType.FROST, 692.0, 390.0)
        this[5] = Placement(TowerType.INFERNO, 428.0, 390.0)
        this[7] = Placement(TowerType.VENOM, 560.0, 434.0)
        this[8] = Placement(TowerType.SUNDER, 692.0, 434.0)
        this[10] = Placement(TowerType.CANNON, 560.0, 390.0)
    }

}
