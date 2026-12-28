package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

class DeleteTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun onInteract(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || event.hand != EquipmentSlot.HAND) return
        if (event.action.isLeftClick) {
            deny(event)
            cancelPendingDeletion(event.player)
            clearSessions(event.player)
            return
        }
        if (!event.action.isRightClick) return

        deny(event)
        val display = DisplayRaycast.raycast(event.player)?.display
        if (display == null) {
            cancelPendingDeletion(event.player)
            sendFailure(event.player)
        } else {
            onRightClick(event.player, display)
        }
    }

    override fun canEdit(display: Display): Boolean = deletionPlan(display) != null

    override fun onLeftClick(player: Player, display: Display) {
        cancelPendingDeletion(player)
        clearSessions(player)
    }

    override fun onRightClick(player: Player, display: Display) {
        val pending = pendingDeletions[player.uniqueId]
        if (pending?.displayId == display.uniqueId) {
            val plan = deletionPlan(display) ?: run {
                cancelPendingDeletion(player)
                sendFailure(player)
                return
            }
            pendingDeletions.remove(player.uniqueId)
            clearSessions(player)
            plan.holder?.let { holder ->
                plan.keys.forEach { holder.heldEntities.remove(it) }
            }
            display.remove()
            return
        }

        cancelPendingDeletion(player)
        if (deletionPlan(display) == null) {
            sendFailure(player)
            return
        }
        pendingDeletions[player.uniqueId] = PendingDeletion(
            display.uniqueId,
            display.glowColorOverride,
            display.isGlowing
        )
        display.glowColorOverride = Color.RED
        display.isGlowing = true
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

    companion object : Listener {
        const val ITEM_KEY = "delete"
        val ITEM_MATERIAL = Material.CLAY_BALL
        const val FAILURE_ACTION_BAR_KEY = "displaymodeleditor.action_bar.delete_failure"

        private val pendingDeletions = mutableMapOf<UUID, PendingDeletion>()

        fun initialize(plugin: JavaPlugin) {
            plugin.server.pluginManager.registerEvents(this, plugin)
        }

        fun lore(): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.delete.description",
            listOf(
                "displaymodeleditor.lore.delete.right",
                "displaymodeleditor.lore.delete.left"
            )
        )

        @EventHandler
        fun onScroll(event: PlayerItemHeldEvent) {
            cancelPendingDeletion(event.player)
        }

        @EventHandler
        fun onInventoryChange(event: PlayerInventorySlotChangeEvent) {
            if (event.slot == event.player.inventory.heldItemSlot) {
                cancelPendingDeletion(event.player)
            }
        }

        @EventHandler
        fun onPlayerQuit(event: PlayerQuitEvent) {
            cancelPendingDeletion(event.player.uniqueId)
        }

        @EventHandler
        fun onPluginDisable(event: PluginDisableEvent) {
            if (event.plugin != DisplayModelEditor.instance) return
            pendingDeletions.keys.toList().forEach(::cancelPendingDeletion)
        }

        private fun cancelPendingDeletion(player: Player) = cancelPendingDeletion(player.uniqueId)

        private fun cancelPendingDeletion(playerId: UUID) {
            val pending = pendingDeletions.remove(playerId) ?: return
            val display = Bukkit.getEntity(pending.displayId) as? Display
            if (display != null && display.isValid) {
                display.glowColorOverride = pending.originalGlow
                display.isGlowing = pending.originalGlowing
            }
        }
    }
}

private data class PendingDeletion(
    val displayId: UUID,
    val originalGlow: Color?,
    val originalGlowing: Boolean
)
