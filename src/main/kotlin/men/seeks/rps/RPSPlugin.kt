package men.seeks.rps

import org.bukkit.plugin.java.JavaPlugin

class RPSPlugin : JavaPlugin() {
    lateinit var spawnManager: SpawnManager
    lateinit var configManager: ConfigManager
    lateinit var messageManager: MessageManager

    override fun onEnable() {
        saveDefaultConfig()
        configManager = ConfigManager(this)
        messageManager = MessageManager(this)
        spawnManager = SpawnManager(this, configManager, messageManager)

        // Register listeners
        server.pluginManager.registerEvents(PlayerJoinListener(spawnManager), this)
        server.pluginManager.registerEvents(PlayerRespawnListener(spawnManager), this)

        // Register commands
        getCommand("spawn")?.setExecutor(SpawnCommand(spawnManager, messageManager, configManager))
        getCommand("rps")?.setExecutor(RPSAdminCommand(spawnManager, messageManager))
    }

    override fun onDisable() {
        // Cleanup if needed
    }
}