package io.felixmenzel.towerdefence.simulation

/** Progress is independent of an active defence. The desktop launcher supplies local persistence. */
class FieldProfile(
    initialXp: Int = 0,
    relayHunterUnlocked: Boolean = false,
    research: ResearchProgress = ResearchProgress(),
    trainingCleared: Int? = null,
    private val saveXp: (Int) -> Unit = {},
) {
    var relayHunterUnlocked: Boolean = relayHunterUnlocked
        private set
    var research = research
        private set
    var trainingCleared = trainingCleared
        private set

    internal fun trainingAfterMission(game: GameSimulation): Int? {
        val cleared = trainingCleared ?: return null
        if (game.mode != MissionMode.TRAINING || game.state != GameState.WON ||
            Training.maps.getOrNull(cleared) != game.battleMap) return cleared
        return cleared + 1
    }

    internal fun applyTraining(cleared: Int?) {
        trainingCleared = cleared
    }

    var xp: Int = initialXp.coerceAtLeast(0)
        private set
    val rank: Int get() = xp / XP_PER_RANK + 1
    val rankXp: Int get() = xp % XP_PER_RANK

    internal fun award(state: GameState, wave: Int): Int {
        val total = totalAfterMission(state, wave)
        if (total > xp) saveXp(total)
        return applyTotal(total)
    }

    internal fun totalAfterMission(state: GameState, wave: Int): Int {
        val cleared = when (state) {
            GameState.WON -> wave
            GameState.LOST -> (wave - 1).coerceAtLeast(0)
            else -> return xp
        }
        val reward = cleared * 20 + if (state == GameState.WON) 100 else 0
        return (xp.toLong() + reward).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    internal fun applyTotal(total: Int): Int {
        val earned = total - xp
        xp = total
        return earned
    }

    internal fun applyResearch(updated: ResearchProgress): Int {
        val gained = updated.earned - research.earned
        research = updated
        return gained
    }

    internal fun relayHunterAfterMission(game: GameSimulation): Boolean =
        relayHunterUnlocked || (game.state == GameState.WON && game.mode == MissionMode.CAMPAIGN &&
            game.battleMap == BattleMap.CORRIDOR && game.wave == Marshal.WAVE)

    internal fun applyRelayHunterUnlock(unlocked: Boolean): Boolean {
        val newlyUnlocked = unlocked && !relayHunterUnlocked
        relayHunterUnlocked = relayHunterUnlocked || unlocked
        return newlyUnlocked
    }

    companion object {
        const val XP_PER_RANK = 100
    }
}
