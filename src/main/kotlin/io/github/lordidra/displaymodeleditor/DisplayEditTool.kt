package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.interfaces.InteractRebarItemHandler
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

internal fun PlayerInteractEvent.isCreatorBlockInteraction(): Boolean =
    clickedBlock?.let { DisplayOwnership.creator(it) != null } == true

internal fun PlayerInteractEvent.creatorBlockOcclusionDistance(): Double? {
    val block = clickedBlock ?: return null
    if (!isCreatorBlockInteraction()) return null
    return DisplayRaycast.blockHitDistance(player, block)
}

abstract class DisplayEditTool(stack: ItemStack) : RebarItem(stack), InteractRebarItemHandler {
    override fun onInteract(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || event.hand != EquipmentSlot.HAND) return
        val leftClick = event.action.isLeftClick
        if (!leftClick && !event.action.isRightClick) return
        val display = DisplayRaycast.raycastForEdit(event.player)?.display ?: return
        if (DisplayRaycast.TUNNELING_TAG in display.scoreboardTags) {
            DisplayModelEditor.selectionManager.restoreTunneledDisplay(event.player, display)
        }
        if (!leftClick && event.player.isSneaking) {
            event.setUseItemInHand(Event.Result.DENY)
            event.setUseInteractedBlock(Event.Result.DENY)
            DisplayModelEditor.selectionManager.tunnel(event.player, display)
            return
        }
        if (!canEdit(display)) {
            event.setUseItemInHand(Event.Result.DENY)
            event.setUseInteractedBlock(Event.Result.DENY)
            return
        }
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
        DisplayModelEditor.selectionManager.select(event.player, display)
        if (leftClick) {
            onLeftClick(event.player, display)
        } else {
            onRightClick(event.player, display)
        }
    }

    open fun canEdit(display: Display): Boolean = true

    open fun onLeftClick(player: Player, display: Display) {}

    open fun onRightClick(player: Player, display: Display) {}

    companion object : Listener {
        fun tunnelingInstructions(): List<String> = listOf(
            "displaymodeleditor.lore.tunnel.native",
        )

        fun initialize() {
            val plugin = DisplayModelEditor.instance
            plugin.server.pluginManager.registerEvents(this, plugin)
            DeleteTool.initialize(plugin)
            AirCycleHandler.initialize(plugin)
        }

        @EventHandler
        fun onScroll(event: PlayerItemHeldEvent) {
            val previous = RebarItem.fromStack(
                event.player.inventory.getItem(event.previousSlot),
                DisplayEditTool::class.java
            ) ?: return
            if (previous.key != RebarItem.fromStack(
                    event.player.inventory.getItem(event.newSlot),
                    DisplayEditTool::class.java
                )?.key
            ) {
                DisplayModelEditor.selectionManager.clear(event.player)
            }
        }

        @EventHandler
        fun onInventoryChange(event: PlayerInventorySlotChangeEvent) {
            if (event.slot != event.player.inventory.heldItemSlot) return
            val previous = RebarItem.fromStack(event.oldItemStack, DisplayEditTool::class.java) ?: return
            val current = RebarItem.fromStack(event.newItemStack, DisplayEditTool::class.java)
            if (previous.key != current?.key) DisplayModelEditor.selectionManager.clear(event.player)
        }
    }
}

fun Display.displayType(): DisplayType? = when (this) {
    is ItemDisplay -> DisplayType.ITEM
    is BlockDisplay -> DisplayType.BLOCK
    is TextDisplay -> DisplayType.TEXT
    else -> null
}
