package io.felixmenzel.towerdefence.ui

import com.badlogic.gdx.graphics.Color
import io.felixmenzel.towerdefence.simulation.BattleMap
import io.felixmenzel.towerdefence.simulation.EnemyFaction
import io.felixmenzel.towerdefence.simulation.Difficulty
import io.felixmenzel.towerdefence.simulation.Training
import io.felixmenzel.towerdefence.simulation.RailModule
import io.felixmenzel.towerdefence.simulation.RemixScore
import io.felixmenzel.towerdefence.simulation.ResearchLoadout
import io.felixmenzel.towerdefence.simulation.ResearchProgress
import io.felixmenzel.towerdefence.simulation.TremorModule
import io.felixmenzel.towerdefence.simulation.Waypoint
import io.felixmenzel.towerdefence.simulation.MissionMode
import io.felixmenzel.towerdefence.simulation.Expansion
import io.felixmenzel.towerdefence.simulation.Operation
import io.felixmenzel.towerdefence.simulation.OperationRoute
import io.felixmenzel.towerdefence.ui.DefenseScreen.Companion.BOARD_HEIGHT
import io.felixmenzel.towerdefence.ui.DefenseScreen.Companion.BOARD_WIDTH
import io.felixmenzel.towerdefence.ui.HudPalette.BACKGROUND
import io.felixmenzel.towerdefence.ui.HudPalette.BORDER
import io.felixmenzel.towerdefence.ui.HudPalette.CYAN
import io.felixmenzel.towerdefence.ui.HudPalette.MUTED
import io.felixmenzel.towerdefence.ui.HudPalette.OVERLAY
import io.felixmenzel.towerdefence.ui.HudPalette.RED
import io.felixmenzel.towerdefence.ui.HudPalette.WHITE

internal const val MAPS_PER_PAGE = 4

