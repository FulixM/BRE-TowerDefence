package io.felixmenzel.towerdefence.simulation

import io.felixmenzel.towerdefence.simulation.EnemyType.*
import kotlin.math.pow

internal object EndlessWaves {
    // Keep wave, kill and economy counters within their serialized Int range.
    const val WAVE_LIMIT = Int.MAX_VALUE / 4096
    private const val MAX_ENEMIES = 70
    private const val GROWTH_WAVES = 31

    private val squads = listOf(
        1 to listOf(NORMAL),
        2 to listOf(NORMAL, FAST, NORMAL),
        4 to listOf(FAST, ARMORED, NORMAL, FAST, PLATED),
        6 to listOf(FAST, PLATED, SHIELDED, REGENERATING, ARMORED, FAST),
        8 to listOf(FAST, PLATED, VANGUARD, SHIELDED, FAST, ARMORED, REGENERATING),
    )

    fun plan(wave: Int): WavePlan {
        val squad = squads.last { it.first <= wave }.second
        val count = 8 + 2 * wave.coerceAtMost(GROWTH_WAVES)
        val rotation = (wave - 1) % squad.size
        val commander = wave % 5 == 0
        val enemies = List(count) { index ->
            if (commander && index == 0) ARMORED else squad[(index + rotation) % squad.size]
        }
        val interval = (48L - 2L * (wave - 1)).coerceAtLeast(14L)
        return WavePlan(enemies, List(count) { interval }, if (commander) listOf(0) else emptyList())
    }

    fun health(wave: Int): Double {
        val steps = wave - 1
        // Continue growing past the exponential range without approaching floating-point overflow.
        return 1.28.pow(steps.coerceAtMost(200)) * (1.0 + (steps - 200).coerceAtLeast(0) * 0.28)
    }

    fun speed(wave: Int): Double = 1.0 + (wave - 1).coerceAtMost(30) * 0.018

    fun resolvedEnemies(waves: Int): Int {
        val ramp = waves.coerceAtMost(GROWTH_WAVES)
        return ramp * (ramp + 9) + (waves - ramp) * MAX_ENEMIES
    }
}
