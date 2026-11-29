package io.felixmenzel.towerdefence.simulation

import io.felixmenzel.towerdefence.simulation.EnemyType.ARMORED
import io.felixmenzel.towerdefence.simulation.EnemyType.FAST
import io.felixmenzel.towerdefence.simulation.EnemyType.NORMAL
import io.felixmenzel.towerdefence.simulation.EnemyType.PLATED
import io.felixmenzel.towerdefence.simulation.EnemyType.REGENERATING
import io.felixmenzel.towerdefence.simulation.EnemyType.SHIELDED
import io.felixmenzel.towerdefence.simulation.EnemyType.VANGUARD

enum class OperationRoute(val map: BattleMap, val reserveTitle: String) {
    SALT(BattleMap.SALT_CAUSEWAY, "Tower relocation"),
    GLASS(BattleMap.GLASS_FORK, "Echo delay"),
}

internal object Operation {
    const val WAVES = 6
    const val STAGES = 3
    val opening = BattleMap.EMBER_RIDGE
    val finale = BattleMap.IRON_BASIN

    fun supports(map: BattleMap) = map == opening || map == finale || OperationRoute.entries.any { it.map == map }

    fun validStage(map: BattleMap, route: OperationRoute?): Boolean = when (map) {
        opening -> route == null
        finale -> route != null
        else -> route?.map == map
    }

    fun stage(map: BattleMap): Int = when (map) {
        opening -> 1
        finale -> STAGES
        else -> 2
    }

    fun health(map: BattleMap, wave: Int): Double =
        Waves.healthMultiplier(wave) * (1.0 + 0.19 * (stage(map) - 1))

    fun plan(map: BattleMap, wave: Int): WavePlan {
        if (map == opening) return Waves.plan(wave, null)
        val squad = when (map) {
            BattleMap.SALT_CAUSEWAY -> if (wave < 4) listOf(FAST, NORMAL, FAST)
                else listOf(FAST, FAST, PLATED, NORMAL, REGENERATING)
            BattleMap.GLASS_FORK -> if (wave < 4) listOf(SHIELDED, NORMAL, FAST)
                else listOf(SHIELDED, PLATED, FAST, SHIELDED, NORMAL)
            else -> if (wave < 4) listOf(PLATED, NORMAL, FAST, ARMORED)
                else listOf(ARMORED, PLATED, FAST, SHIELDED, VANGUARD, NORMAL)
        }
        val commander = map == finale && wave == WAVES
        val enemies = List(8 + 2 * wave) { slot ->
            if (commander && slot == 0) ARMORED else squad[slot % squad.size]
        }
        val interval = 48L - 2 * wave - 2 * stage(map)
        return WavePlan(enemies, List(enemies.size) { interval }, if (commander) listOf(0) else emptyList())
    }
}
