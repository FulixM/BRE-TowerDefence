package io.felixmenzel.towerdefence.simulation

import io.felixmenzel.towerdefence.simulation.EnemyType.ARMORED
import io.felixmenzel.towerdefence.simulation.EnemyType.FAST
import io.felixmenzel.towerdefence.simulation.EnemyType.NORMAL
import io.felixmenzel.towerdefence.simulation.EnemyType.PLATED
import io.felixmenzel.towerdefence.simulation.EnemyType.REGENERATING
import io.felixmenzel.towerdefence.simulation.EnemyType.SHIELDED
import io.felixmenzel.towerdefence.simulation.EnemyType.VANGUARD
import kotlin.math.roundToInt
import kotlin.random.Random

internal object Waves {
    private const val OPENING_WAVES = 10

    private data class Assault(
        val name: String,
        val intervalTicks: Long,
        val groups: Int,
        val squad: List<EnemyType>,
    )

    private val lateWaves = listOf(
        Assault("Shield rush", 27, 5, listOf(SHIELDED, FAST, FAST, NORMAL, SHIELDED, FAST)),
        Assault("Armored column", 27, 5, listOf(ARMORED, PLATED, PLATED, NORMAL, ARMORED, FAST)),
        Assault("Reaver packs", 25, 4, listOf(REGENERATING, FAST, REGENERATING, NORMAL, FAST, REGENERATING, SHIELDED, FAST)),
        Assault("Siege line", 25, 4, listOf(SHIELDED, PLATED, ARMORED, FAST, SHIELDED, PLATED, REGENERATING, VANGUARD)),
        Assault("First siege", 24, 4, listOf(ARMORED, SHIELDED, PLATED, FAST, REGENERATING, NORMAL, VANGUARD, PLATED, FAST)),
        Assault("Reinforcements", 24, 4, listOf(FAST, NORMAL, FAST, SHIELDED, PLATED, REGENERATING, FAST, ARMORED, VANGUARD)),
        Assault("Command patrol", 25, 4, listOf(ARMORED, PLATED, SHIELDED, FAST, NORMAL, REGENERATING, PLATED, FAST, VANGUARD)),
        Assault("Closing ranks", 23, 4, listOf(SHIELDED, FAST, ARMORED, NORMAL, FAST, REGENERATING, PLATED, VANGUARD, FAST, NORMAL)),
        Assault("Double command", 25, 4, listOf(ARMORED, SHIELDED, PLATED, FAST, REGENERATING, NORMAL, PLATED, VANGUARD, FAST, NORMAL)),
        Assault("Last stand", 23, 6, listOf(ARMORED, FAST, NORMAL, SHIELDED, PLATED, REGENERATING, VANGUARD)),
    )

    private val mapAssaults = mapOf(
        BattleMap.EMBER_RIDGE to mapOf(
            8 to Assault("Cinder pairs", 36, 11, listOf(FAST, REGENERATING)),
            12 to Assault("Ridge convoy", 28, 5, listOf(ARMORED, FAST, ARMORED, PLATED, FAST, NORMAL)),
            16 to Assault("Ash surge", 25, 4, listOf(REGENERATING, FAST, FAST, PLATED, NORMAL, REGENERATING, ARMORED, SHIELDED, FAST)),
            20 to Assault("Furnace line", 25, 6, listOf(ARMORED, PLATED, REGENERATING, FAST, REGENERATING, SHIELDED, VANGUARD)),
        ),
        BattleMap.SALT_CAUSEWAY to mapOf(
            8 to Assault("Salt runners", 33, 11, listOf(FAST, NORMAL)),
            12 to Assault("Crossing rush", 25, 5, listOf(FAST, FAST, PLATED, FAST, ARMORED, NORMAL)),
            16 to Assault("Whiteout", 23, 4, listOf(SHIELDED, FAST, FAST, PLATED, NORMAL, FAST, REGENERATING, SHIELDED, VANGUARD)),
            20 to Assault("Storm crossing", 23, 6, listOf(FAST, FAST, SHIELDED, FAST, PLATED, ARMORED, VANGUARD)),
        ),
        BattleMap.GLASS_FORK to mapOf(
            8 to Assault("Shield pairs", 39, 11, listOf(SHIELDED, NORMAL)),
            12 to Assault("Prism escort", 28, 5, listOf(SHIELDED, SHIELDED, FAST, PLATED, ARMORED, NORMAL)),
            16 to Assault("Mirrored column", 26, 4, listOf(SHIELDED, REGENERATING, SHIELDED, FAST, ARMORED, PLATED, FAST, SHIELDED, VANGUARD)),
            20 to Assault("Prism guard", 25, 6, listOf(SHIELDED, SHIELDED, PLATED, FAST, ARMORED, REGENERATING, VANGUARD)),
        ),
        BattleMap.IRON_BASIN to mapOf(
            8 to Assault("Iron pairs", 43, 11, listOf(PLATED, FAST)),
            12 to Assault("Foundry column", 30, 5, listOf(ARMORED, PLATED, ARMORED, NORMAL, ARMORED, FAST)),
            16 to Assault("Heavy convoy", 28, 4, listOf(ARMORED, PLATED, SHIELDED, REGENERATING, ARMORED, VANGUARD, PLATED, FAST, NORMAL)),
            20 to Assault("Iron vanguard", 27, 6, listOf(ARMORED, PLATED, VANGUARD, FAST, ARMORED, SHIELDED, VANGUARD)),
        ),
    )

