package io.felixmenzel.towerdefence.simulation

import io.felixmenzel.towerdefence.simulation.EnemyType.*
import java.util.Collections
import java.util.Random

enum class EnemyFaction(val title: String, val defenses: String, val counters: String) {
    MECH_COLUMN("Mech Column", "Shields and armor", "Sunder breaks shields. Rail bypasses armor."),
    SCRAP_ORCS("Scrap Orcs", "Fast packs and armored leaders", "Frost bunches packs for Cannon splash."),
}

internal object FactionWaves {
    val map = BattleMap.GLASS_FORK
    const val count = 6

    // Authored squads limit heavy units. The seed varies squad order and cadence independently of terrain.
    private val mech = listOf(
        listOf(listOf(NORMAL, SHIELDED), listOf(NORMAL, NORMAL), listOf(SHIELDED, NORMAL)),
        listOf(listOf(NORMAL, SHIELDED, NORMAL), listOf(PLATED, NORMAL), listOf(SHIELDED, NORMAL, SHIELDED)),
        listOf(listOf(SHIELDED, NORMAL, SHIELDED), listOf(PLATED, PLATED), listOf(NORMAL, SHIELDED, SHIELDED)),
        listOf(listOf(VANGUARD, NORMAL), listOf(SHIELDED, NORMAL, SHIELDED), listOf(PLATED, PLATED, NORMAL)),
        listOf(listOf(PLATED, PLATED, NORMAL), listOf(SHIELDED, SHIELDED, SHIELDED), listOf(VANGUARD, NORMAL, NORMAL)),
        listOf(listOf(VANGUARD, NORMAL, VANGUARD), listOf(SHIELDED, SHIELDED, SHIELDED), listOf(PLATED, NORMAL, PLATED)),
    )

    private val orcs = listOf(
        listOf(listOf(NORMAL, NORMAL, FAST), listOf(NORMAL, NORMAL), listOf(FAST, FAST, NORMAL)),
        listOf(listOf(NORMAL, NORMAL, FAST), listOf(FAST, FAST, FAST), listOf(NORMAL, ARMORED, NORMAL)),
        listOf(listOf(NORMAL, PLATED, NORMAL), listOf(FAST, FAST, FAST, FAST), listOf(NORMAL, NORMAL, NORMAL)),
        listOf(listOf(NORMAL, ARMORED, NORMAL), listOf(FAST, FAST, FAST, FAST), listOf(NORMAL, PLATED, NORMAL)),
        listOf(listOf(NORMAL, PLATED, NORMAL), listOf(NORMAL, ARMORED, NORMAL), listOf(FAST, FAST, FAST, FAST, FAST)),
        listOf(listOf(NORMAL, ARMORED, NORMAL, NORMAL), listOf(FAST, FAST, FAST, FAST, FAST), listOf(PLATED, NORMAL, PLATED)),
    )

    fun faction(seed: Int): EnemyFaction =
        if (Random(seed.toLong() xor 0x4D3C68B2L).nextInt(100) < 50) EnemyFaction.MECH_COLUMN else EnemyFaction.SCRAP_ORCS

    fun plan(seed: Int, wave: Int): WavePlan {
        val faction = faction(seed)
        val squads = (if (faction == EnemyFaction.MECH_COLUMN) mech else orcs)[wave - 1].toMutableList()
        val random = Random(seed.toLong() * 31 + wave * 10_007L)
        Collections.shuffle(squads, random)
        val intervals = squads.flatMap { squad ->
            List(squad.size) { index ->
                val base = when {
                    index == squad.lastIndex -> 95L
                    faction == EnemyFaction.MECH_COLUMN -> 43L
                    else -> 18L
                }
                base + random.nextInt(9) - 4
            }
        }
        return WavePlan(squads.flatten(), intervals)
    }
}
