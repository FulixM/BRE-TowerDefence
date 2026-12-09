package io.felixmenzel.towerdefence.lwjgl3

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.utils.BufferUtils
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.FitViewport
import io.felixmenzel.towerdefence.rendering.ScreenFonts
import io.felixmenzel.towerdefence.rendering.WorldRenderer
import io.felixmenzel.towerdefence.Main
import io.felixmenzel.towerdefence.simulation.Enemy
import io.felixmenzel.towerdefence.simulation.EnemyFaction
import io.felixmenzel.towerdefence.simulation.EnemyType
import io.felixmenzel.towerdefence.simulation.CannonSpecialization
import io.felixmenzel.towerdefence.simulation.FieldProfile
import io.felixmenzel.towerdefence.simulation.GameSimulation
import io.felixmenzel.towerdefence.simulation.MissionMode
import io.felixmenzel.towerdefence.simulation.RailModule
import io.felixmenzel.towerdefence.simulation.Waypoint
import io.felixmenzel.towerdefence.simulation.BattleMap
import io.felixmenzel.towerdefence.simulation.Difficulty
import io.felixmenzel.towerdefence.simulation.TargetPriority
import io.felixmenzel.towerdefence.simulation.GameState
import io.felixmenzel.towerdefence.simulation.TowerType
import io.felixmenzel.towerdefence.simulation.TremorModule
import io.felixmenzel.towerdefence.ui.DefenseScreen
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real LWJGL/OpenGL smoke test. Run through `lwjgl3:smokeTest`, under xvfb on CI.
 * Input is sent through the installed production InputProcessor. Test-only reflection reads
 * simulation/viewport state, avoiding debug accessors in the game's public API.
 */
object DesktopSmokeTest {
    @JvmStatic
    fun main(args: Array<String>) {
        val config = Lwjgl3ApplicationConfiguration().apply {
            setTitle("BRE Tower Defence / Desktop smoke")
            setWindowedMode(1200, 720)
            setHdpiMode(com.badlogic.gdx.graphics.glutils.HdpiMode.Logical)
            setSamples(4)
            useVsync(false)
            setForegroundFPS(60)
            disableAudio(!java.lang.Boolean.getBoolean("bre.smoke.audio"))
        }
        Lwjgl3Application(SmokeApplication(), config)
    }

    private const val PROFILE_NAME = "bre-tower-defence-smoke"
    private const val TRAINING_PROFILE = "bre-tower-defence-smoke-training"

    private class SmokeApplication : ApplicationAdapter() {
        private var game = Main(PROFILE_NAME)
        private lateinit var screen: DefenseScreen
        private lateinit var simulation: GameSimulation
        private lateinit var viewport: FitViewport
        private var ready = false
        private var frame = 0
        private var missionSetupStage = 0
        private var missionSetupFrames = 0
        private var remixSeed: Int? = null
        private var previousClipboard: String? = null
        private var frozenTick = 0L
        private var expectedRefund = 0
        private var checkpointGold = 0
        private var screenshotWritten = false
        private var regularSnapshot = emptyMap<String, Any?>()
        private var normalCapHeight = 0f
        private var normalNativeCapHeight = 0f

        override fun create() {
            val preferences = Gdx.app.getPreferences(PROFILE_NAME)
            preferences.clear()
            preferences.putInteger("xp", 80).flush()
            previousClipboard = Gdx.app.clipboard.contents
            createGame()
            ready = true
        }

        private fun createGame() {
            game.create()
            game.resize(Gdx.graphics.width, Gdx.graphics.height)
            screen = game.getScreen<DefenseScreen>()
            simulation = privateField(screen, "simulation")
            viewport = privateField(screen, "viewport")
        }

        override fun resize(width: Int, height: Int) {
            if (ready) game.resize(width, height)
        }

