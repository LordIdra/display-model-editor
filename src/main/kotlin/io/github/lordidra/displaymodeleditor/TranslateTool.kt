package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import net.kyori.adventure.text.Component
import org.bukkit.entity.Display
import org.bukkit.entity.Player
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
            ?.let(TranslationMode::valueOf) ?: TranslationMode.LOCAL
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
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
        DisplayModelEditor.translationManager.onRightClick(event.player)
    }

    override fun openMenu(player: Player, display: Display) {}

    fun currentMode(): TranslationMode = mode

    fun toggleMode() {
        mode = if (mode == TranslationMode.GLOBAL) TranslationMode.LOCAL else TranslationMode.GLOBAL
        PlayerTranslationHandler.resetItem(stack)
        stack.lore(lore(mode))
    }

    companion object {
        private val MODE_KEY by lazy { Keys.key("translation_mode") }

        fun lore(mode: TranslationMode = TranslationMode.LOCAL): List<Component> = ModeLore.of(
            "displaymodeleditor.lore.translate.description",
            listOf(
                "displaymodeleditor.lore.translate.start",
                "displaymodeleditor.lore.translate.stop",
                "displaymodeleditor.lore.translate.cycle"
            ),
            TranslationMode.entries.map { ModeLore.label(it.name) },
            ModeLore.label(mode.name)
        )
    }
}
