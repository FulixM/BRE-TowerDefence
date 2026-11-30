package io.felixmenzel.towerdefence.simulation

import io.felixmenzel.towerdefence.simulation.EnemyType.*
import io.felixmenzel.towerdefence.simulation.TowerType.*

internal object Training {
    const val WAVES = 6

    val maps = listOf(BattleMap.CORRIDOR, BattleMap.IRON_BASIN, BattleMap.GLASS_FORK,
        BattleMap.SALT_CAUSEWAY, BattleMap.EMBER_RIDGE)
    val rewards = listOf(listOf(RAIL), listOf(SUNDER), listOf(ARC, VENOM), listOf(INFERNO, BEACON), listOf(TREMOR))
    private val starter = setOf(RAPID, CANNON, FROST)

    fun unlocked(type: TowerType, cleared: Int?, rank: Int): Boolean =
        if (cleared == null) rank >= type.requiredRank
        else type in starter || rewards.take(cleared).any { type in it }

    fun requirement(type: TowerType, cleared: Int?): String =
        if (cleared == null) "Rank ${type.requiredRank}" else "Training ${rewards.indexOfFirst { type in it } + 1}"

    fun validStage(map: BattleMap, cleared: Int?): Boolean =
        cleared != null && cleared in 0..maps.size && maps.indexOf(map) in 0..cleared

    fun name(map: BattleMap, wave: Int): String? = when (map to wave) {
        BattleMap.SALT_CAUSEWAY to 2 -> "Runner bursts"
        BattleMap.GLASS_FORK to 3 -> "Shield squads"
        BattleMap.IRON_BASIN to 4 -> "Armored escorts"
        else -> null
    }

    fun opening(map: BattleMap, wave: Int): WavePlan? {
        val group = when (map to wave) {
            BattleMap.SALT_CAUSEWAY to 2 -> listOf(FAST, FAST, NORMAL, NORMAL, NORMAL)
            BattleMap.GLASS_FORK to 3 -> listOf(SHIELDED, SHIELDED, FAST, NORMAL, NORMAL, FAST)
            BattleMap.IRON_BASIN to 4 -> listOf(PLATED, FAST, ARMORED, FAST, NORMAL, FAST, NORMAL)
            else -> return null
        }
        val count = Waves.enemyCount(wave)
        return WavePlan(List(count) { group[it % group.size] },
            List(count) { if ((it + 1) % group.size == 0) 120L else if (map == BattleMap.SALT_CAUSEWAY) 48L else 30L })
    }

    fun plan(map: BattleMap, wave: Int): WavePlan {
        opening(map, wave)?.let { return it }
        val plan = Waves.plan(wave, null)
        if (map != maps.first()) return plan
        return plan.copy(enemies = plan.enemies.map { if (it == PLATED || it == ARMORED) NORMAL else it })
    }
}
