package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.DyeColor
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.Window
import java.util.UUID

class EditTextMenu(private val displayId: UUID) {
    fun open(player: Player) {
        if (textDisplay() == null) return
        val gui = Gui.builder()
            .setStructure("# # E A B C # # #")
            .addIngredient('#', GuiItems.background())
            .addIngredient('E', EditTextButton())
            .addIngredient('A', AlignmentButton())
            .addIngredient('B', BillboardButton())
            .addIngredient('C', BackgroundColorButton())
            .build()
        Window.builder()
            .setUpperGui(gui)
            .setTitle(Component.translatable("displaymodeleditor.gui.edit_text_display"))
            .setViewer(player)
            .build()
            .open()
    }

    private fun textDisplay(): TextDisplay? = Bukkit.getEntity(displayId) as? TextDisplay

    private inner class EditTextButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.NAME_TAG)
                .name(Component.translatable("displaymodeleditor.gui.edit_text"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT || textDisplay() == null) return
            TextInputWindow(displayId).open(player)
        }
    }

    private inner class AlignmentButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider {
            val display = textDisplay()
            val builder = ItemStackBuilder.of(if (display == null) Material.BARRIER else Material.OAK_SIGN)
                .name(Component.translatable("displaymodeleditor.gui.alignment"))
            if (display != null) {
                builder.clearLore().lore(
                    ModeLore.ofComponents(
                        "displaymodeleditor.lore.alignment.description",
                        listOf("displaymodeleditor.lore.alignment.cycle"),
                        TextDisplay.TextAlignment.entries.map { ModeLore.option(it) },
                        ModeLore.option(display.alignment)
                    )
                )
            }
            return builder
        }

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            val display = textDisplay() ?: return
            val alignments = TextDisplay.TextAlignment.entries
            val alignment = alignments[(display.alignment.ordinal + 1) % alignments.size]
            display.setAlignment(alignment)
            player.sendHumanizedActionBar(ModeLore.option(alignment))
            notifyWindows()
        }
    }

    private inner class BillboardButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider {
            val display = textDisplay()
            val builder = ItemStackBuilder.of(if (display == null) Material.BARRIER else Material.ITEM_FRAME)
                .name(Component.translatable("displaymodeleditor.gui.billboard"))
            if (display != null) {
                builder.clearLore().lore(
                    ModeLore.ofComponents(
                        "displaymodeleditor.lore.billboard.description",
                        listOf("displaymodeleditor.lore.billboard.cycle"),
                        Display.Billboard.entries.map { ModeLore.option(it) },
                        ModeLore.option(display.billboard)
                    )
                )
            }
            return builder
        }

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            val display = textDisplay() ?: return
            val billboard = display.cycleBillboard()
            player.sendHumanizedActionBar(ModeLore.option(billboard))
            notifyWindows()
        }
    }

    private inner class BackgroundColorButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider {
            val display = textDisplay()
            val builder = ItemStackBuilder.of(if (display == null) Material.BARRIER else Material.PAINTING)
                .name(Component.translatable("displaymodeleditor.gui.background_color"))
            if (display != null) {
                val current = display.backgroundColor?.let { color ->
                    DyeColor.getByColor(color)?.let { ModeLore.option(it) }
                        ?: ModeLore.option("CUSTOM")
                } ?: ModeLore.option("NONE")
                builder.clearLore().lore(
                    ModeLore.ofComponents(
                        "displaymodeleditor.lore.background.description",
                        listOf(
                            "displaymodeleditor.lore.background.pick",
                            "displaymodeleditor.lore.background.clear"
                        ),
                        listOf(current),
                        current,
                        cyclic = false
                    )
                )
            }
            return builder
        }

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            val display = textDisplay() ?: return
            if (clickType == ClickType.RIGHT) {
                TextBackgroundColorWindow(displayId).open(player)
                return
            }
            if (clickType != ClickType.LEFT) return
            display.setBackgroundColor(null)
            notifyWindows()
        }
    }
}