internal fun HudCanvas.drawMissionSetup(
    pendingMap: BattleMap,
    pendingDifficulty: Difficulty,
    pendingSeed: Int?,
    mode: MissionMode,
    mapPage: Int,
    module: TremorModule,
    rank: Int,
    railModule: RailModule,
    relayHunterUnlocked: Boolean,
    research: ResearchProgress,
    best: RemixScore?,
    feedback: String,
    feedbackError: Boolean,
    faction: EnemyFaction?,
    selectMap: (BattleMap) -> Unit,
    selectMapPage: (Int) -> Unit,
    selectDifficulty: (Difficulty) -> Unit,
    toggleRemix: () -> Unit,
    reroll: () -> Unit,
    toggleQuick: () -> Unit,
    toggleFrontline: () -> Unit,
    toggleEndless: () -> Unit,
    toggleOperation: () -> Unit,
    toggleExpansion: () -> Unit,
    confluenceMedal: Boolean,
    nextTraining: Int?,
    toggleTraining: () -> Unit,
    cycleModule: () -> Unit,
    toggleRailModule: () -> Unit,
    openWorkshop: () -> Unit,
    copyCode: () -> Unit,
    importCode: () -> Unit,
    launch: () -> Unit,
    cancel: () -> Unit,
) {
    rect(140f, 46f, 720f, 549f, OVERLAY)
    rect(140f, 591f, 720f, 4f, CYAN)
    text("MISSION SETUP", 182f, 559f, 1.65f, WHITE)
    button("Workshop / ${research.available} RP", 610f, 530f, 192f, 37f, scale = 0.82f, accent = CYAN,
        action = openWorkshop)
    val waveLabel = when (mode) {
        MissionMode.ENDLESS -> ""
        MissionMode.OPERATION -> " / 3 stages"
        else -> " / ${mode.waveCount(pendingMap)} waves"
    }
    val mapLabel = if (mode == MissionMode.EXPANSION) Expansion.TITLE else pendingMap.title
    text("${mode.title}$waveLabel / $mapLabel", 182f, 532f, 0.9f, MUTED, 410f)
    if (nextTraining != null) {
        button(if (mode == MissionMode.TRAINING) "Campaign" else "Training ${nextTraining + 1}/5",
            182f, 496f, 166f, 28f, accent = CYAN, scale = 0.76f, action = toggleTraining)
    }
    button(if (mode == MissionMode.EXPANSION) "Campaign" else "Expansion",
        396f, 496f, 94f, 28f, accent = CYAN, scale = 0.74f, action = toggleExpansion)
    button(if (mode == MissionMode.OPERATION) "Campaign" else "Operation",
        496f, 496f, 108f, 28f, accent = CYAN, scale = 0.76f, action = toggleOperation)
    button(if (mode == MissionMode.FRONTLINE) "Campaign" else "Shifting Front",
        610f, 496f, 102f, 28f, accent = CYAN, scale = 0.72f, action = toggleFrontline)
    button(if (mode == MissionMode.ENDLESS) "Campaign" else "Endless",
        718f, 496f, 84f, 28f, accent = CYAN, scale = 0.76f, action = toggleEndless)
    val maps = when (mode) {
        MissionMode.FRONTLINE -> BattleMap.entries.filter { mode.supports(it, pendingSeed) }
        MissionMode.CAMPAIGN, MissionMode.FACTION_REMIX, MissionMode.ENDLESS -> BattleMap.campaignMaps.drop(mapPage * MAPS_PER_PAGE).take(MAPS_PER_PAGE)
        MissionMode.QUICK -> BattleMap.campaignMaps.take(MAPS_PER_PAGE)
        MissionMode.EXPANSION -> listOf(BattleMap.CORRIDOR)
        MissionMode.TRAINING -> listOf(pendingMap)
        MissionMode.OPERATION -> listOf(Operation.opening, OperationRoute.SALT.map, OperationRoute.GLASS.map, Operation.finale)
    }
    val cardColumns = if (mode == MissionMode.FRONTLINE || mode == MissionMode.EXPANSION || mode == MissionMode.TRAINING) maps.size else MAPS_PER_PAGE
    val mapGap = 12f
    val mapWidth = (636f - mapGap * (cardColumns - 1)) / cardColumns
    for ((index, map) in maps.withIndex()) {
        val x = 182f + index * (mapWidth + mapGap)
        rect(x, 345f, mapWidth, 145f, BACKGROUND)
        if (mode == MissionMode.TRAINING) {
            text(map.title, x + 12f, 473f, 0.92f, CYAN)
            val reward = Training.rewards[Training.maps.indexOf(map)].joinToString(" and ") { it.title }
            text("Win this mission to unlock $reward.", x + 12f, 447f, 0.81f, MUTED)
        } else if (mode == MissionMode.EXPANSION) {
            text("FRONTIER", x + 12f, 473f, 0.92f, CYAN)
            text("Choose a sector after each of the first three waves.", x + 12f, 447f, 0.81f, MUTED)
        } else if (mode == MissionMode.OPERATION) {
            text(map.title, x + 10f, 473f, 0.83f, if (pendingMap == map) CYAN else WHITE)
            val stage = Operation.stage(map)
            text(if (stage == 2) "Stage 2 / choice" else "Stage $stage", x + 10f, 450f, 0.68f, MUTED)
        } else {
            button(map.title, x, 440f, mapWidth, 42f, enabled = mode == MissionMode.FACTION_REMIX || mode.supports(map, pendingSeed),
                accent = if (pendingMap == map) CYAN else BORDER) { selectMap(map) }
        }
        // Draw the preview from the mission route.
        val routeColor = if (pendingMap == map) CYAN else BORDER
        fun previewRoute(path: List<Waypoint>, color: Color) {
            for ((from, to) in path.zipWithNext()) {
                line(x + 15f + from.x.toFloat() / BOARD_WIDTH * (mapWidth - 30f),
                    354f + from.y.toFloat() / BOARD_HEIGHT * 72f,
                    x + 15f + to.x.toFloat() / BOARD_WIDTH * (mapWidth - 30f),
                    354f + to.y.toFloat() / BOARD_HEIGHT * 72f, 3f, color)
            }
        }
        if (mode == MissionMode.FRONTLINE && map == BattleMap.CONFLUENCE && confluenceMedal) {
            text("MEDAL / SPLIT DEFENCE", x + 12f, 438f, 0.70f, HudPalette.GOLD)
        }
        map.alternatePath?.let { previewRoute(it, MUTED) }
        previewRoute(if (mode == MissionMode.EXPANSION) Expansion.route(emptyList()) else map.path, routeColor)
    }
    if (mode.hasRemixPicker || mode == MissionMode.ENDLESS) {
        drawMapPageControls(mapPage, 638f, 307f, selectMapPage)
        val briefing = when (pendingMap) {
            BattleMap.EMBER_RIDGE -> "Cover multiple bends from the ridges."
            BattleMap.SALT_CAUSEWAY -> "Build for reach along the exposed crossing."
            BattleMap.GLASS_FORK -> "Switch branches between waves."
            BattleMap.IRON_BASIN -> "Choose a shortcut or a long detour."
            else -> null
        }
        if (faction != null) {
            text("${faction.title} / ${faction.defenses}", 304f, 330f, 0.72f, CYAN, 328f)
            text(faction.counters, 304f, 311f, 0.68f, MUTED, 328f)
        } else if (pendingMap in maps && briefing != null) {
            text(briefing, 304f, 320f, 0.75f, MUTED, 318f)
        }
    }
    if (mode == MissionMode.FRONTLINE && pendingMap == BattleMap.CONFLUENCE) {
        text("Medal / In wave 4, hit both approaches before they merge.",
            304f, 328f, 0.70f, CYAN, 510f)
        text("Move the recorded tower to the new route. Its echo must hit the rear guard.",
            304f, 310f, 0.69f, MUTED, 510f)
    }
    text("DIFFICULTY", 182f, 320f, 0.95f, WHITE)
    for ((index, difficulty) in Difficulty.entries.withIndex()) {
        button(difficulty.title, 182f + index * 212f, 254f, 196f, 42f,
            accent = if (pendingDifficulty == difficulty) CYAN else BORDER) { selectDifficulty(difficulty) }
    }
    val gold = mode.startingGold(pendingDifficulty) + if (ResearchLoadout.appliesTo(mode, pendingSeed)) {
        research.loadout.startingGoldBonus
    } else 0
    text("$gold gold / ${pendingDifficulty.startingLives} base lives / Enemy health ${pendingDifficulty.healthMultiplier}x",
        182f, 249f, 0.78f, CYAN, 636f)
    val quick = mode == MissionMode.QUICK
    val modeLabel = when {
        mode == MissionMode.ENDLESS -> "Mode / Endless"
        mode == MissionMode.OPERATION -> "Mode / Operation"
        mode == MissionMode.EXPANSION -> "Mode / Expansion"
        mode == MissionMode.FACTION_REMIX -> "Mode / Faction Remix"
        pendingSeed == null -> "Mode / Classic"
        else -> "Mode / Remix"
    }
    button(modeLabel, 182f, 210f, 178f, 24f,
        enabled = mode.hasRemixPicker, accent = if (pendingSeed == null) BORDER else CYAN, scale = 0.75f, action = toggleRemix)
    if (pendingSeed != null) {
        button("Reroll seed $pendingSeed", 370f, 210f, 182f, 24f, scale = 0.75f, action = reroll)
    } else if (mode == MissionMode.FRONTLINE) {
        val briefing = if (pendingMap == BattleMap.CONFLUENCE) "Shared choke / W4 shift" else "Two route shifts"
        text(briefing, 374f, 228f, 0.70f, MUTED, 181f)
    } else if (mode == MissionMode.EXPANSION) {
        text("Four waves / three sectors", 374f, 228f, 0.70f, MUTED, 181f)
    } else if (mode == MissionMode.OPERATION) {
        text("Six waves per stage", 374f, 228f, 0.70f, MUTED, 181f)
    } else if (mode == MissionMode.ENDLESS) {
        text("Health +28% per wave", 374f, 228f, 0.70f, MUTED, 181f)
    } else if (quick) {
        text("Mixed squads on The Corridor.", 374f, 228f, 0.75f, MUTED)
    } else {
        text("Remix varies spawns.", 374f, 228f, 0.75f, MUTED)
    }
    button(if (quick) "Switch to Campaign" else "Quick mission / 6 waves", 563f, 210f, 239f, 24f,
        accent = CYAN, scale = 0.75f, action = toggleQuick)
    button("Launch mission [Enter]", 182f, 160f, 300f, 48f, accent = CYAN) { launch() }
    button("Cancel [Esc]", 502f, 160f, 300f, 48f) { cancel() }
    button("Paste Remix code", 182f, 128f, 142f, 24f, scale = 0.76f, action = importCode)
    button("Copy code", 334f, 128f, 103f, 24f, enabled = pendingSeed != null, scale = 0.76f, action = copyCode)
    val bestLabel = best?.let { "Best: ${it.cleared} waves / ${it.lives} lives / ${it.kills} kills" }
    if (quick || mode == MissionMode.ENDLESS || pendingSeed != null) text(bestLabel ?: "No local best yet", 453f, 146f, 0.78f, CYAN, 346f)
    if (feedback.isNotEmpty()) text(feedback, 453f, 126f, 0.74f, if (feedbackError) RED else WHITE, 346f)
    if (rank >= TremorModule.REQUIRED_RANK) {
        button("Tremor / ${module.title}", 182f, 92f, 180f, 25f, scale = 0.76f, action = cycleModule)
        text("${module.radius.toInt()} impact radius  /  ${module.slowPercent}% slow", 379f, 110f, 0.77f, MUTED)
    } else {
        text("Tremor modules unlock at field rank ${TremorModule.REQUIRED_RANK}.", 182f, 106f, 0.78f, MUTED)
    }

    if (relayHunterUnlocked) {
        button("Rail / ${railModule.title}", 182f, 54f, 180f, 25f, scale = 0.76f, action = toggleRailModule)
        val detail = if (railModule == RailModule.RELAY_HUNTER) "2x shield damage / +25% vs relays / +25% reload"
            else "Equip Relay Hunter to trade fire rate for shield damage."
        text(detail, 379f, 72f, 0.77f, MUTED)
    } else {
        text("Rail workshop: defeat the Marshal on The Corridor to unlock Relay Hunter.", 182f, 72f, 0.77f, MUTED, 636f)
    }
}

internal fun HudCanvas.drawMapPageControls(page: Int, x: Float, y: Float, selectPage: (Int) -> Unit) {
    val lastPage = BattleMap.campaignMaps.lastIndex / MAPS_PER_PAGE
    if (lastPage == 0) return
    button("Prev", x, y, 46f, 28f, enabled = page > 0, scale = 0.72f) { selectPage(page - 1) }
    text("Maps ${page + 1}/${lastPage + 1}", x + 56f, y + 19f, 0.72f, MUTED)
    button("Next", x + 132f, y, 46f, 28f, enabled = page < lastPage, scale = 0.72f) { selectPage(page + 1) }
}
