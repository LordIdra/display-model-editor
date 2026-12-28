package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import net.kyori.adventure.text.Component
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

enum class TranslationMode {
    GLOBAL,
    LOCAL
}

class TranslateTool(stack: ItemStack) : DisplayEditTool(stack) {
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
            DisplayModelEditor.translationManager.onLeftClick(event.player)
            return
        }
        if (!event.action.isRightClick) return
        val previousItemResult = event.useItemInHand()
        val previousBlockResult = event.useInteractedBlock()
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
        val handled = DisplayModelEditor.translationManager.onRightClick(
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
        private val MODE_KEY by lazy { Keys.key("translation_mode") }

        fun lore(mode: TranslationMode = TranslationMode.GLOBAL): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.translate.description",
            listOf(
                "displaymodeleditor.lore.translate.select",
                "displaymodeleditor.lore.translate.start",
                "displaymodeleditor.lore.translate.stop",
                "displaymodeleditor.lore.translate.cycle"
            ),
            TranslationMode.entries.map { ModeLore.option(it) },
            ModeLore.option(mode)
        )
    }
}
