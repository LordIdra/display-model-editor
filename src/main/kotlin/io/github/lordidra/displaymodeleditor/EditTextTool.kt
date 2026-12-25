package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack

class EditTextTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun canEdit(display: Display): Boolean = display is TextDisplay

    override fun onRightClick(player: Player, display: Display) {
        if (display !is TextDisplay) return
        EditTextMenu(display.uniqueId).open(player)
    }

    companion object {
        fun lore(): List<Component> = ModeLore.of(
            "displaymodeleditor.lore.text.description",
            listOf("displaymodeleditor.lore.text.edit") + tunnelingInstructions(),
            emptyList(),
            ""
        )
    }
}
