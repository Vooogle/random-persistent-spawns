package rps.util

import rps.Main

/**
 * Thin wrapper over the region schedulers so the plugin runs on Paper and on Folia.
 * These calls exist on Paper too, unlike the old scheduler, which throws on Folia.
 */
object Scheduler {

    private lateinit var plugin: Main

    fun init(plugin: Main) {
        this.plugin = plugin
    }

    /** Runs off the main threads, for disk, http and database work. */
    fun async(task: () -> Unit) =
        plugin.server.asyncScheduler.runNow(plugin) { task() }

    /** Runs on the global region next tick, for world and console work. */
    fun global(task: () -> Unit) =
        plugin.server.globalRegionScheduler.run(plugin) { task() }

    /** Runs on the global region after a tick delay. */
    fun globalDelayed(delayTicks: Long, task: () -> Unit) =
        plugin.server.globalRegionScheduler.runDelayed(plugin, { task() }, delayTicks)
}
