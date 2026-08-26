package rps

import rps.commands.CommandManager
import rps.commands.SpawnRootCommand
import rps.config.ConfigInit
import rps.config.ConfigUpdate
import rps.data.Database
import rps.data.SpawnStore
import rps.spawn.InviteManager
import rps.spawn.JoinListener
import rps.spawn.RespawnListener
import rps.spawn.SpawnGuard
import rps.spawn.SpawnService
import rps.spawn.TeleportManager
import rps.util.Debug
import rps.util.Scheduler
import rps.util.UpdateChecker
import rps.util.minimessage.MiniMessage
import rps.util.placeholders.InternalPlaceholders
import rps.util.placeholders.PapiHook
import org.bukkit.plugin.java.JavaPlugin

class Main : JavaPlugin() {

    lateinit var commandManager: CommandManager
        private set
    lateinit var database: Database
        private set
    lateinit var spawnStore: SpawnStore
        private set
    lateinit var spawnService: SpawnService
        private set
    lateinit var spawnGuard: SpawnGuard
        private set
    lateinit var inviteManager: InviteManager
        private set
    lateinit var teleportManager: TeleportManager
        private set
    lateinit var respawnListener: RespawnListener
        private set

    init {
        instance = this
    }

    override fun onEnable() {
        // scheduler wrapper, has to come first because everything else schedules
        Scheduler.init(this)

        // write defaults, copy bundled files, add any new keys
        ConfigInit(this).run()
        ConfigUpdate(this).run()

        // debug logger, reads the debug flag
        Debug.init(this)

        // load messages and set up MiniMessage
        MiniMessage.init(this)

        // internal placeholders, usable as tags in messages
        registerPlaceholders()

        // storage and spawn services
        database = Database(this)
        database.open()
        spawnStore = SpawnStore(database)
        spawnStore.loadAll()
        spawnService = SpawnService(this, spawnStore)
        spawnGuard = SpawnGuard(this, spawnService)
        inviteManager = InviteManager(this, database)
        teleportManager = TeleportManager(this, spawnService)

        // listeners for the login gate, death respawn and teleport warmup
        respawnListener = RespawnListener(this, spawnService)
        server.pluginManager.registerEvents(JoinListener(this, spawnService), this)
        server.pluginManager.registerEvents(respawnListener, this)
        server.pluginManager.registerEvents(teleportManager, this)

        // commands
        commandManager = CommandManager(this)
        commandManager.register()
        getCommand("spawn")?.let {
            val spawnCmd = SpawnRootCommand(this)
            it.setExecutor(spawnCmd)
            it.tabCompleter = spawnCmd
        }

        // PlaceholderAPI bridge, optional
        PapiHook(this).enable()

        // Modrinth update check, runs async
        UpdateChecker(this).start()

        logger.info("enabled")
    }

    override fun onDisable() {
        if (::database.isInitialized) database.close()
        logger.info("disabled")
    }

    private fun registerPlaceholders() {
        InternalPlaceholders.register("version") { pluginMeta.version }
        InternalPlaceholders.register("plugin") { pluginMeta.name }
        InternalPlaceholders.register("plugin_version") { pluginMeta.version }
        InternalPlaceholders.register("plugin_name") { pluginMeta.name }
    }

    companion object {
        lateinit var instance: Main
            private set
    }
}
