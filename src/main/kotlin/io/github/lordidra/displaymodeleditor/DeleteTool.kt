package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

class DeleteTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun onInteract(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || event.hand != EquipmentSlot.HAND) return
        if (event.action.isLeftClick) {
            deny(event)
            clearSessions(event.player)
            return
        }
        if (!event.action.isRightClick) return

        deny(event)
        val display = DisplayRaycast.raycast(event.player)?.display
        if (display == null) {
            sendFailure(event.player)
        } else {
            onRightClick(event.player, display)
        }
    }

    override fun canEdit(display: Display): Boolean = deletionPlan(display) != null

    override fun onLeftClick(player: Player, display: Display) {
        clearSessions(player)
    }

    override fun onRightClick(player: Player, display: Display) {
        val plan = deletionPlan(display) ?: run {
            sendFailure(player)
            return
        }

        clearSessions(player)
        plan.holder?.let { holder ->
            plan.keys.forEach { holder.heldEntities.remove(it) }
        }
        display.remove()
        player.sendHumanizedActionBar(Component.translatable(SUCCESS_ACTION_BAR_KEY))
    }

    private fun deletionPlan(display: Display): DeletionPlan? {
        if (!display.isValid || display.displayType() == null) return null
        val holderKey = display.persistentDataContainer.get(EntityHolderRebarBlock.blockKey)
            ?: return DeletionPlan(null, emptyList())
        val holder = DisplayOwnership.holder(holderKey) as? EntityHolderRebarBlock ?: return null
        val keys = holder.heldEntities.filterValues { it == display.uniqueId }.keys.toList()
        if (keys.isEmpty()) return null
        return DeletionPlan(holder, keys)
    }

    private fun clearSessions(player: Player) {
        DisplayModelEditor.selectionManager.clear(player)
        DisplayModelEditor.translationManager.onLeftClick(player)
        DisplayModelEditor.scalingManager.onLeftClick(player)
        DisplayModelEditor.rotationManager.onLeftClick(player)
    }

    private fun deny(event: PlayerInteractEvent) {
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
    }

    private fun sendFailure(player: Player) {
        player.sendHumanizedActionBar(Component.translatable(FAILURE_ACTION_BAR_KEY))
    }

    private data class DeletionPlan(
        val holder: EntityHolderRebarBlock?,
        val keys: List<String>
    )

    companion object {
        const val ITEM_KEY = "delete"
        val ITEM_MATERIAL = Material.BARRIER
        const val SUCCESS_ACTION_BAR_KEY = "displaymodeleditor.action_bar.delete_success"
        const val FAILURE_ACTION_BAR_KEY = "displaymodeleditor.action_bar.delete_failure"

        fun lore(): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.delete.description",
            listOf(
                "displaymodeleditor.lore.delete.right",
                "displaymodeleditor.lore.delete.left"
            )
        )
    }
}
