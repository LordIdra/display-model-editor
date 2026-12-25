package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.Item
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.AnvilWindow

class AnvilInputWindow(
    private val initialText: String,
    private val title: Component,
    private val validator: (String) -> Boolean = { true },
    private val onCancel: (Player) -> Unit = {},
    private val confirmMaterial: Material = Material.LIME_CONCRETE,
    private val invalidMessage: Component? = null,
    private val onConfirm: (Player, String) -> Unit
) {
    constructor(
        initialText: String,
        title: String,
        validator: (String) -> Boolean = { true },
        onCancel: (Player) -> Unit = {},
        confirmMaterial: Material = Material.LIME_CONCRETE,
        invalidMessage: Component? = null,
        onConfirm: (Player, String) -> Unit
    ) : this(
        initialText,
        Component.text(title),
        validator,
        onCancel,
        confirmMaterial,
        invalidMessage,
        onConfirm
    )

    fun open(player: Player) {
        var value = initialText
        var confirmed = false
        val resultButton = object : AbstractBoundItem() {
            override fun getItemProvider(player: Player): ItemProvider {
                val message = invalidMessage
                if (!validator(value) && message != null) {
                    return ItemStackBuilder.of(Material.RED_CONCRETE).name(message)
                }
                return ItemStackBuilder.of(confirmMaterial)
                    .name(Component.translatable("displaymodeleditor.gui.confirm"))
            }

            override fun handleClick(clickType: ClickType, player: Player, click: Click) {
                if (clickType != ClickType.LEFT) return
                if (!validator(value)) return
                confirmed = true
                onConfirm(player, value)
            }
        }
        val gui = Gui.builder()
            .setStructure("I # R")
            .addIngredient(
                'I',
                Item.simple(ItemStackBuilder.of(Material.PAPER).name(Component.text(initialText)).build())
            )
            .addIngredient('#', GuiItems.background())
            .addIngredient('R', resultButton)
            .build()
        AnvilWindow.builder()
            .setUpperGui(gui)
            .setTitle(title)
            .setViewer(player)
            .setTextFieldAlwaysEnabled(true)
            .setResultAlwaysValid(true)
            .addRenameHandler {
                value = it
                gui.notifyWindows('R')
            }
            .addCloseHandler { if (!confirmed) onCancel(player) }
            .build()
            .open()
    }
}
