package rps.config

import rps.Main
import java.io.File

/**
 * First run setup. Writes the bundled config and copies any other bundled files into
 * the data folder when they are missing. New files go in the BUNDLED list.
 */
class ConfigInit(private val plugin: Main) {

    fun run() {
        plugin.saveDefaultConfig()
        BUNDLED.forEach(::copyIfMissing)
    }

    /** Copies one bundled resource if it is not there yet. Subfolders are fine. */
    private fun copyIfMissing(path: String) {
        val target = File(plugin.dataFolder, path)
        if (target.exists()) return
        if (plugin.getResource(path) == null) {
            plugin.logger.warning("bundled resource '$path' not found in jar")
            return
        }
        plugin.saveResource(path, false)
        plugin.logger.info("created $path")
    }

    companion object {
        /** Bundled files copied on first run, besides the config. */
        private val BUNDLED = listOf("messages.yml")
    }
}
