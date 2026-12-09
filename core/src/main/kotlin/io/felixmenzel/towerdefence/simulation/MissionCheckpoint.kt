package io.felixmenzel.towerdefence.simulation

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.CRC32

/** An intermission snapshot. The next wave starts with no enemies or live shots. */
internal data class MissionCheckpoint(
    val map: BattleMap,
    val difficulty: Difficulty,
    val seed: Int?,
    val fieldRank: Int,
    val tremorModule: TremorModule,
    val useUpperRoute: Boolean,
    val tick: Long,
    val wave: Int,
    val gold: Int,
    val lives: Int,
    val kills: Int,
    val leaked: Int,
    val nextEnemyId: Long,
    val nextTowerId: Long,
    val eliteOffered: Boolean,
    val towers: List<TowerCheckpoint>,
    val echo: EchoCheckpoint,
    val reports: List<WaveReport>,
    val mode: MissionMode = MissionMode.CAMPAIGN,
    val railModule: RailModule = RailModule.STANDARD,
    val research: ResearchLoadout = ResearchLoadout.EMPTY,
    val elevatedTerrain: Boolean = false,
    val gridPlacement: Boolean = false,
    val lastBuildUndoable: Boolean = false,
    val towerMoved: Boolean = false,
    val echoDelaySpent: Boolean = false,
    val echoDelayed: Boolean = false,
    val damageWave: Map<TowerType, Double> = emptyMap(),
    val damageRun: Map<TowerType, Double> = emptyMap(),
    val operationRoute: OperationRoute? = null,
    val operationReserveAvailable: Boolean = false,
    val expansionTiles: List<ExpansionTile> = emptyList(),
    val trainingCleared: Int? = null,
    val healthWave: Map<TowerType, Double> = emptyMap(),
    val healthRun: Map<TowerType, Double> = emptyMap(),
    val shieldWave: Map<TowerType, Double> = emptyMap(),
    val shieldRun: Map<TowerType, Double> = emptyMap(),
    val echoSourceId: Long? = null,
    val confluenceTowerId: Long? = null,
    val confluenceMedalEarned: Boolean = false,
)

internal fun MissionCheckpoint.hasValidFrontlineAndDamage(): Boolean =
    (mode == MissionMode.FRONTLINE || mode == MissionMode.OPERATION || !towerMoved && !echoDelaySpent && !echoDelayed) &&
        (!towerMoved || wave > 0) && (!echoDelaySpent || wave > 1) &&
        (!echoDelayed || !echoDelaySpent && echo.impacts.isNotEmpty()) &&
        damageRun.values.all { it.isFinite() && it > 0.0 } &&
        damageWave.all { (type, amount) -> amount.isFinite() && amount > 0.0 && amount <= (damageRun[type] ?: 0.0) }

internal fun MissionCheckpoint.hasValidWave(): Boolean {
    val total = mode.waveCount(map)
    val canSaveCompletion = mode == MissionMode.OPERATION && map != Operation.finale
    return wave in 0 until total || canSaveCompletion && wave == total
}

internal fun MissionCheckpoint.hasValidOperation(): Boolean {
    if (mode != MissionMode.OPERATION) return operationRoute == null && !operationReserveAvailable
    if (!Operation.validStage(map, operationRoute)) return false
    if (operationRoute == null && operationReserveAvailable) return false
    if (towerMoved && operationRoute != OperationRoute.SALT) return false
    if ((echoDelaySpent || echoDelayed) && operationRoute != OperationRoute.GLASS) return false
    if (operationReserveAvailable && (towerMoved || echoDelaySpent) || echoDelayed && !operationReserveAvailable) return false
    if (map == operationRoute?.map && !operationReserveAvailable && !towerMoved && !echoDelaySpent) return false
    if (wave == mode.waveCount(map)) return echo.armedTowerId == null && echo.impacts.isEmpty() && !echoDelayed
    return true
}

internal fun MissionCheckpoint.hasValidExpansion(): Boolean {
    if (mode != MissionMode.EXPANSION) return expansionTiles.isEmpty()
    return gridPlacement && !elevatedTerrain && expansionTiles.size in (wave - 1).coerceAtLeast(0)..wave &&
        expansionTiles.size < Expansion.WAVES
}

internal fun MissionCheckpoint.hasValidTraining(): Boolean =
    (trainingCleared == null || trainingCleared in 0..Training.maps.size) &&
        (mode != MissionMode.TRAINING || Training.validStage(map, trainingCleared))

