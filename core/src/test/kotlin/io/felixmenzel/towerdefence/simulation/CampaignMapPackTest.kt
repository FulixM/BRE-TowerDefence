package io.felixmenzel.towerdefence.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CampaignMapPackTest {
    private val maps = listOf(BattleMap.EMBER_RIDGE, BattleMap.SALT_CAUSEWAY, BattleMap.GLASS_FORK, BattleMap.IRON_BASIN)

    @Test
    fun `each new campaign has four distinct assaults in classic and remix`() {
        for (wave in listOf(8, 12, 16, 20)) {
            assertEquals(maps.size, maps.map { MissionMode.CAMPAIGN.waveName(it, wave) }.toSet().size)
            val baseline = Waves.plan(wave, null)
            for (map in maps) {
                val classic = MissionMode.CAMPAIGN.plan(map, wave, null)
                val remix = MissionMode.CAMPAIGN.plan(map, wave, 583471)
                assertEquals(baseline.enemies.size, classic.enemies.size)
                assertNotEquals(baseline, classic)
                assertEquals(classic.enemies.groupingBy { it }.eachCount(), remix.enemies.groupingBy { it }.eachCount())
                assertNotEquals(classic, remix)
                assertEquals(remix, MissionMode.CAMPAIGN.plan(map, wave, 583471))
                assertTrue(classic.enemies.all { it.firstWave <= wave })
            }
            for (map in BattleMap.campaignMaps - maps.toSet()) {
                assertEquals(baseline, MissionMode.CAMPAIGN.plan(map, wave, null))
            }
        }
    }

    @Test
    fun `the alternate map route survives a campaign checkpoint`() {
        for (map in listOf(BattleMap.GLASS_FORK, BattleMap.IRON_BASIN)) {
            val game = GameSimulation(map, seed = 583471)
            assertTrue(game.switchRoute().success)
            var encoded = ""
            val saves = MissionSaves({ encoded }, { encoded = it })
            saves.save(assertNotNull(game.checkpoint()))
            val restored = assertNotNull(GameSimulation.restore(assertNotNull(saves.load())))
            assertEquals(game.challenge, restored.challenge)
            assertTrue(restored.useUpperRoute)
            assertEquals(map.alternatePath, restored.path)
            assertEquals(map.path, restored.inactivePath)
        }
    }
}
