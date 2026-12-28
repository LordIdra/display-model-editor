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
            .setStructure("# A B C D E F G #")
            .addIngredient('#', GuiItems.background())
        GridManager.SIZES.forEachIndexed { index, size ->
            builder.addIngredient('A' + index, SizeButton(size))
        }
        builder.addIngredient('F', ClearButton())
        builder.addIngredient('G', CustomButton())
        Window.builder()
            .setUpperGui(builder.build())
            .setTitle(Component.translatable("displaymodeleditor.gui.grid_size"))
            .setViewer(player)
            .build()
            .open()
    }

    private inner class SizeButton(private val size: Float) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider {
            val selected = DisplayModelEditor.gridManager.isEnabled(player) &&
                DisplayModelEditor.gridManager.size(player) == size
            val material = if (selected) {
                Material.LIME_CONCRETE
            } else {
                Material.LIGHT_GRAY_CONCRETE
            }
            return ItemStackBuilder.of(material)
                .name(Component.text(size.toString()))
        }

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

    private inner class CustomButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.PAPER)
                .name(Component.translatable("displaymodeleditor.gui.custom_grid_size"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            GridSizeInputWindow().open(player)
        }
    }

    private inner class ClearButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.BARRIER)
                .name(Component.translatable("displaymodeleditor.gui.clear"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            DisplayModelEditor.gridManager.setEnabled(player, false)
            player.sendHumanizedActionBar(
                Component.translatable("displaymodeleditor.action_bar.grid_disabled")
            )
            player.closeInventory()
        }
    }
}
