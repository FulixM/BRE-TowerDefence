package io.felixmenzel.towerdefence.simulation

import java.util.Collections

internal const val CONFLUENCE_MERGE_X = 520.0

private val confluenceSharedPath = listOf(
    Waypoint(CONFLUENCE_MERGE_X, 290.0),
    Waypoint(660.0, 290.0),
    Waypoint(730.0, 390.0),
    Waypoint(850.0, 390.0),
)

private val glassForkSharedPath = listOf(
    Waypoint(550.0, 275.0),
    Waypoint(665.0, 275.0),
    Waypoint(735.0, 390.0),
    Waypoint(850.0, 390.0),
)

private val ironBasinSharedPath = listOf(Waypoint(737.0, 325.0), Waypoint(850.0, 325.0))

/** Authored routes in the existing 900 x 560 world; coordinates denote enemy centres. */
enum class BattleMap(val title: String, val code: String, path: List<Waypoint>, alternate: List<Waypoint>? = null) {
    // Preserve the first mission's route exactly, so its established balance remains reproducible.
    CORRIDOR(
        "The Corridor", "C",
        listOf(
            Waypoint(50.0, 160.0),
            Waypoint(300.0, 160.0),
            Waypoint(300.0, 350.0),
            Waypoint(600.0, 350.0),
            Waypoint(600.0, 100.0),
            Waypoint(850.0, 100.0),
        ),
    ),
    // The central return rewards overlapping coverage; the final bend leaves room for a fallback.
    SWITCHBACK(
        "Switchback", "S",
        listOf(
            Waypoint(50.0, 410.0),
            Waypoint(240.0, 410.0),
            Waypoint(240.0, 160.0),
            Waypoint(500.0, 160.0),
            Waypoint(500.0, 390.0),
            Waypoint(730.0, 390.0),
            Waypoint(730.0, 210.0),
            Waypoint(850.0, 210.0),
        ),
    ),
    CROSSWIND(
        "Crosswind Pass", "X",
        listOf(
            Waypoint(50.0, 120.0),
            Waypoint(210.0, 120.0),
            Waypoint(350.0, 360.0),
            Waypoint(510.0, 360.0),
            Waypoint(650.0, 145.0),
            Waypoint(850.0, 145.0),
        ),
    ),
    TWIN_LOCKS(
        "Twin Locks", "T",
        listOf(
            Waypoint(50.0, 300.0),
            Waypoint(220.0, 300.0),
            Waypoint(220.0, 145.0),
            Waypoint(425.0, 145.0),
            Waypoint(425.0, 295.0),
            Waypoint(650.0, 295.0),
            Waypoint(650.0, 440.0),
            Waypoint(850.0, 440.0),
        ),
        listOf(
            Waypoint(50.0, 300.0),
            Waypoint(220.0, 300.0),
            Waypoint(220.0, 450.0),
            Waypoint(425.0, 450.0),
            Waypoint(425.0, 295.0),
            Waypoint(650.0, 295.0),
            Waypoint(650.0, 440.0),
            Waypoint(850.0, 440.0),
        ),
    ),
    CONFLUENCE(
        "Confluence", "J",
        listOf(
            Waypoint(50.0, 135.0),
            Waypoint(240.0, 135.0),
            Waypoint(320.0, 225.0),
            Waypoint(455.0, 225.0),
        ) + confluenceSharedPath,
        listOf(
            Waypoint(50.0, 445.0),
            Waypoint(240.0, 445.0),
            Waypoint(320.0, 355.0),
            Waypoint(455.0, 355.0),
        ) + confluenceSharedPath,
    ),
    EMBER_RIDGE(
        "Ember Ridge", "E",
        listOf(
            Waypoint(50.0, 365.0),
            Waypoint(260.0, 365.0),
            Waypoint(260.0, 460.0),
            Waypoint(530.0, 460.0),
            Waypoint(530.0, 290.0),
            Waypoint(390.0, 290.0),
            Waypoint(390.0, 135.0),
            Waypoint(685.0, 135.0),
            Waypoint(685.0, 300.0),
            Waypoint(850.0, 300.0),
        ),
    ),
    SALT_CAUSEWAY(
        "Salt Causeway", "L",
        listOf(
            Waypoint(50.0, 115.0),
            Waypoint(185.0, 115.0),
            Waypoint(545.0, 285.0),
            Waypoint(748.0, 285.0),
            Waypoint(850.0, 415.0),
        ),
    ),
    GLASS_FORK(
        "Glass Fork", "G",
        listOf(
            Waypoint(50.0, 280.0),
            Waypoint(205.0, 280.0),
            Waypoint(295.0, 115.0),
            Waypoint(435.0, 115.0),
        ) + glassForkSharedPath,
        listOf(
            Waypoint(50.0, 280.0),
            Waypoint(205.0, 280.0),
            Waypoint(295.0, 420.0),
            Waypoint(465.0, 420.0),
        ) + glassForkSharedPath,
    ),
    IRON_BASIN(
        "Iron Basin", "I",
        listOf(
            Waypoint(50.0, 300.0),
            Waypoint(195.0, 300.0),
            Waypoint(315.0, 210.0),
            Waypoint(645.0, 210.0),
        ) + ironBasinSharedPath,
        listOf(
            Waypoint(50.0, 300.0),
            Waypoint(195.0, 300.0),
            Waypoint(255.0, 465.0),
            Waypoint(465.0, 465.0),
            Waypoint(465.0, 345.0),
            Waypoint(610.0, 345.0),
            Waypoint(610.0, 485.0),
            Waypoint(737.0, 485.0),
        ) + ironBasinSharedPath,
    );

    /** Neither callers nor a mutable constructor argument can alter a mission during play. */
    val path: List<Waypoint> = Collections.unmodifiableList(path.toList())
    val alternatePath: List<Waypoint>? = alternate?.let { Collections.unmodifiableList(it.toList()) }
    internal val buildSegments = (path.zipWithNext() + alternatePath.orEmpty().zipWithNext()).distinct()

    companion object {
        internal val campaignMaps = entries.filter { it != CONFLUENCE }
    }
}

/** Only these three explicit modifiers differ; rewards and wave composition remain unchanged. */
enum class Difficulty(
    val title: String,
    val code: String,
    val startingGold: Int,
    val startingLives: Int,
    val healthMultiplier: Double,
) {
    RELAXED("Relaxed", "R", 260, 30, 0.8),
    NORMAL("Normal", "N", 220, 20, 1.0),
    VETERAN("Veteran", "V", 180, 12, 1.25),
}
