package men.seeks.rps.util

import men.seeks.rps.RPSPlugin

class DebugLogger(private val plugin: RPSPlugin) {
    fun logBasic(message: String) {
        plugin.logger.info(message)
    }
    fun logDebug(message: String) {
        if (plugin.config.getBoolean("debug")) {
            plugin.logger.info("[DEBUG] $message")
        }
    }
}