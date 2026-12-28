package io.github.lordidra.displaymodeleditor

import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.util.UUID

class GridManager(private val plugin: JavaPlugin) : Listener {

    data class Settings(val enabled: Boolean, val size: Float)

    private val settingsByPlayer = mutableMapOf<UUID, Settings>()
    private val store = GridSettingsStore(File(plugin.dataFolder, "grid.properties"))

    init {
        store.sizes().forEach { (playerId, size) ->
            if (size.isFinite() && size > 0.0f) settingsByPlayer[playerId] = Settings(enabled = false, size = size)
        }
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    fun settings(player: Player): Settings =
        settingsByPlayer.getOrPut(player.uniqueId) {
            Settings(enabled = false, size = store.size(player.uniqueId)?.takeIf { it.isFinite() && it > 0.0f } ?: DEFAULT_SIZE)
        }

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
        require(size.isFinite() && size > 0.0f) { "Grid size must be positive and finite" }
        settingsByPlayer[player.uniqueId] = settings(player).copy(size = size)
        store.setSize(player.uniqueId, size)
    }

    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin == plugin) {
            store.save()
            settingsByPlayer.clear()
        }
    }

    companion object {
        val SIZES: List<Float> = listOf(0.01f, 0.05f, 0.1f, 0.5f, 1.0f)
        const val DEFAULT_SIZE: Float = 0.1f
    }
}
