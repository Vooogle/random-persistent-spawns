package rps.data

import rps.Main
import org.sqlite.SQLiteDataSource
import java.sql.Connection
import java.sql.ResultSet
import java.io.File

/**
 * Owns the single SQLite connection and the schema. Every call is serialized on one
 * lock, so the login thread and the async scheduler can both use it.
 *
 * The sqlite driver is shaded but not relocated, because its native library exports
 * fixed JNI symbols. That is why the data source type is used directly here.
 */
class Database(private val plugin: Main) {

    private val lock = Any()
    private lateinit var connection: Connection

    fun open() {
        val file = File(plugin.dataFolder, "data.db")
        file.parentFile.mkdirs()
        val ds = SQLiteDataSource().apply { url = "jdbc:sqlite:${file.absolutePath}" }
        connection = ds.connection
        // journal_mode returns a row, so it needs execute rather than executeUpdate
        connection.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA foreign_keys=ON")
        }
        createTables()
    }

    fun close() {
        if (::connection.isInitialized && !connection.isClosed) {
            synchronized(lock) { connection.close() }
        }
    }

    private fun createTables() {
        exec(
            """CREATE TABLE IF NOT EXISTS spawns (
                   uuid TEXT PRIMARY KEY, world TEXT NOT NULL,
                   x REAL, y REAL, z REAL, yaw REAL, pitch REAL
               )""",
        )
        exec(
            """CREATE TABLE IF NOT EXISTS invites (
                   sender TEXT NOT NULL, receiver TEXT NOT NULL, created_at INTEGER,
                   PRIMARY KEY (sender, receiver)
               )""",
        )
        exec("CREATE TABLE IF NOT EXISTS invite_cooldown (uuid TEXT PRIMARY KEY, last_sent INTEGER)")
        exec("CREATE TABLE IF NOT EXISTS invite_usage (uuid TEXT PRIMARY KEY, used INTEGER, window_start INTEGER)")
        exec("CREATE TABLE IF NOT EXISTS reroll_cooldown (uuid TEXT PRIMARY KEY, last_reroll INTEGER)")
    }

    /** Runs a statement that returns no rows. */
    fun exec(sql: String, vararg params: Any?) = synchronized(lock) {
        connection.prepareStatement(sql).use { st ->
            params.forEachIndexed { i, p -> st.setObject(i + 1, p) }
            st.executeUpdate()
        }
    }

    /** Runs a query and maps every row. */
    fun <T> query(sql: String, vararg params: Any?, mapper: (ResultSet) -> T): List<T> = synchronized(lock) {
        connection.prepareStatement(sql).use { st ->
            params.forEachIndexed { i, p -> st.setObject(i + 1, p) }
            st.executeQuery().use { rs ->
                val out = ArrayList<T>()
                while (rs.next()) out += mapper(rs)
                out
            }
        }
    }

    /** First row, or null when there are none. */
    fun <T> first(sql: String, vararg params: Any?, mapper: (ResultSet) -> T): T? =
        query(sql, *params, mapper = mapper).firstOrNull()
}
