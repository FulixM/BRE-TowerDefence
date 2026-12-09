package io.felixmenzel.towerdefence.simulation

import java.util.Locale

data class RemixChallenge(
    val map: BattleMap,
    val difficulty: Difficulty,
    val seed: Int,
    val elevatedTerrain: Boolean = true,
    val gridPlacement: Boolean = elevatedTerrain,
    val factionRules: Boolean = false,
) {
    init {
        require(seed in SEED_RANGE && (!gridPlacement || elevatedTerrain) && map in BattleMap.campaignMaps)
        require(!factionRules || map == FactionWaves.map && gridPlacement)
    }

    val faction: EnemyFaction? = if (factionRules) FactionWaves.faction(seed) else null

    val code: String get() {
        val rules = when {
            factionRules -> 4
            gridPlacement -> 3
            elevatedTerrain -> 2
            else -> 1
        }
        return "BRE$rules-${map.code}-${difficulty.code}-$seed"
    }

    companion object {
        val SEED_RANGE = 100000..999999

        fun parse(code: String): RemixChallenge? {
            val normalized = code.trim()
            if (normalized.length != 15) return null
            val parts = normalized.uppercase(Locale.ROOT).split('-')
            if (parts.size != 4 || parts[0] !in setOf("BRE1", "BRE2", "BRE3", "BRE4") || parts[3].length != 6) return null
            val map = BattleMap.campaignMaps.firstOrNull { it.code == parts[1] } ?: return null
            val difficulty = Difficulty.entries.firstOrNull { it.code == parts[2] } ?: return null
            val seed = parts[3].toIntOrNull()?.takeIf { it in SEED_RANGE } ?: return null
            val factionRules = parts[0] == "BRE4"
            if (factionRules && map != FactionWaves.map) return null
            return RemixChallenge(map, difficulty, seed, parts[0] != "BRE1",
                parts[0] == "BRE3" || factionRules, factionRules)
        }
    }
}

data class RemixScore(val cleared: Int, val lives: Int, val kills: Int) : Comparable<RemixScore> {
    override fun compareTo(other: RemixScore) = compareValuesBy(this, other, { it.cleared }, { it.lives }, { it.kills })

    internal fun encode() = "$cleared,$lives,$kills"

    companion object {
        internal fun decode(value: String, limit: Int = Waves.total): RemixScore? {
            val fields = value.split(',').map { it.toIntOrNull() ?: return null }
            if (fields.size != 3 || fields.any { it < 0 } || fields[0] > limit) return null
            return RemixScore(fields[0], fields[1], fields[2])
        }
    }
}

/** One best result per challenge. The launcher supplies persistent key/value storage. */
class RemixRecords(
    private val load: (String) -> String = { "" },
    private val save: (String, String) -> Unit = { _, _ -> },
) {
    internal fun best(challenge: RemixChallenge): RemixScore? =
        RemixScore.decode(load(challenge.code), if (challenge.factionRules) FactionWaves.count else Waves.total)

    internal fun quickBest(difficulty: Difficulty): RemixScore? = best(quickKey(difficulty, gridPlacement = true))

    internal fun endlessBest(map: BattleMap, difficulty: Difficulty): RemixScore? =
        RemixScore.decode(load(endlessKey(map, difficulty)), EndlessWaves.WAVE_LIMIT)

    private fun endlessKey(map: BattleMap, difficulty: Difficulty) = "ENDLESS-${map.code}-${difficulty.code}"

    private fun best(key: String): RemixScore? = RemixScore.decode(load(key))

    private fun quickKey(difficulty: Difficulty, gridPlacement: Boolean) = "QUICK${if (gridPlacement) 2 else 1}-${difficulty.code}"

    internal fun submit(game: GameSimulation): Boolean {
        val (code, score) = improvedRecord(game) ?: return false
        save(code, score)
        return true
    }

    internal fun improvedRecord(game: GameSimulation): Pair<String, String>? {
        val key = when (game.mode) {
            MissionMode.ENDLESS -> endlessKey(game.battleMap, game.difficulty)
            MissionMode.QUICK -> quickKey(game.difficulty, game.gridPlacement)
            else -> game.challenge?.code ?: return null
        }
        val cleared = when (game.state) {
            GameState.WON, GameState.LOST -> game.clearedWaves
            GameState.PREPARING -> if (game.isEndless && game.wave > 0) game.wave else return null
            GameState.RUNNING -> return null
        }
        if (game.isEndless && cleared == 0) return null
        val score = RemixScore(cleared, game.lives, game.kills)
        val previous = when {
            game.isEndless -> endlessBest(game.battleMap, game.difficulty)
            game.challenge != null -> best(game.challenge)
            else -> best(key)
        }
        if (previous != null && score <= previous) return null
        return key to score.encode()
    }
}