    val total: Int = OPENING_WAVES + lateWaves.size

    private fun assault(wave: Int): Assault? = lateWaves.getOrNull(wave - OPENING_WAVES - 1)

    fun name(wave: Int, map: BattleMap? = null): String? = (mapAssaults[map]?.get(wave) ?: assault(wave))?.name

    fun enemyCount(wave: Int): Int = assault(wave)?.let { it.groups * it.squad.size } ?: (8 + (wave - 1) * 2)

    fun intervalTicks(wave: Int): Long = assault(wave)?.intervalTicks ?:
        ((0.85 - (wave - 1) * 0.045).coerceAtLeast(0.45) * GameSimulation.UPS).roundToInt().toLong()

    fun plan(wave: Int, seed: Int?, map: BattleMap? = null): WavePlan {
        val random = seed?.let { Random(it.toLong() + wave * 1009L) }
        val signature = mapAssaults[map]?.get(wave)
        val enemies = if (signature == null) List(enemyCount(wave)) { enemyType(wave, it) }
            else List(signature.groups * signature.squad.size) { signature.squad[it % signature.squad.size] }
        val interval = signature?.intervalTicks ?: intervalTicks(wave)
        val ordered = if (random == null) enemies else enemies.shuffled(random)
        val intervals = List(enemies.size) { interval + (random?.nextInt(-4, 5) ?: 0) }
        val commanderSlots = when (wave) {
            17 -> listOf(0)
            19 -> listOf(0, enemies.size / 2)
            else -> emptyList()
        }
        if (commanderSlots.isEmpty()) return WavePlan(ordered, intervals)
        val formation = ordered.toMutableList()
        // Move an existing Bulwark into each command slot, preserving the Remix roster and count.
        for (slot in commanderSlots) {
            if (formation[slot] == ARMORED) continue
            val bulwark = formation.indices.first { it !in commanderSlots && formation[it] == ARMORED }
            formation[bulwark] = formation[slot]
            formation[slot] = ARMORED
        }
        return WavePlan(formation, intervals, commanderSlots)
    }

    fun healthMultiplier(wave: Int): Double {
        val openingIndex = minOf(wave, OPENING_WAVES) - 1
        val openingHealth = 1.0 + openingIndex * 0.22 + openingIndex * openingIndex * 0.045
        // Late difficulty comes from the squads as well as health. Avoid extending the quadratic curve.
        val assaultIndex = (wave - OPENING_WAVES).coerceAtLeast(0)
        return openingHealth + 0.60 * assaultIndex
    }

