package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class LabelTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun canEdit(display: Display): Boolean =
        DisplayOwnership.classify(display) != DisplayOwnershipClass.UNRESOLVED

    override fun onRightClick(player: Player, display: Display) {
        AnvilInputWindow(
            initialText = display.customLabel().orEmpty(),
            title = Component.translatable("displaymodeleditor.gui.label"),
            validator = display::canSetCustomLabel,
            onConfirm = { menuPlayer, value ->
                val target = Bukkit.getEntity(display.uniqueId) as? Display ?: return@AnvilInputWindow
                if (!target.setCustomLabel(value)) return@AnvilInputWindow
                menuPlayer.closeInventory()
            }
        ).open(player)
    }

    override fun onLeftClick(player: Player, display: Display) {
        display.clearCustomLabel()
    }

    companion object {
        const val ITEM_KEY = "label"
        val ITEM_MATERIAL = Material.CLAY_BALL

        fun lore(): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.label.description",
            listOf(
                "displaymodeleditor.lore.label.edit",
                "displaymodeleditor.lore.label.clear"
            ) + tunnelingInstructions()
        )
    }
}
