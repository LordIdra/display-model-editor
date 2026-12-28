package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.java.JavaPlugin

/** Cycles tool options on sneak-right-click in empty air. */
object AirCycleHandler : Listener {
    fun initialize(plugin: JavaPlugin) {
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onInteract(event: PlayerInteractEvent) {
        if (event.hand != EquipmentSlot.HAND || !event.action.isRightClick) return
        val player = event.player
        if (!player.isSneaking || event.clickedBlock != null) return
        if (DisplayRaycast.raycast(player)?.display != null) return

        val tool = RebarItem.fromStack(player.inventory.itemInMainHand) ?: return
        when (tool) {
            is CreateDisplayTool -> {
                deny(event)
                tool.cycleDisplayType(1, player)
            }
            is TranslateTool -> cycleMode(event, tool::toggleMode, tool::currentMode)
            is RotateTool -> cycleMode(event, tool::toggleMode, tool::currentMode)
            is ScaleTool -> cycleMode(event, tool::toggleMode, tool::currentMode)
        }
    }

    private fun cycleMode(
        event: PlayerInteractEvent,
        toggle: () -> Unit,
        currentMode: () -> TranslationMode
    ) {
        deny(event)
        toggle()
        event.player.sendModeActionBar(currentMode())
    }

    private fun deny(event: PlayerInteractEvent) {
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
    }
}
