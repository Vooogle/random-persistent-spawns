package rps.config

import rps.Main
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File
import java.io.InputStreamReader

/**
 * Adds new default keys to the files on disk without touching values the user has
 * already set. Runs for every file in MANAGED on enable and on reload. Nested keys
 * are covered too.
 */
class ConfigUpdate(private val plugin: Main) {

    fun run() {
        MANAGED.forEach(::update)
    }

    private fun update(name: String) {
        val file = File(plugin.dataFolder, name)
        if (!file.exists()) return

        val resource = plugin.getResource(name) ?: return
        val defaults = InputStreamReader(resource, Charsets.UTF_8).use {
            YamlConfiguration.loadConfiguration(it)
        }
        val current = YamlConfiguration.loadConfiguration(file)

        var changed = false
        for (key in defaults.getKeys(true)) {
            if (!current.contains(key)) {
                current.set(key, defaults.get(key))
                changed = true
            }
        }

        if (changed) {
            current.save(file)
            plugin.logger.info("patched new defaults into $name")
        }
    }

    companion object {
        /** Files kept in sync with bundled defaults. */
        private val MANAGED = listOf("config.yml", "messages.yml")
    }
}
