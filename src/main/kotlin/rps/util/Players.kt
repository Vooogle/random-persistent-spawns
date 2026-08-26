package rps.util

import org.bukkit.Server
import java.util.UUID

/** Turns a player name into a uuid without a blocking web lookup. */
object Players {

    fun uuid(server: Server, name: String): UUID? {
        server.getPlayerExact(name)?.let { return it.uniqueId }
        return server.getOfflinePlayerIfCached(name)?.uniqueId
    }

    fun name(server: Server, uuid: UUID): String =
        server.getPlayer(uuid)?.name ?: server.getOfflinePlayer(uuid).name ?: uuid.toString()
}
