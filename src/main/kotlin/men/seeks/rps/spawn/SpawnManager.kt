package men.seeks.rps.spawn

import org.bukkit.Location
import org.bukkit.entity.Player
import men.seeks.rps.util.PermissionUtil
import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager

class SpawnManager(
    private val plugin: JavaPlugin,
    private val config: ConfigManager,
    private val messages: MessageManager
) {
    fun getSpawn(player: Player): Location? { /* parse permission node */ }
    fun setSpawn(player: Player, location: Location) { /* attach permission node */ }
    fun resetSpawn(player: Player) { /* generate new spawn */ }
    fun isSpawnSafe(location: Location): Boolean { /* block checks */ }
    fun rerollIfUnsafe(player: Player) { /* reroll logic */ }
}