    fun enemyType(wave: Int, index: Int): EnemyType {
        val squad = assault(wave)?.squad
        if (squad != null) return squad[index % squad.size]
        return when {
            wave >= REGENERATING.firstWave && index % 9 == 7 -> REGENERATING
            wave >= SHIELDED.firstWave && index % 7 == 5 -> SHIELDED
            wave >= PLATED.firstWave && index % 7 == 3 -> PLATED
            wave >= ARMORED.firstWave && index % 5 == 4 -> ARMORED
            wave >= FAST.firstWave && index % 3 == 2 -> FAST
            else -> NORMAL
        }
    }
}


enum class MissionMode(val title: String) {
    CAMPAIGN("Campaign"), QUICK("Quick mission"), FRONTLINE("Shifting Front"), ENDLESS("Endless"), OPERATION("Operation"), EXPANSION("Expansion"), TRAINING("Training"),
    FACTION_REMIX("Faction Remix");

    fun waveCount(map: BattleMap): Int = when (this) {
        CAMPAIGN -> Waves.total
        FACTION_REMIX -> FactionWaves.count
        ENDLESS -> EndlessWaves.WAVE_LIMIT
        OPERATION -> Operation.WAVES
        EXPANSION -> Expansion.WAVES
        TRAINING -> Training.WAVES
        QUICK -> quickWaves.size
        FRONTLINE -> if (map == BattleMap.CONFLUENCE) 6 else 8
    }

    internal val hasRemixPicker get() = this == CAMPAIGN || this == FACTION_REMIX

    internal val supportsElevation: Boolean get() = this != QUICK && this != EXPANSION

    fun startingGold(difficulty: Difficulty): Int = if (hasRemixPicker) difficulty.startingGold else 330

    internal fun plan(map: BattleMap, wave: Int, seed: Int?): WavePlan {
        if (this == QUICK) return quickWaves[wave - 1].plan
        if (this == ENDLESS) return EndlessWaves.plan(wave)
        if (this == OPERATION) return Operation.plan(map, wave)
        if (this == EXPANSION) return Expansion.plan(wave)
        if (this == TRAINING) return Training.plan(map, wave)
        if (this == FACTION_REMIX) return FactionWaves.plan(checkNotNull(seed), wave)
        if (this == CAMPAIGN && seed == null) Training.opening(map, wave)?.let { return it }
        val plan = Waves.plan(wave, seed, map.takeIf { this == CAMPAIGN })
        // Interleave the rear guard so both routes are active before the main column passes.
        return when {
            !frontlineSwitch(map, wave) -> plan
            map == BattleMap.TWIN_LOCKS && wave == 6 -> plan.withRearGuard(listOf(5, 9))
            else -> plan.withRearGuard(listOf(4, 8))
        }
    }

    internal fun waveName(map: BattleMap, wave: Int, seed: Int? = null): String? =
        when (this) {
            QUICK -> quickWaves.getOrNull(wave - 1)?.name
            FRONTLINE -> if (frontlineSwitch(map, wave)) "Front shift" else Waves.name(wave)
            CAMPAIGN -> (if (seed == null) Training.name(map, wave) else null) ?: Waves.name(wave, map)
            TRAINING -> Training.name(map, wave)
            FACTION_REMIX -> seed?.let { FactionWaves.faction(it).title }
            ENDLESS -> if (wave % 5 == 0) "Command assault" else null
            EXPANSION -> if (wave == Expansion.WAVES) "Frontier assault" else null
            OPERATION -> if (map == Operation.finale && wave == Operation.WAVES) "Basin commander" else null
        }

    internal fun healthMultiplier(wave: Int, map: BattleMap): Double = when (this) {
        QUICK -> quickWaves[wave - 1].health
        ENDLESS -> EndlessWaves.health(wave)
        OPERATION -> Operation.health(map, wave)
        else -> Waves.healthMultiplier(wave)
    }

    internal fun supports(map: BattleMap, seed: Int?): Boolean =
        when (this) {
            CAMPAIGN -> map in BattleMap.campaignMaps
            FACTION_REMIX -> map == FactionWaves.map && seed != null && seed in RemixChallenge.SEED_RANGE
            ENDLESS -> seed == null && map in BattleMap.campaignMaps
            OPERATION -> seed == null && Operation.supports(map)
            EXPANSION -> seed == null && map == BattleMap.CORRIDOR
            TRAINING -> seed == null && map in Training.maps
            QUICK -> map == BattleMap.CORRIDOR && seed == null
            FRONTLINE -> seed == null && (map == BattleMap.TWIN_LOCKS || map == BattleMap.CONFLUENCE)
        }

