package rps.util.placeholders

import rps.Main
import rps.util.minimessage.MiniMessage
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import org.bukkit.OfflinePlayer

/**
 * Registers a PlaceholderAPI expansion that passes requests to the internal
 * placeholders. Does nothing when PlaceholderAPI is missing, so the plugin runs
 * either way.
 */
class PapiHook(private val plugin: Main) {

    fun enable() {
        if (plugin.server.pluginManager.getPlugin("PlaceholderAPI") == null) {
            plugin.logger.info("PlaceholderAPI not found, internal placeholders only")
            return
        }
        Expansion(plugin).register()
        plugin.logger.info("hooked into PlaceholderAPI")
    }

    private class Expansion(private val plugin: Main) : PlaceholderExpansion() {
        override fun getIdentifier(): String =
            MiniMessage.string("papi.identifier")
                ?.takeIf { it.isNotBlank() }
                ?: plugin.pluginMeta.name.lowercase()
        override fun getAuthor(): String = "rps"
        override fun getVersion(): String = plugin.pluginMeta.version
        override fun persist(): Boolean = true

        override fun onRequest(player: OfflinePlayer?, params: String): String? =
            // try the template in messages.yml first, then the code registry
            MiniMessage.papi(params, player) ?: InternalPlaceholders.resolve(params, player)
    }
}
