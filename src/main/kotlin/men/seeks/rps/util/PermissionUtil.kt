// src/main/kotlin/men/seeks/rps/util/PermissionUtil.kt
package men.seeks.rps.util

import men.seeks.rps.config.ConfigManager
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.permissions.PermissionAttachmentInfo
import org.bukkit.plugin.java.JavaPlugin

/**
 * Utility class responsible for executing permission commands (e.g., LuckPerms)
 * via the console for persistent data storage.
 * * This replaces the older singleton 'object' approach.
 */
class PermissionUtil(
    private val plugin: JavaPlugin,
    private val config: ConfigManager, // Inject ConfigManager to get command templates
    private val debug: DebugLogger // Inject DebugLogger for detailed logging
) {
    // Command templates are now safely loaded during instantiation
    private val addCommandTemplate: String = config.getAddPermCommandTemplate()
    private val removeCommandTemplate: String = config.getRemovePermCommandTemplate()

    /**
     * Executes the command stored in the config to persistently add or remove a permission.
     * MUST be dispatched on the Main Thread.
     */
    fun setPermission(player: Player, node: String, value: Boolean): Boolean {
        val template = if (value) addCommandTemplate else removeCommandTemplate

        if (template.isEmpty()) {
            plugin.logger.severe("Permission command template is missing! Cannot set permission for ${player.name}.")
            return false
        }

        // 1. Fill in the placeholders
        val finalCommand = template
            .replace("{PLAYER}", player.name)
            .replace("{PERMISSION}", node)

        // --- DEBUG LOGGING ---
        debug.logDebug("Dispatching permission command: /$finalCommand")
        // -------------------------

        // 2. Dispatch the command from the Console on the main thread.
        Bukkit.getScheduler().runTask(plugin, Runnable {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCommand)
        })

        // NOTE: We assume success here because dispatchCommand launches the console command.
        return true
    }

    fun removePermission(player: Player, node: String): Boolean {
        return setPermission(player, node, false)
    }

    /**
     * We still rely on the Bukkit/LP integrated check for checking permissions.
     */
    fun hasPermission(player: Player, node: String): Boolean {
        return player.hasPermission(node)
    }

    /**
     * Gets all permissions the player currently inherits or directly holds.
     * This is required for filtering complex permissions like share limits.
     * (e.g., used by SpawnShareManager.kt's extractSharePerm)
     * * NOTE: This method is safe to call from any thread, but the contents reflect the
     * permissions as last calculated on the main thread.
     * * @return A mutable set of PermissionAttachmentInfo.
     */
    fun getPlayerEffectivePermissions(player: Player): MutableSet<PermissionAttachmentInfo> {
        // We use the Bukkit API method directly.
        return player.effectivePermissions
    }
}