        override fun render() {
            game.render()
            simulation = privateField(screen, "simulation")
            if (missionSetupStage < 18) {
                checkMissionPicker()
                return
            }
            frame++
            check(frame <= 400) { "Smoke test exceeded frame budget" }
            when (frame) {
                1 -> {
                    val samples = BufferUtils.newIntBuffer(1)
                    Gdx.gl.glGetIntegerv(GL20.GL_SAMPLES, samples)
                    if (samples.get(0) >= 4) {
                        println("Geometry antialiasing active: ${samples.get(0)} samples")
                    } else {
                        val renderer = privateField<Any>(screen, "renderer")
                        val target = privateField<FrameBuffer?>(renderer, "fallbackBuffer")
                        val nativeWidth = viewport.screenWidth.toFloat() / DefenseScreen.WIDTH *
                            Gdx.graphics.backBufferWidth / Gdx.graphics.width * DefenseScreen.BOARD_WIDTH
                        check(target != null && target.width >= nativeWidth * 1.5f) {
                            "Geometry lacks both multisampling and supersampling"
                        }
                        println("Geometry antialiasing active: supersampled framebuffer ${target.width}x${target.height}")
                    }
                    check(simulation.gold == GameSimulation.START_GOLD)
                    check(simulation.state == GameState.PREPARING)
                    key(Input.Keys.NUM_8)
                    check(privateField<TowerType>(screen, "buildType") == TowerType.BEACON)
                    click(150f, 160f + DefenseScreen.BOARD_Y) // Invalid: on the route.
                    check(simulation.towers.isEmpty()) { "Invalid route placement created a tower" }
                    check(simulation.gold == GameSimulation.START_GOLD) { "Invalid placement spent gold" }
                    key(Input.Keys.NUM_1)
                }
                2 -> {
                    writeScreenshot("-build-guides")
                    click(140f, 208f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.size == 1) { "Valid mouse placement did not build" }
                    check(simulation.gold == GameSimulation.START_GOLD - TowerType.RAPID.cost)
                    val tower = simulation.towers.single()
                    check(tower.height == 2 && tower.x == 120.0 && tower.y == 214.0) { "Tower did not snap onto the summit square" }
                    key(Input.Keys.NUM_1)
                    val gold = simulation.gold
                    click(102f, 212f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.size == 1 && simulation.gold == gold) { "Occupied square accepted a second build" }
                    key(Input.Keys.ESCAPE)
                    click(140f, 233f + DefenseScreen.BOARD_Y) // Select from anywhere in the same square.
                    check(tower.targetPriority == TargetPriority.FIRST)
                    key(Input.Keys.T)
                    check(tower.targetPriority == TargetPriority.STRONGEST) { "Target shortcut did not change selected tower" }
                    key(Input.Keys.T)
                    check(tower.targetPriority == TargetPriority.NEAREST)
                    key(Input.Keys.T)
                    check(tower.targetPriority == TargetPriority.FIRST)
                    val button = viewport.project(Vector2(1049f, 200f))
                    Gdx.input.setCursorPosition(button.x.roundToInt(), (Gdx.graphics.height - button.y).roundToInt())
                }
                3 -> {
                    checkUpgradeCoverage()
                    writeScreenshot("-upgrade-preview")
                    val tower = simulation.towers.single()
                    val cost = checkNotNull(tower.upgradeCost)
                    val before = simulation.gold
                    val preview = checkNotNull(tower.nextUpgrade)
                    key(Input.Keys.U)
                    check(tower.range == preview.range && tower.damage == preview.damage &&
                        tower.attackIntervalTicks == preview.attackIntervalTicks) { "Upgrade differs from preview" }
                    check(tower.level == 2) { "Upgrade shortcut did not target selected tower" }
                    check(simulation.gold == before - cost)
                    expectedRefund = tower.sellValue
                    click(1110f, 345f)
                    val echo = privateField<Any>(simulation, "echo")
                    check(privateField<Long?>(echo, "armedTowerId") == tower.id)
                    key(Input.Keys.E)
                    check(privateField<Long?>(echo, "armedTowerId") == null)
                    key(Input.Keys.E)
                    check(privateField<Long?>(echo, "armedTowerId") == tower.id)
                }
                4 -> {
                    val before = simulation.gold
                    click(1040f, 142f) // Visible Sell button in the selected-tower inspector.
                    check(simulation.towers.isEmpty()) { "Sell button did not remove tower" }
                    check(simulation.gold == before + expectedRefund)
                    check(privateField<Long?>(privateField<Any>(simulation, "echo"), "armedTowerId") == null)
                }
                5 -> {
                    val input = Gdx.input.inputProcessor
                    val gold = simulation.gold
                    key(Input.Keys.NUM_1)
                    check(input.keyDown(Input.Keys.SHIFT_LEFT))
                    check(input.keyDown(Input.Keys.SHIFT_RIGHT))
                    click(140f, 208f + DefenseScreen.BOARD_Y)
                    check(privateField<TowerType?>(screen, "buildType") == TowerType.RAPID)
                    check(input.keyUp(Input.Keys.SHIFT_LEFT))
                    click(140f, 208f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.size == 1 && simulation.gold == gold - TowerType.RAPID.cost)
                    check(privateField<TowerType?>(screen, "buildType") == TowerType.RAPID)
                    click(450f, 250f + DefenseScreen.BOARD_Y)
                    check(input.keyUp(Input.Keys.SHIFT_RIGHT))
                    check(simulation.towers.size == 2 && simulation.gold == gold - 2 * TowerType.RAPID.cost)
                    check(privateField<TowerType?>(screen, "buildType") == null)
                    check(privateField<Long?>(screen, "selectedTowerId") == simulation.towers.last().id)
                }
                6 -> {
                    val gold = simulation.gold
                    click(1111f, 607f)
                    check(simulation.towers.size == 1 && simulation.gold == gold + TowerType.RAPID.cost)
                    check(privateField<Long?>(screen, "selectedTowerId") == null)
                    key(Input.Keys.NUM_1)
                    click(450f, 250f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.Z)
                    check(simulation.towers.size == 1 && simulation.gold == gold + TowerType.RAPID.cost)
                }
                7 -> {
                    frozenTick = simulation.tick
                    key(Input.Keys.R)
                }
                8 -> {
                    check(simulation.tick == frozenTick) { "Restart confirmation did not freeze simulation" }
                    key(Input.Keys.ESCAPE)
                    check(simulation.towers.size == 1)
                }
                9 -> {
                    key(Input.Keys.R)
                    key(Input.Keys.ENTER)
                    checkFreshMission()
                    key(Input.Keys.NUM_1)
                    click(140f, 208f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.NUM_2)
                    click(450f, 250f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.size == 2)
                    key(Input.Keys.E)
                    key(Input.Keys.SPACE)
                    val echo = privateField<Any>(simulation, "echo")
                    check(privateField<Long?>(echo, "recordingTowerId") == simulation.towers.last().id)
                    check(simulation.state == GameState.RUNNING && simulation.wave == 1)
                }
                30 -> {
                    check(simulation.tick > 0L && simulation.enemies.isNotEmpty())
                    click(791f, 679f)
                    val preferences = Gdx.app.getPreferences(PROFILE_NAME)
                    check(!preferences.getBoolean("audio.sfx", true))
                    key(Input.Keys.F8)
                    check(preferences.getBoolean("audio.sfx", false))
                    click(800f, 40f) // Use the charge on the selected tower.
                    check(simulation.overdriveTowerId == simulation.towers.last().id)
                    check(!simulation.canActivateOverdrive)
                    key(Input.Keys.X)
                    check(simulation.overdriveTowerId == simulation.towers.last().id)
                    key(Input.Keys.P)
                    frozenTick = simulation.tick
                }
                50 -> {
                    check(simulation.tick == frozenTick) { "Pause advanced simulation ticks" }
                    val before = simulation.gold
                    click(1040f, 142f) // Underlying inspector cannot receive modal clicks.
                    check(simulation.gold == before) { "Paused HUD accepted a game command" }
                    key(Input.Keys.P)
                }
                55 -> {
                    key(Input.Keys.G)
                    check(privateField<Boolean>(screen, "enemyGuide"))
                    frozenTick = simulation.tick
                }
                60 -> {
                    check(simulation.tick == frozenTick) { "Enemy guide did not pause the wave" }
                    writeScreenshot("-enemy-guide")
                    key(Input.Keys.ESCAPE)
                }
                70 -> {
                    check(simulation.tick > frozenTick) { "Resume did not restart simulation" }
                    key(Input.Keys.R)
                    frozenTick = simulation.tick
                }
                75 -> {
                    check(simulation.tick == frozenTick)
                    key(Input.Keys.ENTER)
                    checkFreshMission()
                    check(Gdx.graphics.setWindowedMode(1200, 900)) { "Desktop resize failed" }
                }
                85 -> {
                    check(Gdx.graphics.width == 1200 && Gdx.graphics.height == 900)
                    check(viewport.screenY > 0) { "Tall window should have letterbox bars" }
                    key(Input.Keys.NUM_1)
                    val before = simulation.gold
                    val consumed = Gdx.input.inputProcessor.touchDown(600, 1, 0, Input.Buttons.LEFT)
                    check(!consumed) { "Letterbox click was consumed as a game action" }
                    check(simulation.gold == before && simulation.towers.isEmpty())
                    click(100f, 80f + DefenseScreen.BOARD_Y)
                    val tower = simulation.towers.single()
                    check(tower.x == 120.0 && tower.y == 82.0) {
                        "Resized click mapped to incorrect world position: ${tower.x}, ${tower.y}"
                    }
                    click(1110f, 520f) // Rail is the fourth catalogue entry.
                    click(450f, 250f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.map { it.type } == listOf(TowerType.RAPID, TowerType.RAIL))
                    key(Input.Keys.SPACE)
                }
                95 -> {
                    val fonts = privateField<ScreenFonts>(screen, "fonts")
                    normalCapHeight = fonts.get().capHeight
                    normalNativeCapHeight = normalCapHeight / fonts.get().data.scaleY
                    check(Gdx.graphics.setWindowedMode(1800, 1080))
                }
                110 -> {
                    val fonts = privateField<ScreenFonts>(screen, "fonts")
                    val font = fonts.get()
                    val density = viewport.screenWidth.toFloat() / DefenseScreen.WIDTH *
                        Gdx.graphics.backBufferWidth / Gdx.graphics.width
                    check(density >= 1.4f) { "Large-window text was not rendered at higher density" }
                    check(abs(font.data.scaleY - 1f / density) < 0.001f)
                    check(font.capHeight / font.data.scaleY > normalNativeCapHeight * 1.3f) {
                        "Text atlas was enlarged instead of regenerated at native resolution"
                    }
                    check(abs(font.capHeight - normalCapHeight) < 1.5f) { "Logical text size changed on resize" }
                    writeScreenshot("-scaled")
                }
                120 -> check(Gdx.graphics.setWindowedMode(1200, 900))
                300 -> {
                    check(simulation.state == GameState.RUNNING)
                    check(simulation.enemies.isNotEmpty())
                    writeScreenshot()
                    checkEnemyDefenses()
                    key(Input.Keys.M)
                }
                301 -> {
                    Gdx.app.clipboard.contents = "BRE1-C-N-583471"
                    click(250f, 140f) // Paste a Remix code before replacing the active defence.
                    click(332f, 184f)
                }
                302 -> {
                    click(332f, 293f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.seed == 583471)
                    finishProfileMission()
                }
                304 -> {
                    val preferences = Gdx.app.getPreferences(PROFILE_NAME)
                    check(preferences.getInteger("xp") == 200) { "A lost mission did not persist XP exactly once" }
                    check(preferences.getString("remix.BRE1-C-N-583471") == "6,0,60") { "Remix best was not saved" }
                    check(simulation.waveReports.count { it.cleared } == 6)
                    check(!simulation.waveReports.last().cleared && simulation.waveReports.last().leaked > 0)
                    click(652f, 236f) // Open the debrief from the result screen.
                    check(privateField<Boolean>(screen, "reportOpen"))
                }
                305 -> {
                    writeScreenshot("-mission-report")
                    click(500f, 151f)
                    check(!privateField<Boolean>(screen, "reportOpen"))
                    check(simulation.state == GameState.LOST)
                    key(Input.Keys.ENTER)
                }
                306 -> {
                    check(simulation.fieldRank == 3 && simulation.seed == 583471)
                    key(Input.Keys.M)
                }
                307 -> {
                    click(260f, 104f) // Standard -> Wide.
                    click(260f, 104f) // Wide -> Focused.
                    click(332f, 184f)
                }
                308 -> {
                    check(simulation.tremorModule == TremorModule.FOCUSED)
                    key(Input.Keys.NUM_0)
                    check(privateField<TowerType>(screen, "buildType") == TowerType.TREMOR)
                    click(150f, 220f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.single().type == TowerType.TREMOR)
                    check(simulation.towers.single().tremorModule == TremorModule.FOCUSED)
                    finishNextWaveForFixture()
                    key(Input.Keys.U)
                    key(Input.Keys.T)
                    checkpointGold = simulation.gold
                }
                309 -> {
                    game.dispose()
                    game = Main(PROFILE_NAME)
                    createGame()
                    checkNotNull(privateField<GameSimulation?>(screen, "startupMission")) {
                        "Relaunch did not load the local mission checkpoint"
                    }
                }
                310 -> {
                    click(332f, 293f) // Continue the saved mission on startup.
                    simulation = privateField(screen, "simulation")
                    check(simulation.state == GameState.PREPARING && simulation.seed == 583471)
                    check(simulation.wave == 1 && simulation.waveReports.single().cleared)
                    check(simulation.gold == checkpointGold)
                    val tower = simulation.towers.single()
                    check(tower.type == TowerType.TREMOR && tower.tremorModule == TremorModule.FOCUSED)
                    check(tower.level == 2 && tower.targetPriority == TargetPriority.STRONGEST)
                    check(privateField<GameSimulation?>(screen, "startupMission") == null)
                    advanceToEliteOffer()
                }
                311 -> {
                    click(815f, 606f) // Accept the optional elite wave through the HUD.
                    check(simulation.eliteOffered)
                    key(Input.Keys.SPACE)
                    check(simulation.state == GameState.RUNNING && simulation.wave == GameSimulation.ELITE_WAVE)
                    simulation.update()
                    check(simulation.enemies.single().isElite)
                }
                312 -> key(Input.Keys.M)
                313 -> {
                    click(685f, 220f) // Quick mission.
                    click(332f, 184f)
                }
                314 -> {
                    click(332f, 293f) // Confirm replacing the live campaign.
                    simulation = privateField(screen, "simulation")
                    check(simulation.mode == MissionMode.QUICK && simulation.totalWaves == 6 && simulation.gold == 330)
                    key(Input.Keys.NUM_2)
                    click(150f, 230f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.U)
                    finishNextWaveForFixture()
                    key(Input.Keys.U)
                    check(simulation.towers.single().level == 3)
                }
                315 -> {
                    click(978f, 204f) // Choose Wide in the Cannon inspector.
                    check(simulation.towers.single().cannonSpecialization == CannonSpecialization.WIDE)
                    writeScreenshot("-quick-mission")
                }
                316 -> key(Input.Keys.M)
                317 -> {
                    click(685f, 220f) // Return from Quick to Campaign.
                    click(332f, 184f)
                }
                318 -> {
                    click(332f, 293f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.mode == MissionMode.CAMPAIGN && simulation.battleMap == BattleMap.CORRIDOR)
                    repeat(simulation.totalWaves - 1) { finishNextWaveForFixture() }
                    check(simulation.startWave().success)
                    while (simulation.state == GameState.RUNNING) {
                        simulation.enemies.forEach { it.takeDamage(10000.0, piercesArmor = true) }
                        simulation.update()
                    }
                    check(simulation.state == GameState.WON)
                }
                319 -> {
                    check(Gdx.app.getPreferences(PROFILE_NAME).getBoolean("workshop.relay-hunter"))
                    game.dispose()
                    game = Main(PROFILE_NAME)
                    createGame()
                    key(Input.Keys.M)
                }
                320 -> {
                    click(260f, 66f) // Equip the persisted Relay Hunter unlock.
                    click(332f, 184f)
                }
                321 -> {
                    check(simulation.railModule == RailModule.RELAY_HUNTER)
                    key(Input.Keys.NUM_4)
                    click(150f, 230f + DefenseScreen.BOARD_Y)
                    val rail = simulation.towers.single()
                    check(rail.railModule == RailModule.RELAY_HUNTER && rail.attackIntervalTicks == 143L)
                }
                322 -> key(Input.Keys.M)
                323 -> click(707f, 547f) // Open the Workshop.
                324 -> {
                    val profile = privateField<FieldProfile>(screen, "profile")
                    check(profile.research.available == 8)
                    click(454f, 425f) // Buy Firepower rank 1.
                    check(profile.research.available == 7 && profile.research.loadout.firepower == 1)
                    check(simulation.research.firepower == 0)
                    writeScreenshot("-workshop")
                    game.dispose()
                    game = Main(PROFILE_NAME)
                    createGame()
                }
                325 -> {
                    val profile = privateField<FieldProfile>(screen, "profile")
                    check(profile.research.loadout.firepower == 1)
                    click(332f, 293f) // Resume the checkpoint with its original research snapshot.
                    simulation = privateField(screen, "simulation")
                    check(simulation.research.firepower == 0)
                    key(Input.Keys.R)
                }
                326 -> {
                    key(Input.Keys.ENTER)
                    simulation = privateField(screen, "simulation")
                    check(simulation.research.firepower == 1)
                    key(Input.Keys.M)
                }
                327 -> {
                    click(701f, 510f)
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.FRONTLINE)
                    click(332f, 184f)
                }
                328 -> {
                    check(simulation.mode == MissionMode.FRONTLINE && simulation.battleMap == BattleMap.TWIN_LOCKS)
                    key(Input.Keys.NUM_1)
                    click(150f, 245f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.NUM_1)
                    click(275f, 240f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.E)
                    key(Input.Keys.SPACE)
                    while (simulation.state == GameState.RUNNING) simulation.update()
                    check(simulation.canChooseEchoDelay)
                    click(1110f, 629f)
                    check(privateField<Boolean>(screen, "damageOpen"))
                }
                329 -> {
                    click(810f, 607f)
                    check(privateField<Boolean>(screen, "damageWholeRun"))
                    writeScreenshot("-damage-panel")
                    click(1110f, 629f)
                    check(!privateField<Boolean>(screen, "damageOpen"))
                    key(Input.Keys.E)
                    key(Input.Keys.SPACE)
                    while (simulation.state == GameState.RUNNING) simulation.update()
                    check(simulation.wave == 2 && simulation.hasRearGuard && simulation.useUpperRoute)
                    check(simulation.canChooseEchoDelay)
                }
                330 -> {
                    val firstShot = checkNotNull(simulation.echoPreviewTicks)
                    click(605f, 136f)
                    check(simulation.echoDelayed && simulation.echoPreviewTicks == firstShot + 3 * GameSimulation.UPS)
                    click(790f, 136f)
                    check(privateField<Boolean>(screen, "movePending"))
                    click(275f, 365f + DefenseScreen.BOARD_Y)
                    check(!simulation.canMoveTower)
                    check(simulation.towerAt(275.0, 365.0) != null)
                }
                331 -> {
                    writeScreenshot("-front-shift")
                    key(Input.Keys.M)
                }
                332 -> {
                    click(662f, 461f)
                    check(privateField<BattleMap>(screen, "pendingMap") == BattleMap.CONFLUENCE)
                    click(492f, 275f)
                }
                333 -> {
                    writeScreenshot("-confluence-setup")
                    click(332f, 184f)
                }
                334 -> key(Input.Keys.ENTER)
                335 -> {
                    check(simulation.mode == MissionMode.FRONTLINE && simulation.battleMap == BattleMap.CONFLUENCE)
                    check(simulation.totalWaves == 6 && !simulation.elevatedTerrain && simulation.gridPlacement)
                    key(Input.Keys.NUM_1)
                    click(208f, 214f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.U)
                    check(simulation.towerAt(208.0, 214.0)?.level == 2)
                    key(Input.Keys.NUM_2)
                    click(560f, 346f + DefenseScreen.BOARD_Y)
                    playConfluenceWave()
                    key(Input.Keys.NUM_3)
                    click(428f, 302f + DefenseScreen.BOARD_Y)
                    playConfluenceWave()
                    key(Input.Keys.NUM_4)
                    click(780f, 346f + DefenseScreen.BOARD_Y)
                    click(208f, 214f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.E)
                    playConfluenceWave()
                    check(simulation.wave == 3 && simulation.hasRearGuard && simulation.useUpperRoute)
                    check(simulation.canChooseEchoDelay)
                }
                336 -> {
                    val firstShot = checkNotNull(simulation.echoPreviewTicks)
                    click(605f, 136f)
                    check(simulation.echoDelayed && simulation.echoPreviewTicks == firstShot + 3 * GameSimulation.UPS)
                    click(790f, 136f)
                    check(privateField<Boolean>(screen, "movePending"))
                    click(208f, 390f + DefenseScreen.BOARD_Y)
                    check(simulation.towerAt(208.0, 390.0) != null && !simulation.canMoveTower)
                }
                337 -> {
                    writeScreenshot("-confluence-shift")
                    playConfluenceWave()
                    check(simulation.waveReports.last().echoHits > 0 && simulation.confluenceMedalEarned)
                    click(208f, 390f + DefenseScreen.BOARD_Y)
                    key(Input.Keys.T) // Mark the checkpoint dirty after stepping the simulation directly.
                    key(Input.Keys.L)
                    check(privateField<Boolean>(screen, "reportOpen"))
                }
                338 -> {
                    check(Gdx.app.getPreferences(PROFILE_NAME).getBoolean("profile.confluence-medal"))
                    writeScreenshot("-confluence-medal")
                    key(Input.Keys.L)
                    key(Input.Keys.M)
                    screen.render(0f) // Refresh hit areas for the newly opened menu.
                    writeScreenshot("-confluence-medal-card")
                    click(701f, 510f) // Switch from Confluence to Campaign.
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.CAMPAIGN)
                    check(privateField<Int>(screen, "pendingMapPage") == 0)
                }
                339 -> {
                    val selected = privateField<BattleMap>(screen, "pendingMap")
                    click(790f, 321f) // Browse the four new maps.
                    check(privateField<Int>(screen, "pendingMapPage") == 1)
                    check(privateField<BattleMap>(screen, "pendingMap") == selected)
                }
                340 -> {
                    writeScreenshot("-map-pack-picker")
                    click(707f, 547f)
                }
                341 -> {
                    check(privateField<Int>(screen, "workshopMapPage") == 1)
                    writeScreenshot("-map-pack-mastery")
                    click(646f, 175f)
                    check(privateField<Int>(screen, "workshopMapPage") == 0)
                }
                342 -> {
                    click(778f, 175f) // Browse Map Mastery for the new maps.
                    check(privateField<Int>(screen, "workshopMapPage") == 1)
                    key(Input.Keys.ESCAPE)
                }
                343 -> {
                    check(privateField<Int>(screen, "pendingMapPage") == 1)
                    requestMapPackMission(BattleMap.EMBER_RIDGE, 257f)
                }
                344 -> key(Input.Keys.ENTER)
                345 -> startMapPackWave(BattleMap.EMBER_RIDGE)
                346 -> {
                    writeScreenshot("-ember-ridge")
                    key(Input.Keys.M)
                }
                347 -> requestMapPackMission(BattleMap.SALT_CAUSEWAY, 419f)
                348 -> key(Input.Keys.ENTER)
                349 -> startMapPackWave(BattleMap.SALT_CAUSEWAY)
                350 -> {
                    writeScreenshot("-salt-causeway")
                    key(Input.Keys.M)
                }
                351 -> requestMapPackMission(BattleMap.GLASS_FORK, 581f)
                352 -> key(Input.Keys.ENTER)
                353 -> {
                    check(!simulation.useUpperRoute)
                    key(Input.Keys.V)
                    check(simulation.useUpperRoute && simulation.path == BattleMap.GLASS_FORK.alternatePath)
                    startMapPackWave(BattleMap.GLASS_FORK)
                }
                354 -> {
                    writeScreenshot("-glass-fork")
                    key(Input.Keys.M)
                }
                355 -> {
                    check(privateField<Int>(screen, "pendingMapPage") == 1)
                    click(250f, 222f)
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.FACTION_REMIX)
                    click(250f, 222f)
                    check(privateField<Int?>(screen, "pendingSeed") == null)
                    click(660f, 321f)
                    check(privateField<Int>(screen, "pendingMapPage") == 0)
                }
                356 -> {
                    Gdx.app.clipboard.contents = "BRE3-I-N-583471"
                    click(253f, 139f) // Importing a code selects its map and opens its page.
                    check(privateField<BattleMap>(screen, "pendingMap") == BattleMap.IRON_BASIN)
                    check(privateField<Int>(screen, "pendingMapPage") == 1)
                    click(332f, 184f)
                }
                357 -> key(Input.Keys.ENTER)
                358 -> {
                    check(simulation.challenge?.code == "BRE3-I-N-583471")
                    startMapPackWave(BattleMap.IRON_BASIN)
                }
                359 -> {
                    writeScreenshot("-iron-basin")
                    key(Input.Keys.M)
                }
                360 -> {
                    click(760f, 510f)
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.ENDLESS)
                    check(privateField<Int?>(screen, "pendingSeed") == null)
                }
                361 -> {
                    writeScreenshot("-endless-setup")
                    click(332f, 184f)
                }
                362 -> key(Input.Keys.ENTER)
                363 -> {
                    check(simulation.isEndless && simulation.battleMap == BattleMap.IRON_BASIN)
                    key(Input.Keys.SPACE)
                    check(simulation.wave == 1 && simulation.remainingToSpawn == 10)
                    repeat(600) {
                        if (simulation.state == GameState.RUNNING) {
                            simulation.update()
                            simulation.enemies.forEach { it.takeDamage(10000.0) }
                        }
                    }
                    check(simulation.state == GameState.PREPARING && simulation.clearedWaves == 1)
                    // Starting the next wave saves the latest cleared wave and its record.
                    key(Input.Keys.SPACE)
                    check(simulation.wave == 2 && simulation.remainingToSpawn == 12)
                    check(Gdx.app.getPreferences(PROFILE_NAME).getString("remix.ENDLESS-I-N").startsWith("1,"))
                }
                364 -> {
                    writeScreenshot("-endless")
                    key(Input.Keys.M)
                }
                365 -> {
                    click(550f, 510f)
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.OPERATION)
                }
                366 -> {
                    writeScreenshot("-operation-setup")
                    click(332f, 184f)
                }
                367 -> key(Input.Keys.ENTER)
                368 -> {
                    check(simulation.battleMap == BattleMap.EMBER_RIDGE && simulation.operationStage == 1)
                    clearOperationStage()
                    check(simulation.awaitingOperationAdvance)
                }
                369 -> {
                    writeScreenshot("-operation-branch")
                    click(652f, 309f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.GLASS_FORK && simulation.operationReserveAvailable)
                    clearOperationStage()
                }
                370 -> {
                    key(Input.Keys.ENTER)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.IRON_BASIN && simulation.operationReserveAvailable)
                    clearOperationStage()
                }
                371 -> {
                    check(simulation.state == GameState.WON && !simulation.awaitingOperationAdvance)
                    key(Input.Keys.M)
                }
                372 -> {
                    click(442f, 510f)
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.EXPANSION)
                }
                373 -> click(332f, 184f)
                374 -> {
                    check(simulation.mode == MissionMode.EXPANSION && simulation.frontierX == 538)
                    writeScreenshot("-expansion-start")
                    key(Input.Keys.NUM_1)
                    click(604f, 214f + DefenseScreen.BOARD_Y)
                    check(simulation.towerAt(604.0, 214.0) != null)
                    clearExpansionWave()
                }
                375 -> {
                    writeScreenshot("-expansion-choice")
                    click(650f, 249f)
                    check(!simulation.needsExpansion && simulation.frontierX == 362)
                }
                376 -> {
                    writeScreenshot("-expansion-grown")
                    clearExpansionWave()
                }
                377 -> {
                    key(Input.Keys.NUM_1)
                    check(simulation.frontierX == 186)
                    clearExpansionWave()
                }
                378 -> {
                    key(Input.Keys.NUM_2)
                    check(simulation.frontierX == 10 && simulation.towers.size == 1)
                }
                379 -> {
                    writeScreenshot("-expansion-complete")
                    key(Input.Keys.SPACE)
                    check(simulation.state == GameState.RUNNING && simulation.wave == 4)
                    game.dispose()
                    regularSnapshot = Gdx.app.getPreferences(PROFILE_NAME).get().toMap()
                    game = Main(PROFILE_NAME, developerMode = true)
                    createGame()
                }
                380 -> {
                    check(!simulation.isUnlocked(TowerType.RAIL))
                    key(Input.Keys.F12)
                }
                381 -> {
                    writeScreenshot("-developer-menu")
                    click(332f, 368f)
                    click(332f, 293f)
                    simulation = privateField(screen, "simulation")
                    check(TowerType.entries.all(simulation::isUnlocked))
                    clearOperationStage()
                }
                382 -> {
                    game.dispose()
                    check(regularSnapshot == Gdx.app.getPreferences(PROFILE_NAME).get().toMap())
                    Gdx.app.getPreferences(TRAINING_PROFILE).clear()
                    Gdx.app.getPreferences(TRAINING_PROFILE).flush()
                    game = Main(TRAINING_PROFILE)
                    createGame()
                }
                383 -> {
                    check(simulation.mode == MissionMode.TRAINING && simulation.battleMap == BattleMap.CORRIDOR)
                    check(TowerType.entries.count(simulation::isUnlocked) == 3)
                    writeScreenshot("-training-start")
                    clearOperationStage()
                }
                384 -> {
                    check(Gdx.app.getPreferences(TRAINING_PROFILE).getInteger("profile.training-cleared") == 1)
                    click(332f, 293f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.IRON_BASIN)
                    check(simulation.isUnlocked(TowerType.RAIL) && !simulation.isUnlocked(TowerType.SUNDER))
                    clearOperationStage()
                }
                385 -> {
                    check(Gdx.app.getPreferences(TRAINING_PROFILE).getInteger("profile.training-cleared") == 2)
                    game.dispose()
                    game = Main(TRAINING_PROFILE)
                    createGame()
                    check(simulation.battleMap == BattleMap.GLASS_FORK && simulation.isUnlocked(TowerType.SUNDER))
                    game.dispose()
                    game = Main(PROFILE_NAME, developerMode = true)
                    createGame()
                    key(Input.Keys.M)
                }
                386 -> {
                    Gdx.app.clipboard.contents = "BRE4-G-N-111111"
                    click(253f, 139f)
                    check(privateField<MissionMode>(screen, "pendingMode") == MissionMode.FACTION_REMIX)
                    check(privateField<BattleMap>(screen, "pendingMap") == BattleMap.GLASS_FORK)
                }
                387 -> {
                    writeScreenshot("-faction-remix-briefing")
                    click(379f, 139f)
                    check(Gdx.app.clipboard.contents == "BRE4-G-N-111111")
                    key(Input.Keys.ENTER)
                }
                388 -> {
                    check(simulation.enemyFaction == EnemyFaction.MECH_COLUMN && simulation.totalWaves == 6)
                    key(Input.Keys.SPACE)
                    repeat(200) { simulation.update() }
                    check(simulation.enemies.any { it.type == EnemyType.SHIELDED })
                }
                389 -> {
                    writeScreenshot("-faction-remix-mech")
                    screenshotWritten = true
                    println("Desktop smoke passed for mission modes, faction briefing and launch, the Confluence medal, and training.")
                    Gdx.app.exit()
                }
            }
        }

        private fun clearExpansionWave() {
            key(Input.Keys.SPACE)
            check(simulation.state == GameState.RUNNING)
            repeat(1200) {
                if (simulation.state == GameState.RUNNING) {
                    simulation.update()
                    simulation.enemies.forEach { it.takeDamage(10000.0, piercesArmor = true) }
                }
            }
            check(simulation.needsExpansion)
        }

        private fun clearOperationStage() {
            repeat(6) {
                key(Input.Keys.SPACE)
                check(simulation.state == GameState.RUNNING)
                repeat(1500) {
                    if (simulation.state == GameState.RUNNING) {
                        simulation.update()
                        simulation.enemies.forEach { it.takeDamage(10000.0, piercesArmor = true) }
                    }
                }
                check(simulation.state == if (it == 5) GameState.WON else GameState.PREPARING)
            }
        }

        private fun requestMapPackMission(map: BattleMap, cardX: Float) {
            check(privateField<Int>(screen, "pendingMapPage") == 1)
            click(cardX, 461f)
            check(privateField<BattleMap>(screen, "pendingMap") == map)
            click(332f, 184f)
            check(privateField<Boolean>(screen, "missionLaunchConfirmation"))
        }

        private fun startMapPackWave(map: BattleMap) {
            check(simulation.battleMap == map && simulation.mode == MissionMode.CAMPAIGN)
            check(simulation.wave == 0 && simulation.state == GameState.PREPARING)
            check(simulation.elevatedTerrain && simulation.gridPlacement)
            val entry = simulation.path.first()
            key(Input.Keys.SPACE)
            simulation.update()
            check(simulation.wave == 1 && simulation.state == GameState.RUNNING)
            val first = simulation.enemies.single()
            check(abs(first.x - entry.x) < 4.0 && abs(first.y - entry.y) < 4.0) {
                "First enemy did not enter ${map.title} through the active route"
            }
        }

        private fun playConfluenceWave() {
            key(Input.Keys.SPACE)
            check(simulation.state == GameState.RUNNING)
            repeat(GameSimulation.UPS * 60) {
                simulation.update()
                if (simulation.state != GameState.RUNNING) {
                    check(simulation.state == GameState.PREPARING)
                    return
                }
            }
            error("Confluence smoke wave exceeded simulation budget")
        }

        /** Exercise mission selection and abandonment confirmation before the original regression path. */
        private fun checkMissionPicker() {
            check(++missionSetupFrames <= 40) { "Mission picker smoke exceeded frame budget" }
            when (missionSetupStage++) {
                0 -> {
                    click(308f, 665f) // Mission button on the permanent HUD.
                    frozenTick = simulation.tick
                }
                1 -> {
                    check(simulation.tick == frozenTick) { "Mission setup advanced simulation" }
                    click(419f, 461f) // Switchback.
                    click(704f, 275f) // Veteran.
                }
                2 -> {
                    writeScreenshot("-mission-options")
                    click(332f, 184f) // Launch mission.
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.SWITCHBACK)
                    check(simulation.difficulty == Difficulty.VETERAN)
                    check(simulation.gold == Difficulty.VETERAN.startingGold)
                    check(simulation.lives == Difficulty.VETERAN.startingLives)
                    key(Input.Keys.SPACE)
                }
                3 -> {
                    check(simulation.state == GameState.RUNNING && simulation.wave == 1)
                    if (simulation.enemies.isEmpty()) {
                        missionSetupStage = 3 // A real frame can be shorter than one fixed simulation step.
                        return
                    }
                    val enemy = simulation.enemies.single()
                    check(enemy.maxHealth == enemy.type.baseHealth * Difficulty.VETERAN.healthMultiplier)
                    writeScreenshot("-switchback")
                    key(Input.Keys.M)
                    frozenTick = simulation.tick
                }
                4 -> {
                    check(simulation.tick == frozenTick)
                    click(280f, 461f) // Original Corridor.
                    click(492f, 275f) // Normal.
                }
                5 -> {
                    click(332f, 184f)
                    // A running defence must not be discarded before explicit confirmation.
                    check(simulation.battleMap == BattleMap.SWITCHBACK)
                    check(simulation.wave == 1)
                }
                6 -> {
                    check(simulation.tick == frozenTick)
                    click(332f, 293f) // Confirm replacing the running mission.
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.CORRIDOR)
                    check(simulation.difficulty == Difficulty.NORMAL)
                    checkFreshMission()
                }
                7 -> key(Input.Keys.M)
                8 -> {
                    click(580f, 461f) // Crosswind Pass.
                    click(332f, 184f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.CROSSWIND)
                    checkFreshMission()
                }
                9 -> {
                    key(Input.Keys.NUM_9)
                    check(privateField<TowerType>(screen, "buildType") == TowerType.SUNDER)
                    key(Input.Keys.ESCAPE)
                    click(985f, 399f) // Sunder catalogue card.
                    click(194f, 205f + DefenseScreen.BOARD_Y)
                    check(simulation.towers.single().type == TowerType.SUNDER)
                    check(simulation.gold == GameSimulation.START_GOLD - TowerType.SUNDER.cost)
                }
                10 -> {
                    writeScreenshot("-crosswind")
                    click(1040f, 142f) // Sell before returning to Corridor.
                    key(Input.Keys.M)
                }
                11 -> {
                    click(280f, 461f)
                    click(332f, 184f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.CORRIDOR)
                    checkFreshMission()
                }
                12 -> key(Input.Keys.M)
                13 -> {
                    click(742f, 461f) // Twin Locks.
                    click(270f, 221f) // Enable Remix.
                }
                14 -> {
                    val before = privateField<Int>(screen, "pendingSeed")
                    click(452f, 221f) // Reroll.
                    remixSeed = privateField<Int>(screen, "pendingSeed")
                    check(remixSeed != before)
                    click(380f, 139f)
                    check(Gdx.app.clipboard.contents == "BRE3-T-N-$remixSeed")
                    click(332f, 184f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.TWIN_LOCKS && simulation.seed == remixSeed && simulation.elevatedTerrain)
                }
                15 -> {
                    key(Input.Keys.NUM_0)
                    check(privateField<TowerType?>(screen, "buildType") == null)
                    key(Input.Keys.V)
                    check(simulation.useUpperRoute)
                    writeScreenshot("-twin-locks")
                    key(Input.Keys.R)
                }
                16 -> {
                    key(Input.Keys.ENTER)
                    check(simulation.seed == remixSeed && !simulation.useUpperRoute)
                    key(Input.Keys.M)
                }
                17 -> {
                    click(280f, 461f)
                    click(270f, 221f) // Return to Classic for the original smoke path.
                    click(332f, 184f)
                    simulation = privateField(screen, "simulation")
                    check(simulation.battleMap == BattleMap.CORRIDOR && simulation.seed == null)
                    checkFreshMission()
                }
            }
        }

        private fun key(code: Int) {
            check(Gdx.input.inputProcessor.keyDown(code)) { "Shortcut $code was not handled" }
            Gdx.input.inputProcessor.keyUp(code)
        }

        /** Project logical HUD coordinates through the production viewport into native input space. */
        private fun click(x: Float, y: Float) {
            val point = viewport.project(Vector2(x, y))
            val screenX = point.x.roundToInt()
            val screenY = (Gdx.graphics.height - point.y).roundToInt()
            check(Gdx.input.inputProcessor.touchDown(screenX, screenY, 0, Input.Buttons.LEFT)) {
                "Mouse input at $x,$y was not handled"
            }
            Gdx.input.inputProcessor.touchUp(screenX, screenY, 0, Input.Buttons.LEFT)
        }

        private fun checkFreshMission() {
            check(simulation.state == GameState.PREPARING && simulation.wave == 0)
            check(simulation.gold == GameSimulation.START_GOLD && simulation.lives == GameSimulation.START_LIVES)
            check(simulation.towers.isEmpty() && simulation.enemies.isEmpty() && simulation.shots.isEmpty())
        }

        private fun advanceToEliteOffer() {
            while (simulation.wave < GameSimulation.ELITE_WAVE - 1) finishNextWaveForFixture()
            check(simulation.canOfferElite)
        }

        private fun finishProfileMission() {
            simulation.restart()
            // Isolate profile rewards from the balance of a particular build.
            repeat(5) { finishNextWaveForFixture() }
            while (simulation.state != GameState.LOST) {
                check(simulation.startWave().success)
                while (simulation.state == GameState.RUNNING) simulation.update()
            }
            check(simulation.wave == 7)
        }

        private fun finishNextWaveForFixture() {
            check(simulation.startWave().success)
            while (simulation.state == GameState.RUNNING) {
                simulation.enemies.forEach { it.takeDamage(10000.0, piercesArmor = true) }
                simulation.update()
            }
            check(simulation.state == GameState.PREPARING)
        }

        private fun checkEnemyDefenses() {
            val fixture = GameSimulation()
            val enemies = privateField<MutableList<Enemy>>(fixture, "mutableEnemies")
            fun addEnemy(x: Double, type: EnemyType, elite: Boolean = false): Enemy {
                val route = listOf(Waypoint(x, 280.0), Waypoint(x + 100.0, 280.0))
                return Enemy(enemies.size + 1L, route, 0.0, 100.0, type, isElite = elite).also(enemies::add)
            }

            addEnemy(160.0, EnemyType.SHIELDED).takeDamage(15.0)
            addEnemy(280.0, EnemyType.SHIELDED).takeDamage(55.0)
            addEnemy(400.0, EnemyType.PLATED).takeDamage(50.0)
            addEnemy(520.0, EnemyType.REGENERATING).apply {
                takeDamage(50.0)
                update(2.0)
            }
            addEnemy(640.0, EnemyType.NORMAL, elite = true).takeDamage(80.0)
            addEnemy(760.0, EnemyType.VANGUARD)
            val commander = Enemy(101, listOf(Waypoint(400.0, 360.0), Waypoint(850.0, 360.0)),
                0.0, 100.0, EnemyType.ARMORED, isCommander = true)
            val escort = Enemy(102, listOf(Waypoint(500.0, 360.0), Waypoint(850.0, 360.0)),
                0.0, 100.0, escortCommander = commander)
            enemies.addAll(listOf(commander, escort))
            val relay = Enemy(103, listOf(Waypoint(520.0, 410.0), Waypoint(850.0, 410.0)),
                0.0, 100.0, EnemyType.SHIELDED, isMarshalRelay = true)
            val marshal = Enemy(104, listOf(Waypoint(400.0, 410.0), Waypoint(850.0, 410.0)),
                0.0, 100.0, EnemyType.ARMORED, isBoss = true, marshalRelays = listOf(relay))
            enemies.addAll(listOf(relay, marshal))

            val renderer = privateField<WorldRenderer>(screen, "renderer")
            val projection = Matrix4(viewport.camera.combined).translate(0f, DefenseScreen.BOARD_Y, 0f)
            renderer.render(fixture, 1.0, projection)
            val pixels = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
            try {
                fun expectColor(label: String, x: Float, y: Float, rgb: Int) {
                    val point = viewport.project(Vector2(x, y + DefenseScreen.BOARD_Y))
                    val px = (point.x * pixels.width / Gdx.graphics.width).toInt()
                    val py = (point.y * pixels.height / Gdx.graphics.height).toInt()
                    val actual = pixels.getPixel(px, py) ushr 8
                    for (shift in listOf(16, 8, 0)) {
                        val channel = (actual shr shift) and 255
                        val expected = (rgb shr shift) and 255
                        check(abs(channel - expected) <= 12) {
                            "$label expected RGB ${rgb.toString(16)}, got ${actual.toString(16)}"
                        }
                    }
                }

                expectColor("marshal relay protection link", 460f, 410f, 0x6bcfff)
                expectColor("commander protection link", 450f, 360f, 0x75eeb9)
                expectColor("full health after shield absorbs a shot", 150f, 301f, 0x7ce7a2)
                expectColor("remaining shield", 150f, 307f, 0x56dffa)
                expectColor("spent part of shield", 170f, 307f, 0x080d17)
                expectColor("broken shield track", 270f, 307f, 0x080d17)
                expectColor("armor plate after taking damage", 400f, 307f, 0xffcb68)
                expectColor("gap between armor plates", 403f, 307f, 0x080d17)
                expectColor("active regeneration", 542f, 301f, 0xd5a1ff)
                expectColor("critical health", 628f, 301f, 0xff7d83)
                expectColor("elite marker beside the body", 616f, 280f, 0xffe08a)
                expectColor("Vanguard shield", 750f, 307f, 0x56dffa)
                expectColor("Vanguard armor above its shield", 760f, 314f, 0xffcb68)
            } finally {
                pixels.dispose()
            }
            writeScreenshot("-enemy-defenses")
        }

        private fun checkUpgradeCoverage() {
            // This point on the downhill route is reached by a level 2 Pulse at the summit.
            val spot = viewport.project(Vector2(273f, DefenseScreen.BOARD_Y + 160f))
            val pixels = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
            try {
                val x = (spot.x * pixels.width / Gdx.graphics.width).toInt()
                val y = (spot.y * pixels.height / Gdx.graphics.height).toInt()
                val pixel = pixels.getPixel(x, y) ushr 8
                check(((pixel shr 16) and 255) > 200 && ((pixel shr 8) and 255) > 160 && (pixel and 255) < 160) {
                    "Hovering Upgrade did not render a gold marker on the newly reachable route"
                }
                check(simulation.towers.single().level == 1) { "Hovering Upgrade bought the upgrade" }
            } finally {
                pixels.dispose()
            }
        }

        private fun writeScreenshot(suffix: String = "") {
            val path = System.getProperty("bre.smoke.screenshot", "build/reports/desktop-smoke.png")
            val target = if (suffix.isEmpty()) path else path.removeSuffix(".png") + suffix + ".png"
            val file = Gdx.files.absolute(java.io.File(target).absolutePath)
            file.parent().mkdirs()
            val pixels = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
            try {
                PixmapIO.writePNG(file, pixels, -1, true)
                check(file.length() > 1000) { "Screenshot was empty" }
            } finally {
                pixels.dispose()
            }
        }

        override fun dispose() {
            game.dispose()
            Gdx.app.clipboard.contents = previousClipboard.orEmpty()
            Gdx.app.getPreferences(PROFILE_NAME).clear()
            Gdx.app.getPreferences(PROFILE_NAME).flush()
            Gdx.app.getPreferences(TRAINING_PROFILE).clear()
            Gdx.app.getPreferences(TRAINING_PROFILE).flush()
            check(screenshotWritten) { "Smoke application closed before completing all checks" }
        }

        @Suppress("UNCHECKED_CAST")
        private fun <T> privateField(instance: Any, name: String): T =
            instance.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(instance) as T
    }
}
