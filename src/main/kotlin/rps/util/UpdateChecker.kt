package rps.util

import rps.Main
import rps.util.minimessage.MiniMessage
import com.google.gson.JsonParser
import net.kyori.adventure.text.event.ClickEvent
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
            val running = plugin.pluginMeta.version
            if (!isNewer(latest, running)) {
                Debug.log("up to date: latest=$latest running=$running")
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

    /**
     * True when the published version is actually ahead of what is running. Compares
     * the numeric parts in order, so 2.0.0 beats 1.9.9 and a dev build ahead of the
     * release does not nag. Anything after the numbers, like a beta suffix, is
     * ignored, and unreadable versions fall back to a plain text difference.
     */
    private fun isNewer(remote: String, current: String): Boolean {
        val remoteParts = numbers(remote)
        val currentParts = numbers(current)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return remote != current
        for (i in 0 until maxOf(remoteParts.size, currentParts.size)) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun numbers(version: String): List<Int> =
        Regex("\\d+").findAll(version.substringBefore('-')).map { it.value.toInt() }.toList()

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val url = downloadUrl ?: return
        val player = event.player
        if (!player.hasPermission("rps.update")) return
        // The url carries a colon and slashes, which break a click tag argument, so
        // the click event rides in on a styling tag instead. <url> stays available for
        // anyone who would rather print the address as plain text.
        MiniMessage.message(
            player,
            "update",
            Placeholder.styling("link", ClickEvent.openUrl(url)),
            Placeholder.unparsed("url", url),
        )
    }
}
