package men.seeks.rps.data

import men.seeks.rps.util.DebugLogger
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

class SpawnDatabase(
    private val plugin: JavaPlugin,
    private val debug: DebugLogger
) {
    private lateinit var connection: Connection

    fun initialize() {
        val dbFile = File(plugin.dataFolder, "spawns.db")
        plugin.dataFolder.mkdirs()
        connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        connection.createStatement().use { stmt ->
            stmt.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS spawns (
                    uuid TEXT PRIMARY KEY,
                    world TEXT NOT NULL,
                    x DOUBLE NOT NULL,
                    y DOUBLE NOT NULL,
                    z DOUBLE NOT NULL
                )
                """.trimIndent()
            )
            stmt.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS share_counts (
                    uuid TEXT PRIMARY KEY,
                    count INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
        }
        debug.logBasic("SQLite database initialized at ${dbFile.absolutePath}")
    }

    fun close() {
        if (::connection.isInitialized && !connection.isClosed) {
            connection.close()
        }
    }

    fun getSpawn(uuid: UUID): Location? {
        connection.prepareStatement("SELECT world, x, y, z FROM spawns WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            val rs = ps.executeQuery()
            if (!rs.next()) return null
            val worldName = rs.getString("world")
            val world = Bukkit.getWorld(worldName) ?: run {
                debug.logDebug("World '$worldName' not found for player $uuid")
                return null
            }
            return Location(world, rs.getDouble("x"), rs.getDouble("y"), rs.getDouble("z"))
        }
    }

    fun setSpawn(uuid: UUID, location: Location) {
        connection.prepareStatement(
            "INSERT OR REPLACE INTO spawns (uuid, world, x, y, z) VALUES (?, ?, ?, ?, ?)"
        ).use { ps ->
            ps.setString(1, uuid.toString())
            ps.setString(2, location.world.name)
            ps.setDouble(3, location.x)
            ps.setDouble(4, location.y)
            ps.setDouble(5, location.z)
            ps.executeUpdate()
        }
    }

    fun removeSpawn(uuid: UUID) {
        connection.prepareStatement("DELETE FROM spawns WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.executeUpdate()
        }
    }

    fun getShareCount(uuid: UUID): Int {
        connection.prepareStatement("SELECT count FROM share_counts WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            val rs = ps.executeQuery()
            return if (rs.next()) rs.getInt("count") else 0
        }
    }

    fun incrementShareCount(uuid: UUID) {
        val current = getShareCount(uuid)
        connection.prepareStatement(
            "INSERT OR REPLACE INTO share_counts (uuid, count) VALUES (?, ?)"
        ).use { ps ->
            ps.setString(1, uuid.toString())
            ps.setInt(2, current + 1)
            ps.executeUpdate()
        }
    }

    fun resetShareCount(uuid: UUID) {
        connection.prepareStatement("DELETE FROM share_counts WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.executeUpdate()
        }
    }
}
