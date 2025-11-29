package men.seeks.rps.util

import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

object PermissionUtil {
    fun setPermission(player: Player, plugin: JavaPlugin, node: String, value: Boolean) {
        val attachment = player.addAttachment(plugin)
        attachment.setPermission(node, value)
    }

    fun removePermission(player: Player, node: String) {
        player.isPermissionSet(node)
        // Bukkit doesn’t persist removal; rely on backend plugin
    }

    fun hasPermission(player: Player, node: String): Boolean {
        return player.hasPermission(node)
    }
}