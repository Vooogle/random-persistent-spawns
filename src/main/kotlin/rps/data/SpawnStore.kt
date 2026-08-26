package rps.data

import org.bukkit.Bukkit
import org.bukkit.Location
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A saved spawn point. The world is stored by name so it survives restarts. */
data class SpawnRecord(
    val world: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
) {
    /** Turns it into a live location, or null when the world is not loaded. */
    fun toLocation(): Location? {
        val w = Bukkit.getWorld(world) ?: return null
        return Location(w, x, y, z, yaw, pitch)
    }

    companion object {
        fun of(loc: Location): SpawnRecord =
            SpawnRecord(loc.world.name, loc.x, loc.y, loc.z, loc.yaw, loc.pitch)
    }
}

/**
 * Cache of per player spawns and reroll cooldowns on top of the database. Filled at
 * enable so the login gate can read a spawn without touching disk.
 */
class SpawnStore(private val db: Database) {

    private val cache = ConcurrentHashMap<UUID, SpawnRecord>()

    fun loadAll() {
        cache.clear()
        db.query(
            "SELECT uuid, world, x, y, z, yaw, pitch FROM spawns",
            mapper = { rs ->
                UUID.fromString(rs.getString("uuid")) to SpawnRecord(
                    rs.getString("world"),
                    rs.getDouble("x"), rs.getDouble("y"), rs.getDouble("z"),
                    rs.getFloat("yaw"), rs.getFloat("pitch"),
                )
            },
        ).forEach { (uuid, rec) -> cache[uuid] = rec }
    }

    fun get(uuid: UUID): SpawnRecord? = cache[uuid]

    fun has(uuid: UUID): Boolean = cache.containsKey(uuid)

    /** Saves the spawn to the cache and to disk. Safe from any thread. */
    fun set(uuid: UUID, record: SpawnRecord) {
        cache[uuid] = record
        db.exec(
            """INSERT INTO spawns (uuid, world, x, y, z, yaw, pitch)
               VALUES (?,?,?,?,?,?,?)
               ON CONFLICT(uuid) DO UPDATE SET
                 world=excluded.world, x=excluded.x, y=excluded.y,
                 z=excluded.z, yaw=excluded.yaw, pitch=excluded.pitch""",
            uuid.toString(), record.world, record.x, record.y, record.z, record.yaw, record.pitch,
        )
    }

    // reroll cooldown

    /** Time of the last reroll in millis, or 0 when they never have. */
    fun lastReroll(uuid: UUID): Long =
        db.first("SELECT last_reroll FROM reroll_cooldown WHERE uuid=?", uuid.toString()) { it.getLong(1) } ?: 0L

    fun markReroll(uuid: UUID, now: Long = System.currentTimeMillis()) {
        db.exec(
            """INSERT INTO reroll_cooldown (uuid, last_reroll) VALUES (?,?)
               ON CONFLICT(uuid) DO UPDATE SET last_reroll=excluded.last_reroll""",
            uuid.toString(), now,
        )
    }

    fun clearRerollCooldown(uuid: UUID) =
        db.exec("DELETE FROM reroll_cooldown WHERE uuid=?", uuid.toString())
}
