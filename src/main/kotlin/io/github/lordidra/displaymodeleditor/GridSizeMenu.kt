package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.RebarArgument
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.Window

class GridSizeMenu {
    fun open(player: Player) {
        val builder = Gui.builder()
            .setStructure("# A B C D E # # #")
            .addIngredient('#', GuiItems.background())
        GridManager.SIZES.forEachIndexed { index, size ->
            builder.addIngredient('A' + index, SizeButton(size))
        }
        Window.builder()
            .setUpperGui(builder.build())
            .setTitle(Component.translatable("displaymodeleditor.gui.grid_size"))
            .setViewer(player)
            .build()
            .open()
    }

    private inner class SizeButton(private val size: Float) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.GOLD_BLOCK)
                .name(Component.text(size.toString()))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            DisplayModelEditor.gridManager.setSize(player, size)
            DisplayModelEditor.gridManager.setEnabled(player, true)
            player.sendHumanizedActionBar(
                Component.translatable(
                    "displaymodeleditor.action_bar.grid_size",
                    RebarArgument.of("size", size)
                )
            )
            player.closeInventory()
        }
    }
}
