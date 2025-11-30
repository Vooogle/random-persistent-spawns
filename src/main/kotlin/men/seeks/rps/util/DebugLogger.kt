// src/main/kotlin/men/seeks/rps/util/DebugLogger.kt
package men.seeks.rps.util

import men.seeks.rps.RPSPlugin
import men.seeks.rps.config.ConfigManager

class DebugLogger(val plugin: RPSPlugin, configManager: ConfigManager) {
    fun logBasic(message: String) {
        plugin.logger.info(message)
    }

    fun logDebug(message: String) {
        if (plugin.config.getBoolean("debug")) {
            plugin.logger.info("[DEBUG] $message")
        }
    }
}