package men.seeks.rps.spawn

import org.bukkit.entity.Player

class SpawnShareManager {
    fun requestShare(from: Player, to: Player) { /* store pending */ }
    fun acceptShare(to: Player, from: Player) { /* assign near spawn */ }
    fun canShare(player: Player): Boolean { /* check permission */ }
}