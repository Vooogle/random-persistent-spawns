package men.seeks.rps

import men.seeks.rps.commands.RPSAdminCommand
import men.seeks.rps.commands.SpawnCommand
import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.data.SpawnDatabase
import men.seeks.rps.listeners.PlayerJoinListener
import men.seeks.rps.listeners.PlayerRespawnListener
import men.seeks.rps.listeners.PlayerSpawnLocationListener
import men.seeks.rps.spawn.SpawnGenerator
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.spawn.SpawnShareManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.plugin.java.JavaPlugin

class RPSPlugin : JavaPlugin() {

    lateinit var configManager: ConfigManager
    lateinit var messageManager: MessageManager
    lateinit var debug: DebugLogger
    lateinit var spawnManager: SpawnManager
    lateinit var shareManager: SpawnShareManager
    lateinit var database: SpawnDatabase
    private lateinit var spawnGenerator: SpawnGenerator

    override fun onEnable() {
        reloadConfig()
        saveDefaultConfig()

        configManager = ConfigManager(this)
        debug = DebugLogger(this, configManager)
        messageManager = MessageManager(this, configManager)

        database = SpawnDatabase(this, debug)
        database.initialize()

        spawnGenerator = SpawnGenerator(this, configManager, debug)
        spawnManager = SpawnManager(this, configManager, messageManager, debug, database, spawnGenerator)
        shareManager = SpawnShareManager(this, spawnManager, spawnGenerator, configManager, messageManager, debug, database)

        server.pluginManager.registerEvents(PlayerSpawnLocationListener(database, debug), this)
        server.pluginManager.registerEvents(PlayerJoinListener(spawnManager, debug), this)
        server.pluginManager.registerEvents(PlayerRespawnListener(spawnManager, spawnGenerator, debug), this)

        val spawnCommand = SpawnCommand(this, spawnManager, shareManager, messageManager, configManager, debug)
        getCommand("spawn")?.setExecutor(spawnCommand)
        getCommand("spawn")?.setTabCompleter(spawnCommand)

        val rpsAdminCommand = RPSAdminCommand(this, spawnManager, messageManager, debug, configManager)
        getCommand("rps")?.setExecutor(rpsAdminCommand)
        getCommand("rps")?.setTabCompleter(rpsAdminCommand)

        debug.logBasic("RPS enabled. Debug=${configManager.isDebugEnabled()} Storage=SQLite")
    }

    override fun onDisable() {
        if (::database.isInitialized) {
            database.close()
        }
        debug.logBasic("RPS disabled.")
    }
}
