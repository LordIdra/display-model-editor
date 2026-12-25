package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import org.bukkit.DyeColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.Window

class ColorPickerWindow(
    private val title: Component,
    private val onNone: ((Player) -> Unit)? = null,
    private val onSelect: (Player, DyeColor) -> Unit
) {
    constructor(
        title: String,
        onNone: ((Player) -> Unit)? = null,
        onSelect: (Player, DyeColor) -> Unit
    ) : this(Component.text(title), onNone, onSelect)

    fun open(player: Player) {
        val structure = if (onNone == null) {
            arrayOf(
                "W O M L Y N P G #",
                "S C U B R E D K #"
            )
        } else {
            arrayOf(
                "W O M L Y N P G #",
                "S C U B R E D K 0"
            )
        }
        val builder = Gui.builder()
            .setStructure(*structure)
            .addIngredient('#', GuiItems.background())
        PRESETS.forEach { (key, color) -> builder.addIngredient(key, ColorButton(color)) }
        if (onNone != null) builder.addIngredient('0', NoneButton())
        Window.builder()
            .setUpperGui(builder.build())
            .setTitle(title)
            .setViewer(player)
            .build()
            .open()
    }

    private inner class ColorButton(private val color: DyeColor) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.valueOf("${color.name}_CONCRETE"))
                .name(ModeLore.option(color))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            onSelect(player, color)
        }
    }

    private inner class NoneButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.BARRIER)
                .name(Component.translatable("displaymodeleditor.gui.none"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            onNone?.invoke(player)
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
