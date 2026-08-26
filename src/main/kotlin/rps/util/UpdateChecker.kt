package rps.util

import rps.Main
import rps.util.minimessage.MiniMessage
import com.google.gson.JsonParser
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Checks Modrinth for a newer release. The send-update-request option turns it on and
 * off, and plugin-modrinth is the project id, which disables the check while blank.
 *
 * The request runs async. When an update is found it logs once and tells players with
 * the update permission as they join.
 */
class UpdateChecker(private val plugin: Main) : Listener {

    @Volatile
    private var downloadUrl: String? = null

    fun start() {
        if (!plugin.config.getBoolean("send-update-request", true)) {
            Debug.log("update check disabled in config")
            return
        }
        val projectId = plugin.config.getString("plugin-modrinth")?.takeIf { it.isNotBlank() }
        if (projectId == null) {
            Debug.log("no plugin-modrinth id set; skipping update check")
            return
        }
        Scheduler.async { check(projectId) }
    }

    private fun check(projectId: String) {
        try {
            val client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build()
            val request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.modrinth.com/v2/project/$projectId/version"))
                .header("User-Agent", "${plugin.pluginMeta.name}/${plugin.pluginMeta.version}")
                .GET()
                .build()

            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                Debug.log("Modrinth returned HTTP ${response.statusCode()}")
                return
            }

            val versions = JsonParser.parseString(response.body()).asJsonArray
            if (versions.isEmpty) return

            val latest = versions[0].asJsonObject.get("version_number").asString
            if (latest == plugin.pluginMeta.version) {
                Debug.log("up to date ($latest)")
                return
            }

            downloadUrl = "https://modrinth.com/plugin/$projectId/version/$latest"
            Scheduler.global {
                plugin.logger.info("update available: $latest (running ${plugin.pluginMeta.version})")
                plugin.server.pluginManager.registerEvents(this, plugin)
            }
        } catch (e: Exception) {
            Debug.log("update check failed: ${e.message}")
        }
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val url = downloadUrl ?: return
        val player = event.player
        if (!player.hasPermission("rps.update")) return
        MiniMessage.message(player, "update", Placeholder.unparsed("url", url))
    }
}
