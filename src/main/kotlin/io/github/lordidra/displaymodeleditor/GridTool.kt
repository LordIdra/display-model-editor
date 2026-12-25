package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.interfaces.InteractRebarItemHandler
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

class GridTool(stack: ItemStack) : RebarItem(stack), InteractRebarItemHandler {
    override fun onInteract(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || event.hand != EquipmentSlot.HAND) return
        val leftClick = event.action.isLeftClick
        if (!leftClick && !event.action.isRightClick) return
        if (!leftClick && !event.player.isSneaking && event.isCreatorBlockInteraction()) return
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)

        if (leftClick) {
            val enabled = DisplayModelEditor.gridManager.toggle(event.player)
            event.player.sendHumanizedActionBar(if (enabled) "GRID_ENABLED" else "GRID_DISABLED")
        } else {
            GridSizeMenu().open(event.player)
        }
    }

    companion object {
        const val ITEM_KEY = "grid"
        val ITEM_MATERIAL = Material.GOLD_BLOCK

        fun lore(): List<Component> = ModeLore.of(
            "displaymodeleditor.lore.grid.description",
            listOf(
                "displaymodeleditor.lore.grid.toggle",
                "displaymodeleditor.lore.grid.size"
            ),
            emptyList(),
            ""
        )
    }
}
