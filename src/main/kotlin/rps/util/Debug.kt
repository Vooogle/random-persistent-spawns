package rps.util

import rps.Main

/** Debug logger, switched on by the debug flag in the config. */
object Debug {

    private lateinit var plugin: Main

    var enabled = false
        private set

    fun init(plugin: Main) {
        this.plugin = plugin
        reload()
    }

    /** Re-reads the debug flag. Call after a config reload. */
    fun reload() {
        enabled = plugin.config.getBoolean("debug", false)
    }

    fun log(message: String) {
        if (enabled) plugin.logger.info("[DEBUG] $message")
    }
}
