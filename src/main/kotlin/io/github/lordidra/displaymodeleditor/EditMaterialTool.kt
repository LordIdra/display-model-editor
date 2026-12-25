package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class EditMaterialTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun canEdit(display: Display): Boolean = display.currentMaterial() != null

    override fun onRightClick(player: Player, display: Display) {
        PlayerTranslationHandler.resetItem(stack)
        stack.lore(lore())
        MaterialSearchPage { selected ->
            val target = Bukkit.getEntity(display.uniqueId) as? Display ?: return@MaterialSearchPage
            target.applyMaterial(selected)
            DisplayModelEditor.selectionManager.clear(player)
            player.closeInventory()
        }.open(player)
    }

    companion object {
        fun lore(): List<Component> = ModeLore.of(
            "displaymodeleditor.lore.material.description",
            listOf("displaymodeleditor.lore.material.edit") + tunnelingInstructions(),
            emptyList(),
            ""
        )
    }
}
