package io.github.lordidra.displaymodeleditor

import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

class GridManager(private val plugin: JavaPlugin) : Listener {

    data class Settings(val enabled: Boolean, val size: Float)

    private val settingsByPlayer = mutableMapOf<UUID, Settings>()

    init {
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    fun settings(player: Player): Settings =
        settingsByPlayer[player.uniqueId] ?: Settings(enabled = false, size = DEFAULT_SIZE)

    fun isEnabled(player: Player): Boolean = settings(player).enabled

    fun size(player: Player): Float = settings(player).size

    /** Returns the new enabled state. */
    fun toggle(player: Player): Boolean {
        val current = settings(player)
        val enabled = !current.enabled
        settingsByPlayer[player.uniqueId] = current.copy(enabled = enabled)
        return enabled
    }

    fun setEnabled(player: Player, enabled: Boolean) {
        settingsByPlayer[player.uniqueId] = settings(player).copy(enabled = enabled)
    }

    fun setSize(player: Player, size: Float) {
        require(size in SIZES) { "Unsupported grid size: $size" }
        settingsByPlayer[player.uniqueId] = settings(player).copy(size = size)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        settingsByPlayer.remove(event.player.uniqueId)
    }

    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin == plugin) settingsByPlayer.clear()
    }

    companion object {
        val SIZES: List<Float> = listOf(0.01f, 0.05f, 0.1f, 0.5f, 1.0f)
        const val DEFAULT_SIZE: Float = 0.1f
    }
}
