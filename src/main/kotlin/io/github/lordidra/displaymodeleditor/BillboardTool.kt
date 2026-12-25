package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

class BillboardTool(stack: ItemStack) : DisplayEditTool(stack) {
    override fun onRightClick(player: Player, display: Display) {
        val billboard = display.cycleBillboard()
        player.sendHumanizedActionBar(ModeLore.option(billboard))
    }

    companion object {
        fun lore(): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.billboard_tool.description",
            listOf("displaymodeleditor.lore.billboard_tool.cycle") + tunnelingInstructions()
        )
    }
}
