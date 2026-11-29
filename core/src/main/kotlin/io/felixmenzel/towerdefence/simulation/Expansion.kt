package io.felixmenzel.towerdefence.simulation

import io.felixmenzel.towerdefence.simulation.EnemyType.*

enum class ExpansionTile(val title: String, val bonusGold: Int) {
    STRAIGHT("Supply Road", 45),
    LOOP("Switchback", 0),
}

internal object Expansion {
    const val TITLE = "Frontier"
    const val WAVES = 4
    const val STRIP_WIDTH = 4 * BuildGrid.SIZE
    private const val MIDLINE = 280.0
    private val opening = listOf(
        Waypoint(frontier(0) + 28.0, MIDLINE),
        Waypoint(700.0, MIDLINE),
        Waypoint(755.0, 345.0),
        Waypoint(850.0, 345.0),
    )

    private val squads = listOf(
        listOf(NORMAL),
        listOf(NORMAL, FAST, NORMAL, ARMORED),
        listOf(FAST, PLATED, NORMAL, SHIELDED, ARMORED),
        listOf(SHIELDED, FAST, PLATED, REGENERATING, ARMORED, NORMAL),
    )

    fun frontier(added: Int): Int = BuildGrid.LEFT + (WAVES - 1 - added) * STRIP_WIDTH

    fun extension(added: Int, tile: ExpansionTile): List<Waypoint> {
        val left = frontier(added + 1)
        val right = frontier(added)
        val entry = Waypoint(left + 28.0, MIDLINE)
        val join = Waypoint(right.toDouble(), MIDLINE)
        if (tile == ExpansionTile.STRAIGHT) return listOf(entry, join)
        val bend = if (added % 2 == 0) 415.0 else 145.0
        return listOf(entry, Waypoint(left + 43.0, MIDLINE), Waypoint(left + 43.0, bend),
            Waypoint(right - 54.0, bend), Waypoint(right - 54.0, MIDLINE), join)
    }

    fun route(tiles: List<ExpansionTile>): List<Waypoint> {
        var route = opening
        for ((index, tile) in tiles.withIndex()) route = extension(index, tile) + route
        return route
    }

    fun plan(wave: Int): WavePlan {
        val squad = squads[wave - 1]
        val count = 6 + 3 * wave
        return WavePlan(List(count) { squad[it % squad.size] }, List(count) { 48L - 4 * wave })
    }
}
