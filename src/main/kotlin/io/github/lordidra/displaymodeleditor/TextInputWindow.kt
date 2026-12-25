package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.Item
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.AnvilWindow
import java.util.UUID

class TextInputWindow(private val displayId: UUID) {
    fun open(player: Player) {
        val display = Bukkit.getEntity(displayId) as? TextDisplay ?: return
        var value = PlainTextComponentSerializer.plainText().serialize(display.text())
        val resultButton = object : AbstractBoundItem() {
            override fun getItemProvider(player: Player): ItemProvider =
                ItemStackBuilder.of(Material.LIME_CONCRETE)
                    .name(Component.text("confirm"))

            override fun handleClick(clickType: ClickType, player: Player, click: Click) {
                if (clickType != ClickType.LEFT) return
                val display = Bukkit.getEntity(displayId) as? TextDisplay ?: return
                display.text(Component.text(value))
                EditTextMenu(displayId).open(player)
            }
        }
        val gui = Gui.builder()
            .setStructure("I # R")
            .addIngredient(
                'I',
                Item.simple(ItemStackBuilder.of(Material.PAPER).name(Component.text(value)).build())
            )
            .addIngredient('#', GuiItems.background())
            .addIngredient('R', resultButton)
            .build()
        AnvilWindow.builder()
            .setUpperGui(gui)
            .setTitle(Component.text("Edit text"))
            .setViewer(player)
            .setTextFieldAlwaysEnabled(true)
            .setResultAlwaysValid(true)
            .addRenameHandler { value = it }
            .build()
            .open()
    }
}
