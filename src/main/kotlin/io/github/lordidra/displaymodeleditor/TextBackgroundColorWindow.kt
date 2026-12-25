package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.DyeColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.Window
import java.util.UUID

class TextBackgroundColorWindow(private val displayId: UUID) {
    fun open(player: Player) {
        if (Bukkit.getEntity(displayId) !is TextDisplay) return
        val builder = Gui.builder()
            .setStructure(
                "W O M L Y N P G #",
                "S C U B R E D K #"
            )
            .addIngredient('#', GuiItems.background())
        PRESETS.forEach { (key, color) -> builder.addIngredient(key, ColorButton(color)) }
        Window.builder()
            .setUpperGui(builder.build())
            .setTitle(Component.text("Text background color"))
            .setViewer(player)
            .build()
            .open()
    }

    private inner class ColorButton(private val color: DyeColor) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.valueOf("${color.name}_CONCRETE"))
                .name(Component.text(ModeLore.label(color.name)))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            val display = Bukkit.getEntity(displayId) as? TextDisplay ?: return
            display.setBackgroundColor(color.color)
            EditTextMenu(displayId).open(player)
        }
    }

    companion object {
        private val PRESETS = listOf(
            'W' to DyeColor.WHITE,
            'O' to DyeColor.ORANGE,
            'M' to DyeColor.MAGENTA,
            'L' to DyeColor.LIGHT_BLUE,
            'Y' to DyeColor.YELLOW,
            'N' to DyeColor.LIME,
            'P' to DyeColor.PINK,
            'G' to DyeColor.GRAY,
            'S' to DyeColor.LIGHT_GRAY,
            'C' to DyeColor.CYAN,
            'U' to DyeColor.PURPLE,
            'B' to DyeColor.BLUE,
            'R' to DyeColor.BROWN,
            'E' to DyeColor.GREEN,
            'D' to DyeColor.RED,
            'K' to DyeColor.BLACK
        )
    }
}