    internal fun frontlineUpperRoute(map: BattleMap, wave: Int): Boolean =
        if (map == BattleMap.CONFLUENCE) wave in 4..6 else wave in 3..5

    private fun frontlineSwitch(map: BattleMap, wave: Int): Boolean =
        this == FRONTLINE && frontlineUpperRoute(map, wave) != frontlineUpperRoute(map, wave - 1) &&
            wave in 1..waveCount(map)
}

private class QuickWave(
    val name: String, val health: Double, interval: Long, groups: Int, vararg squad: EnemyType,
) {
    val plan = WavePlan(List(squad.size * groups) { squad[it % squad.size] }, List(squad.size * groups) { interval })
}

private val quickWaves = listOf(
    QuickWave("Scout rush", 1.0, 38, 2, NORMAL, FAST, NORMAL, NORMAL),
    QuickWave("Heavy escort", 1.4, 35, 3, FAST, NORMAL, ARMORED, NORMAL),
    QuickWave("Shield crews", 2.0, 32, 3, PLATED, NORMAL, FAST, ARMORED, SHIELDED),
    QuickWave("Reaver chase", 2.7, 30, 3, REGENERATING, NORMAL, FAST, PLATED, ARMORED, SHIELDED),
    QuickWave("Breach teams", 3.5, 28, 4, FAST, VANGUARD, PLATED, SHIELDED, FAST),
    QuickWave("Final surge", 4.4, 26, 4, ARMORED, FAST, VANGUARD, SHIELDED, REGENERATING, PLATED),
)

internal data class WavePlan(
    val enemies: List<EnemyType>,
    val intervals: List<Long>,
    val commanderSlots: List<Int> = emptyList(),
    val marshalFormation: Boolean = false,
    val rearGuardSlots: List<Int> = emptyList(),
) {
    fun withRearGuard(slots: List<Int>): WavePlan {
        val reordered = enemies.toMutableList()
        for ((index, slot) in slots.withIndex()) {
            val source = enemies.size - slots.size + index
            reordered[source] = reordered[slot]
            reordered[slot] = enemies[source]
        }
        return copy(enemies = reordered, rearGuardSlots = slots)
    }

    fun withMarshal(): WavePlan {
        val formation = enemies.toMutableList()
        val reserved = Marshal.relaySlots.first..Marshal.SLOT
        for (slot in reserved) {
            val type = if (slot == Marshal.SLOT) ARMORED else SHIELDED
            if (formation[slot] == type) continue
            // Move existing enemies into the boss slots without changing the total roster.
            val source = formation.indices.first { it !in reserved && formation[it] == type }
            formation[source] = formation[slot]
            formation[slot] = type
        }
        return copy(enemies = formation, marshalFormation = true)
    }

    fun commanderFor(index: Int): Int? = commanderSlots.firstOrNull { index in it..it + 2 }

    val description: String = describe()

    fun describe(replaceBulwarkWithBoss: Boolean = false): String {
        val counts = enemies.groupingBy { it }.eachCount()
        val groups = EnemyType.entries.mapNotNull { type ->
            val replacements = when (type) {
                ARMORED -> commanderSlots.size + if (replaceBulwarkWithBoss || marshalFormation) 1 else 0
                SHIELDED -> if (marshalFormation) Marshal.relaySlots.count() else 0
                else -> 0
            }
            val count = (counts[type] ?: 0) - replacements
            if (count > 0) "$count ${type.title}" else null
        }
        return buildList {
            if (replaceBulwarkWithBoss) add("Bastion")
            if (marshalFormation) add("Marshal + ${Marshal.relaySlots.count()} Relays")
            if (commanderSlots.isNotEmpty()) add("${commanderSlots.size} Commander")
            addAll(groups)
        }.joinToString(" / ")
    }
}
