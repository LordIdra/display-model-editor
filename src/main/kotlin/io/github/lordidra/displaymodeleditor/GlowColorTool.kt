package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class GlowColorTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun onRightClick(player: Player, display: Display) {
        ColorPickerWindow("Glow color") { menuPlayer, color ->
            val target = Bukkit.getEntity(display.uniqueId) as? Display ?: return@ColorPickerWindow
            target.glowColorOverride = color.color
            target.isGlowing = true
            menuPlayer.closeInventory()
        }.open(player)
    }

    override fun onLeftClick(player: Player, display: Display) {
        display.glowColorOverride = null
        display.isGlowing = false
    }

    companion object {
        fun lore(): List<Component> = ModeLore.of(
            "displaymodeleditor.lore.glow.description",
            listOf(
                "displaymodeleditor.lore.glow.pick",
                "displaymodeleditor.lore.glow.clear"
            ) + tunnelingInstructions(),
            emptyList(),
            ""
        )
    }
}
