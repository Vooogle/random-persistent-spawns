// src/main/kotlin/men/seeks/rps/RPSPlugin.kt
package men.seeks.rps

import men.seeks.rps.commands.RPSAdminCommand
import men.seeks.rps.commands.SpawnCommand
import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.listeners.PlayerJoinListener
import men.seeks.rps.listeners.PlayerRespawnListener
import men.seeks.rps.spawn.SpawnGenerator
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.spawn.SpawnShareManager
import men.seeks.rps.util.DebugLogger
import men.seeks.rps.util.PermissionUtil
import org.bukkit.plugin.java.JavaPlugin

class RPSPlugin : JavaPlugin() {

    lateinit var configManager: ConfigManager
    lateinit var messageManager: MessageManager
    lateinit var debug: DebugLogger
    lateinit var spawnManager: SpawnManager
    lateinit var shareManager: SpawnShareManager
    lateinit var permissionUtil: PermissionUtil
    private lateinit var spawnGenerator: SpawnGenerator // New: Generator instance

    override fun onEnable() {
        // 1. Config Loading
        reloadConfig()
        saveDefaultConfig()

        // 2. Initialize Core Utilities
        configManager = ConfigManager(this)

        // DEBUGGER MUST BE INITIALIZED AFTER CONFIGMANAGER TO READ 'debug' SETTING
        // Assuming DebugLogger takes the plugin and the ConfigManager
        debug = DebugLogger(this, configManager)

        messageManager = MessageManager(this, configManager)

        // 3. Initialize Permission Utility
        permissionUtil = PermissionUtil(this, configManager, debug)

        // 4. Initialize Core Managers (Needed for SpawnManager)
        spawnGenerator = SpawnGenerator(configManager, debug)

        // SpawnManager now correctly receives the SpawnGenerator instance
        spawnManager = SpawnManager(this, configManager, messageManager, debug, permissionUtil, spawnGenerator)
        shareManager = SpawnShareManager(spawnManager, configManager, messageManager, debug, permissionUtil)

        // 5. Register Listeners
        server.pluginManager.registerEvents(PlayerJoinListener(spawnManager, debug), this)
        server.pluginManager.registerEvents(PlayerRespawnListener(spawnManager, debug), this)

        // 6. Initialize and register commands
        val spawnCommand = SpawnCommand(this, spawnManager, shareManager, messageManager, configManager, debug, permissionUtil)
        getCommand("spawn")?.setExecutor(spawnCommand)
        getCommand("spawn")?.setTabCompleter(spawnCommand)

        val rpsAdminCommand = RPSAdminCommand(this, spawnManager, messageManager, debug, configManager)
        getCommand("rps")?.setExecutor(rpsAdminCommand)
        getCommand("rps")?.setTabCompleter(rpsAdminCommand)

        // 7. Permission Backend Check
        val hasPermBackend =
            server.pluginManager.getPlugin("LuckPerms") != null ||
                    server.pluginManager.getPlugin("PermissionsEx") != null ||
                    server.pluginManager.getPlugin("bPermissions") != null

        debug.logBasic("RPS enabled. Debug=${configManager.isDebugEnabled()} PermBackend=${hasPermBackend}")
        if (!hasPermBackend) {
            debug.logBasic("WARNING: No permission backend detected. Persistent permission commands will fail.")
        } else {
            debug.logBasic("Using configured command templates for persistent permission management.")
        }
    }

    override fun onDisable() {
        debug.logBasic("RPS disabled.")
    }
}