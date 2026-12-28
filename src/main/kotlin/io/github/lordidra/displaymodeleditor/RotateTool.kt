package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import net.kyori.adventure.text.Component
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

class RotateTool(stack: ItemStack) : DisplayEditTool(stack) {
    private var mode: TranslationMode
        get() = stack.persistentDataContainer.get(MODE_KEY, PersistentDataType.STRING)
            ?.let(TranslationMode::valueOf) ?: TranslationMode.GLOBAL
        set(value) {
            stack.editPersistentDataContainer {
                it.set(MODE_KEY, PersistentDataType.STRING, value.name)
            }
        }

    override fun onInteract(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || event.hand != EquipmentSlot.HAND) return
        if (event.action.isLeftClick) {
            event.setUseItemInHand(Event.Result.DENY)
            event.setUseInteractedBlock(Event.Result.DENY)
            DisplayModelEditor.rotationManager.onLeftClick(event.player)
            return
        }
        if (!event.action.isRightClick) return
        val previousItemResult = event.useItemInHand()
        val previousBlockResult = event.useInteractedBlock()
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
        val handled = DisplayModelEditor.rotationManager.onRightClick(
            event.player, event.creatorBlockOcclusionDistance(), event.isCreatorBlockInteraction()
        )
        if (!handled && !event.player.isSneaking && event.isCreatorBlockInteraction()) {
            event.setUseItemInHand(previousItemResult)
            event.setUseInteractedBlock(previousBlockResult)
        }
    }

    fun currentMode(): TranslationMode = mode

    fun toggleMode() {
        mode = if (mode == TranslationMode.GLOBAL) TranslationMode.LOCAL else TranslationMode.GLOBAL
        PlayerTranslationHandler.resetItem(stack)
        stack.lore(lore(mode))
    }

    companion object {
        private val MODE_KEY by lazy { Keys.key("rotation_mode") }

        fun lore(mode: TranslationMode = TranslationMode.GLOBAL): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.rotate.description",
            listOf(
                "displaymodeleditor.lore.rotate.select",
                "displaymodeleditor.lore.rotate.start",
                "displaymodeleditor.lore.rotate.stop",
                "displaymodeleditor.lore.rotate.cycle"
            ),
            TranslationMode.entries.map { ModeLore.option(it) },
            ModeLore.option(mode)
        )
    }
}