internal fun MissionCheckpoint.hasValidDamageSplitAndMedal(): Boolean {
    fun validSplit(health: Map<TowerType, Double>, shield: Map<TowerType, Double>, total: Map<TowerType, Double>): Boolean {
        if ((health.values + shield.values).any { !it.isFinite() || it <= 0.0 }) return false
        return (health.keys + shield.keys).all { type ->
            val recorded = total[type] ?: return@all false
            (health[type] ?: 0.0) + (shield[type] ?: 0.0) <= recorded * (1.0 + 1e-8)
        }
    }
    if (!validSplit(healthWave, shieldWave, damageWave) || !validSplit(healthRun, shieldRun, damageRun)) return false
    val hasMedalData = echoSourceId != null || confluenceTowerId != null || confluenceMedalEarned
    if (hasMedalData && (mode != MissionMode.FRONTLINE || map != BattleMap.CONFLUENCE)) return false
    return (echoSourceId == null || echoSourceId in 1 until nextTowerId && echo.impacts.isNotEmpty()) &&
        (confluenceTowerId == null || wave == 3 && towerMoved && confluenceTowerId == echoSourceId) &&
        (!confluenceMedalEarned || wave >= 4 && towerMoved)
}

internal fun MissionCheckpoint.hasValidReports(): Boolean {
    val count = wave.coerceAtMost(GameSimulation.TOTAL_WAVES)
    if (reports.size != count) return false
    if (reports.withIndex().any { (index, report) ->
            report.wave != wave - count + index + 1 || !report.cleared || report.leaked < 0 || report.echoHits < 0 ||
                report.elite && (mode != MissionMode.CAMPAIGN || report.wave != GameSimulation.ELITE_WAVE)
        }) return false
    val reportedLeaks = reports.sumOf { it.leaked.toLong() }
    return if (wave > count) reportedLeaks <= leaked else reportedLeaks == leaked.toLong()
}

internal fun MissionCheckpoint.hasUndoableBuild(): Boolean {
    val tower = towers.lastOrNull() ?: return false
    return tower.id == nextTowerId - 1L && tower.level == 1 && tower.priority == TargetPriority.FIRST &&
        tower.nextAttackTick == 0L && echo.armedTowerId != tower.id && gold <= Int.MAX_VALUE - tower.type.cost
}

internal data class TowerCheckpoint(
    val id: Long,
    val type: TowerType,
    val x: Double,
    val y: Double,
    val level: Int,
    val priority: TargetPriority,
    val nextAttackTick: Long,
    val cannonSpecialization: CannonSpecialization = CannonSpecialization.STANDARD,
)

internal data class EchoCheckpoint(val armedTowerId: Long?, val impacts: List<RecordedImpact>)
internal data class RecordedImpact(val delay: Long, val damage: Double, val shot: Shot)

/** A single slot, backed by host storage. Blank and unreadable values represent an empty slot. */
class MissionSaves(
    load: () -> String = { "" },
    private val write: (String) -> Unit = {},
) {
    private val read = load

    internal fun load(): MissionCheckpoint? = MissionCheckpointCodec.decode(read())

    internal fun save(checkpoint: MissionCheckpoint) {
        write(MissionCheckpointCodec.encode(checkpoint))
    }

    internal fun clear() {
        write("")
    }
}

private object MissionCheckpointCodec {
    private const val VERSION = 12
    private const val TRAINING_VERSION = 11
    private const val EXPANSION_VERSION = 10
    private const val OPERATION_VERSION = 9
    private const val BASE_VERSION = 8
    private const val MAX_ENCODED_LENGTH = 1_000_000
    private const val MAX_TOWERS = 512
    private const val MAX_IMPACTS = 4096

    fun encode(checkpoint: MissionCheckpoint): String {
        require(checkpoint.towers.size <= MAX_TOWERS && checkpoint.echo.impacts.size <= MAX_IMPACTS)
        require(checkpoint.isValid())
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { data ->
            data.writeCheckpoint(checkpoint)
            val payload = bytes.toByteArray()
            data.writeInt(checksum(payload, payload.size))
        }
        val encoded = Base64.getEncoder().encodeToString(bytes.toByteArray())
        require(encoded.length <= MAX_ENCODED_LENGTH)
        return encoded
    }

