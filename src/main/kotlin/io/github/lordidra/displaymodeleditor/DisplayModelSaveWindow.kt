package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.DisplayModelSourceRenderer
import io.github.lordidra.displaymodeleditor.model.JavaDisplayModelSourceRenderer
import io.github.lordidra.displaymodeleditor.model.KotlinDisplayModelSourceRenderer
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.Window

class DisplayModelSaveWindow(
    private val modelName: String,
    private val onSave: (Player, DisplayModelSourceRenderer) -> Unit,
    private val onCancel: (Player) -> Unit = {}
) {
    fun open(player: Player) {
        var handled = false
        val select: (Player, DisplayModelSourceRenderer) -> Unit = { menuPlayer, renderer ->
            handled = true
            onSave(menuPlayer, renderer)
        }
        val gui = Gui.builder()
            .setStructure("J K#######")
            .addIngredient('#', GuiItems.background())
            .addIngredient(
                'J',
                SourceButton(Material.PAPER, "Java", JavaDisplayModelSourceRenderer(), select)
            )
            .addIngredient(
                'K',
                SourceButton(Material.WRITABLE_BOOK, "Kotlin", KotlinDisplayModelSourceRenderer(), select)
            )
            .build()
        Window.builder()
            .setUpperGui(gui)
            .setTitle(Component.text("Save model: $modelName"))
            .setViewer(player)
            .addCloseHandler {
                if (!handled && player.isOnline && DisplayModelEditor.instance.isEnabled) {
                    DisplayModelEditor.instance.server.scheduler.runTask(
                        DisplayModelEditor.instance,
                        Runnable {
                            if (player.isOnline && DisplayModelEditor.instance.isEnabled) onCancel(player)
                        }
                    )
                }
            }
            .build()
            .open()
    }

    private inner class SourceButton(
        private val material: Material,
        private val label: String,
        private val renderer: DisplayModelSourceRenderer,
        private val onSelect: (Player, DisplayModelSourceRenderer) -> Unit
    ) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(material)
                .name(Component.text("Save as $label"))
                .lore(Component.text("Creates a new ${renderer.language.extension} version", NamedTextColor.GRAY))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            onSelect(player, renderer)
        }
    }
}
