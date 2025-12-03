// src/main/kotlin/men/seeks/rps/config/ConfigManager.kt
package men.seeks.rps.config

import men.seeks.rps.RPSPlugin

class ConfigManager(private val plugin: RPSPlugin) {
    fun isDebugEnabled(): Boolean = plugin.config.getBoolean("debug", false)

    // spawn_area
    fun getSpawnAreaType(): String = plugin.config.getString("spawn_area.type", "world")!!
    fun getSpawnAmount(): Int = plugin.config.getInt("spawn_area.amount", 5000)
    fun getMinY(): Int = plugin.config.getInt("spawn_area.min_y", 64)
    fun getMaxY(): Int = plugin.config.getInt("spawn_area.max_y", 128)

    // --- BIOME RULES ---
    fun getBiomeWhitelist(): Set<String> {
        return plugin.config.getStringList("biomes.whitelist")
            .map { it.lowercase() }
            .toSet()
    }

    fun getBiomeBlacklist(): Set<String> {
        return plugin.config.getStringList("biomes.blacklist")
            .map { it.lowercase() }
            .toSet()
    }
    // -------------------

    // share
    fun isShareEnabled(): Boolean = plugin.config.getBoolean("share.enabled", true)
    fun getShareRadius(): Int = plugin.config.getInt("share.distance_radius", 100)
    fun getShareMax(): Int = plugin.config.getInt("share.max_share_amount", 3)

    /**
     * Gets the minimum allowed time between /spawn accept commands as a String (e.g., "5m").
     */
    fun getAllowedTimeBetweenAcceptsString(): String =
        plugin.config.getString("share.allowed_time_between_accepts", "5m")!!

    // --- KILL CONTROL ---
    /**
     * New config property to control the instant kill feature on spawn change.
     */
    fun getKillOnSpawnChange(): Boolean = plugin.config.getBoolean("kill_on_spawn_change", false)

    // teleport
    fun isTeleportEnabled(): Boolean = plugin.config.getBoolean("teleport.enabled", false)
    fun getTeleportDelay(): Int = plugin.config.getInt("teleport.delay", 5)

    // permissions
    fun getAddPermCommandTemplate(): String = plugin.config.getString("permissions.add_perm_command", "lp user {PLAYER} permission set {PERMISSION} true")!!
    fun getRemovePermCommandTemplate(): String = plugin.config.getString("permissions.remove_perm_command", "lp user {PLAYER} permission unset {PERMISSION}")!!

    // messages
    fun getMessage(key: String): String? = plugin.config.getString("messages.$key")

    /**
     * Gets the raw MiniMessage string for the clickable accept button component.
     */
    fun getAcceptButtonTemplate(): String = plugin.config.getString("messages.accept_button")
        ?: "<click:run_command:'/spawn accept {sharer}'><hover:show_text:'<green>Click to accept'</hover><green>[Accept]</green></click>"

    // --- SPAWN RESET ---
    /**
     * Gets the minimum allowed time between /spawn resets as a String (e.g., "1h").
     */
    fun getAllowedTimeBetweenResetsString(): String =
        plugin.config.getString("spawn_reset.allowed_time_between", "1h")!!
    // -------------------
}