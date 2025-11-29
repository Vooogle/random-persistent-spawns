package men.seeks.rps.config

import men.seeks.rps.RPSPlugin

class ConfigManager(private val plugin: RPSPlugin) {
    fun isDebugEnabled(): Boolean = plugin.config.getBoolean("debug")
    fun getSpawnAreaType(): String = plugin.config.getString("spawn_area.type", "world")!!
    fun getSpawnAmount(): Int = plugin.config.getInt("spawn_area.amount")
    fun getMinY(): Int = plugin.config.getInt("spawn_area.min_y")
    fun getMaxY(): Int = plugin.config.getInt("spawn_area.max_y")
    fun getShareRadius(): Int = plugin.config.getInt("share.distance_radius")
    fun getTeleportDelay(): Int = plugin.config.getInt("teleport.delay")
}