package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class GlowColorTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun onRightClick(player: Player, display: Display) {
        ColorPickerWindow(
            title = Component.translatable("displaymodeleditor.gui.glow_color"),
            onNone = { menuPlayer ->
                val target = Bukkit.getEntity(display.uniqueId) as? Display ?: return@ColorPickerWindow
                target.glowColorOverride = null
                target.isGlowing = false
                menuPlayer.closeInventory()
            }
        ) { menuPlayer, color ->
            val target = Bukkit.getEntity(display.uniqueId) as? Display ?: return@ColorPickerWindow
            target.glowColorOverride = color.color
            target.isGlowing = true
            menuPlayer.closeInventory()
        }.open(player)
    }

    companion object {
        fun lore(): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.glow.description",
            listOf("displaymodeleditor.lore.glow.pick") + tunnelingInstructions()
        )
    }
}
