package io.github.lordidra.displaymodeleditor

import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

class TemporaryDisplayManager(private val plugin: JavaPlugin) : Listener {

    private val displaysByPlayer = mutableMapOf<UUID, MutableSet<Display>>()

    init {
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    fun spawn(player: Player, location: Location, itemStack: ItemStack): ItemDisplay {
        val world = requireNotNull(location.world) { "Location must have a world" }
        val display = world.spawn(location, ItemDisplay::class.java)
        display.setItemStack(itemStack)
        return track(player, display)
    }

    fun <T : Display> track(player: Player, display: T): T {
        display.setPersistent(false)
        display.addScoreboardTag(TEMPORARY_TAG)
        displaysByPlayer.computeIfAbsent(player.uniqueId) { mutableSetOf() }.add(display)
        return display
    }

    fun remove(player: Player, display: Display) {
        display.remove()
        val displays = displaysByPlayer[player.uniqueId] ?: return
        displays.remove(display)
        if (displays.isEmpty()) displaysByPlayer.remove(player.uniqueId)
    }

    fun remove(player: Player) {
        displaysByPlayer.remove(player.uniqueId)?.forEach { it.remove() }
    }

    fun removeAll() {
        displaysByPlayer.values.forEach { displays -> displays.forEach { it.remove() } }
        displaysByPlayer.clear()
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        remove(event.player)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        remove(event.player)
    }

    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin == plugin) {
            removeAll()
        }
    }

    companion object {
        const val TEMPORARY_TAG = "display-model-editor:temporary"
    }
}
