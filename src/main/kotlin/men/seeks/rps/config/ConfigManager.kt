package men.seeks.rps.config

import men.seeks.rps.RPSPlugin

class ConfigManager(private val plugin: RPSPlugin) {
    fun isDebugEnabled(): Boolean = plugin.config.getBoolean("debug", false)

    fun getSpawnAreaType(): String = plugin.config.getString("spawn_area.type", "world")!!
    fun getSpawnAmount(): Int = plugin.config.getInt("spawn_area.amount", 5000)
    fun getMinY(): Int = plugin.config.getInt("spawn_area.min_y", 64)
    fun getMaxY(): Int = plugin.config.getInt("spawn_area.max_y", 128)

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

    fun isShareEnabled(): Boolean = plugin.config.getBoolean("share.enabled", true)
    fun getShareRadius(): Int = plugin.config.getInt("share.distance_radius", 100)
    fun getShareMax(): Int = plugin.config.getInt("share.max_share_amount", 3)

    fun getAllowedTimeBetweenAcceptsString(): String =
        plugin.config.getString("share.allowed_time_between_accepts", "5m")!!

    fun getKillOnSpawnChange(): Boolean = plugin.config.getBoolean("kill_on_spawn_change", false)

    fun isTeleportEnabled(): Boolean = plugin.config.getBoolean("teleport.enabled", false)
    fun getTeleportDelay(): Int = plugin.config.getInt("teleport.delay", 5)

    fun getMessage(key: String): String? = plugin.config.getString("messages.$key")

    fun getAcceptButtonTemplate(): String = plugin.config.getString("messages.accept_button")
        ?: "<click:run_command:'/spawn accept {sharer}'><hover:show_text:'<green>Click to accept'</hover><green>[Accept]</green></click>"

    fun getAllowedTimeBetweenResetsString(): String =
        plugin.config.getString("spawn_reset.allowed_time_between", "1h")!!
}