    fun decode(value: String): MissionCheckpoint? {
        if (value.isEmpty() || value.length > MAX_ENCODED_LENGTH) return null
        return try {
            val bytes = Base64.getDecoder().decode(value)
            val payloadSize = bytes.size - Int.SIZE_BYTES
            if (payloadSize < Int.SIZE_BYTES || checksum(bytes, payloadSize) != ByteBuffer.wrap(bytes, payloadSize, Int.SIZE_BYTES).int) {
                return null
            }
            DataInputStream(ByteArrayInputStream(bytes, 0, payloadSize)).use { data ->
                val checkpoint = data.readCheckpoint()
                checkpoint.takeIf { data.read() == -1 && it.isValid() }
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun checksum(bytes: ByteArray, length: Int) = CRC32().apply { update(bytes, 0, length) }.value.toInt()

    private fun DataOutputStream.writeCheckpoint(checkpoint: MissionCheckpoint) {
        val version = when {
            checkpoint.healthRun.isNotEmpty() || checkpoint.shieldRun.isNotEmpty() || checkpoint.echoSourceId != null ||
                checkpoint.confluenceTowerId != null || checkpoint.confluenceMedalEarned -> VERSION
            checkpoint.trainingCleared != null -> TRAINING_VERSION
            checkpoint.mode == MissionMode.OPERATION -> OPERATION_VERSION
            checkpoint.mode == MissionMode.EXPANSION -> EXPANSION_VERSION
            else -> BASE_VERSION
        }
        writeInt(version)
        writeUTF(checkpoint.map.name)
        writeUTF(checkpoint.difficulty.name)
        writeBoolean(checkpoint.seed != null)
        checkpoint.seed?.let(::writeInt)
        writeInt(checkpoint.fieldRank)
        writeUTF(checkpoint.tremorModule.name)
        writeBoolean(checkpoint.useUpperRoute)
        writeLong(checkpoint.tick)
        writeInt(checkpoint.wave)
        writeInt(checkpoint.gold)
        writeInt(checkpoint.lives)
        writeInt(checkpoint.kills)
        writeInt(checkpoint.leaked)
        writeLong(checkpoint.nextEnemyId)
        writeLong(checkpoint.nextTowerId)
        writeBoolean(checkpoint.eliteOffered)
        writeInt(checkpoint.towers.size)
        for (tower in checkpoint.towers) writeTower(tower)
        writeLong(checkpoint.echo.armedTowerId ?: 0L)
        writeInt(checkpoint.echo.impacts.size)
        for (impact in checkpoint.echo.impacts) writeImpact(impact)
        writeInt(checkpoint.reports.size)
        for (report in checkpoint.reports) {
            writeInt(report.wave)
            writeInt(report.leaked)
            writeInt(report.echoHits)
            writeBoolean(report.elite)
            writeBoolean(report.cleared)
        }
        writeUTF(checkpoint.mode.name)
        writeUTF(checkpoint.railModule.name)
        ResearchTrack.entries.forEach { writeInt(checkpoint.research.level(it)) }
        writeBoolean(checkpoint.elevatedTerrain)
        writeBoolean(checkpoint.gridPlacement)
        writeBoolean(checkpoint.lastBuildUndoable)
        writeBoolean(checkpoint.towerMoved)
        writeBoolean(checkpoint.echoDelaySpent)
        writeBoolean(checkpoint.echoDelayed)
        writeDamage(checkpoint.damageWave)
        writeDamage(checkpoint.damageRun)
        if (version >= OPERATION_VERSION) {
            writeUTF(checkpoint.operationRoute?.name.orEmpty())
            writeBoolean(checkpoint.operationReserveAvailable)
        }
        if (version >= EXPANSION_VERSION) {
            writeUTF(checkpoint.expansionTiles.joinToString("") { if (it == ExpansionTile.LOOP) "L" else "S" })
        }
        if (version >= TRAINING_VERSION) writeInt(checkpoint.trainingCleared ?: -1)
        if (version >= VERSION) {
            writeDamage(checkpoint.healthWave)
            writeDamage(checkpoint.healthRun)
            writeDamage(checkpoint.shieldWave)
            writeDamage(checkpoint.shieldRun)
            writeLong(checkpoint.echoSourceId ?: 0L)
            writeLong(checkpoint.confluenceTowerId ?: 0L)
            writeBoolean(checkpoint.confluenceMedalEarned)
        }
    }

    private fun DataOutputStream.writeDamage(damage: Map<TowerType, Double>) {
        writeInt(damage.size)
        for ((type, amount) in damage) {
            writeUTF(type.name)
            writeDouble(amount)
        }
    }

    private fun DataInputStream.readDamage(): Map<TowerType, Double> {
        val entries = boundedList(TowerType.entries.size) { TowerType.valueOf(readUTF()) to readDouble() }
        val damage = entries.toMap()
        require(entries.size == damage.size)
        return damage
    }

    private fun DataInputStream.readCheckpoint(): MissionCheckpoint {
        val version = readInt()
        require(version in 1..VERSION)
        val map = BattleMap.valueOf(readUTF())
        val difficulty = Difficulty.valueOf(readUTF())
        val seed = if (readFlag()) readInt() else null
        val fieldRank = readInt()
        val tremorModule = TremorModule.valueOf(readUTF())
        val useUpperRoute = readFlag()
        val tick = readLong()
        val wave = readInt()
        val gold = readInt()
        val lives = readInt()
        val kills = readInt()
        val leaked = readInt()
        val nextEnemyId = readLong()
        val nextTowerId = readLong()
        val eliteOffered = readFlag()
        val towers = boundedList(MAX_TOWERS) { readTower(version) }
        val armedTowerId = readLong().takeUnless { it == 0L }
        val echo = EchoCheckpoint(armedTowerId, boundedList(MAX_IMPACTS) { readImpact(version) })
        val reports = boundedList(GameSimulation.TOTAL_WAVES) {
            WaveReport(readInt(), readInt(), readInt(), readFlag(), readFlag())
        }
        return MissionCheckpoint(
            map, difficulty, seed, fieldRank, tremorModule, useUpperRoute, tick, wave, gold, lives,
            kills, leaked, nextEnemyId, nextTowerId, eliteOffered, towers, echo, reports,
            if (version == 1) MissionMode.CAMPAIGN else MissionMode.valueOf(readUTF()),
            if (version < 3) RailModule.STANDARD else RailModule.valueOf(readUTF()),
            if (version < 4) ResearchLoadout.EMPTY else ResearchLoadout(readInt(), readInt(), readInt(), readInt()),
            version >= 5 && readFlag(),
            version >= 6 && readFlag(),
            version >= 7 && readFlag(),
            version >= 8 && readFlag(),
            version >= 8 && readFlag(),
            version >= 8 && readFlag(),
            if (version >= 8) readDamage() else emptyMap(),
            if (version >= 8) readDamage() else emptyMap(),
            if (version >= 9) readUTF().takeIf { it.isNotEmpty() }?.let(OperationRoute::valueOf) else null,
            version >= 9 && readFlag(),
            if (version >= 10) readExpansionTiles() else emptyList(),
            if (version >= 11) readInt().takeUnless { it == -1 } else null,
            if (version >= 12) readDamage() else emptyMap(),
            if (version >= 12) readDamage() else emptyMap(),
            if (version >= 12) readDamage() else emptyMap(),
            if (version >= 12) readDamage() else emptyMap(),
            if (version >= 12) readLong().takeUnless { it == 0L } else null,
            if (version >= 12) readLong().takeUnless { it == 0L } else null,
            version >= 12 && readFlag(),
        )
    }

    private fun DataOutputStream.writeTower(tower: TowerCheckpoint) {
        writeLong(tower.id)
        writeUTF(tower.type.name)
        writeDouble(tower.x)
        writeDouble(tower.y)
        writeInt(tower.level)
        writeUTF(tower.priority.name)
        writeLong(tower.nextAttackTick)
        writeUTF(tower.cannonSpecialization.name)
    }

    private fun DataInputStream.readTower(version: Int) = TowerCheckpoint(
        readLong(), TowerType.valueOf(readUTF()), readDouble(), readDouble(), readInt(),
        TargetPriority.valueOf(readUTF()), readLong(),
        if (version == 1) CannonSpecialization.STANDARD else CannonSpecialization.valueOf(readUTF()),
    )

    private fun DataOutputStream.writeImpact(impact: RecordedImpact) {
        val shot = impact.shot
        writeLong(impact.delay)
        writeDouble(impact.damage)
        writeDouble(shot.fromX)
        writeDouble(shot.fromY)
        writeDouble(shot.toX)
        writeDouble(shot.toY)
        writeUTF(shot.type.name)
        writeLong(shot.tick)
        writeInt(shot.arcJumps.size)
        for (jump in shot.arcJumps) {
            writeDouble(jump.x)
            writeDouble(jump.y)
        }
        writeDouble(shot.areaRadius)
        writeUTF(shot.tremorModule.name)
        writeUTF(shot.railModule.name)
    }

    private fun DataInputStream.readImpact(version: Int): RecordedImpact {
        val delay = readLong()
        val damage = readDouble()
        val fromX = readDouble()
        val fromY = readDouble()
        val toX = readDouble()
        val toY = readDouble()
        val type = TowerType.valueOf(readUTF())
        val tick = readLong()
        val jumps = boundedList(2) { Waypoint(readDouble(), readDouble()) }
        val radius = readDouble()
        val module = TremorModule.valueOf(readUTF())
        val rail = if (version < 3) RailModule.STANDARD else RailModule.valueOf(readUTF())
        val shot = Shot(fromX, fromY, toX, toY, type, tick, emptyList(), jumps, radius,
            tremorModule = module, railModule = rail)
        return RecordedImpact(delay, damage, shot)
    }

    private fun DataInputStream.readExpansionTiles(): List<ExpansionTile> {
        val tiles = readUTF()
        require(tiles.length < Expansion.WAVES)
        return tiles.map {
            when (it) {
                'L' -> ExpansionTile.LOOP
                'S' -> ExpansionTile.STRAIGHT
                else -> throw IllegalArgumentException("Unknown expansion tile")
            }
        }
    }

    private fun DataInputStream.readFlag(): Boolean {
        val value = readUnsignedByte()
        require(value <= 1)
        return value == 1
    }

    private fun <T> DataInputStream.boundedList(maximum: Int, item: () -> T): List<T> {
        val count = readInt()
        require(count in 0..maximum)
        return List(count) { item() }
    }

    private fun MissionCheckpoint.isValid(): Boolean {
        if (mode == MissionMode.FACTION_REMIX && !gridPlacement) return false
        if (!mode.supports(map, seed) || elevatedTerrain && !mode.supportsElevation || !hasValidWave() || tick !in 0..Long.MAX_VALUE / 2) return false
        if (seed != null && gridPlacement && !elevatedTerrain) return false
        if (!ResearchLoadout.appliesTo(mode, seed) && research != ResearchLoadout.EMPTY) return false
        if (gold < 0 || lives !in 1..difficulty.startingLives || kills < 0 || leaked < 0) return false
        if (fieldRank < 1 || (fieldRank < TremorModule.REQUIRED_RANK && tremorModule != TremorModule.STANDARD)) return false
        if (useUpperRoute && map.alternatePath == null) return false
        if (nextEnemyId !in 1..Long.MAX_VALUE / 2 || nextTowerId !in 1..Long.MAX_VALUE / 2) return false

        if (!hasValidDamageSplitAndMedal() || !hasValidTraining() || !hasValidExpansion() || !hasValidOperation() || !hasValidFrontlineAndDamage() || lastBuildUndoable && !hasUndoableBuild()) return false
        val towerIds = towers.map { it.id }.toSet()
        if (towerIds.size != towers.size || echo.armedTowerId?.let { it !in towerIds } == true) return false
        if (towers.any { tower ->
                tower.id !in 1 until nextTowerId || tower.level !in 1..Tower.MAX_LEVEL ||
                    !Training.unlocked(tower.type, trainingCleared, fieldRank) || !onBoard(tower.x, tower.y, GameSimulation.BUILD_MARGIN) ||
                    tower.nextAttackTick !in 0..tick + railModule.maxAttackInterval(tower.type) ||
                    tower.cannonSpecialization != CannonSpecialization.STANDARD &&
                        (tower.type != TowerType.CANNON || tower.level != Tower.MAX_LEVEL)
            }
        ) return false

        if (!hasValidReports()) return false
        if (echo.impacts.zipWithNext().any { (first, next) -> first.delay > next.delay }) return false
        return echo.impacts.all { impact ->
            val shot = impact.shot
            shot.tick in 0..tick && impact.delay in 0..shot.tick && impact.damage.isFinite() && impact.damage >= 0 &&
                onBoard(shot.fromX, shot.fromY) && onBoard(shot.toX, shot.toY) &&
                shot.arcJumps.all { jump -> onBoard(jump.x, jump.y) } && shot.areaRadius in 0.0..GameSimulation.WORLD_WIDTH
        }
    }

    private fun onBoard(x: Double, y: Double, margin: Double = 0.0) =
        x in margin..GameSimulation.WORLD_WIDTH - margin && y in margin..GameSimulation.WORLD_HEIGHT - margin
}
