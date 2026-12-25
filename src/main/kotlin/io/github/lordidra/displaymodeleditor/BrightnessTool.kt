package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class BrightnessTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun onRightClick(player: Player, display: Display) {
        BrightnessInputWindow(display.uniqueId).open(player)
    }

    override fun onLeftClick(player: Player, display: Display) {
        display.brightness = null
    }

    companion object {
        const val ITEM_KEY = "brightness"
        val ITEM_MATERIAL = Material.GLOWSTONE_DUST

        fun lore(): List<Component> = ModeLore.of(
            "displaymodeleditor.lore.brightness.description",
            listOf(
                "displaymodeleditor.lore.brightness.edit",
                "displaymodeleditor.lore.brightness.clear"
            ) + tunnelingInstructions(),
            emptyList(),
            ""
        )
    }
}
