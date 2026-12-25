package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.BukkitDisplayModelRuntimeImporter
import io.github.lordidra.displaymodeleditor.model.DisplayModelRepository
import io.github.lordidra.displaymodeleditor.model.DisplayModelRuntimeImporter
import io.github.lordidra.displaymodeleditor.model.DisplayModelVersion
import io.github.lordidra.displaymodeleditor.model.FileDisplayModelRepository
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
import xyz.xenondevs.invui.item.Item
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.Window

class DisplayModelListWindow(
    private val holder: DisplayModelCreatorBlock,
    private val repository: DisplayModelRepository = FileDisplayModelRepository(),
    private val importer: DisplayModelRuntimeImporter = BukkitDisplayModelRuntimeImporter(),
    private val onImported: (Player, DisplayModelVersion) -> Unit = { _, _ -> }
) {
    fun open(player: Player) = show(player, 0)

    private fun show(player: Player, requestedPage: Int) {
        val entries = try {
            repository.listModels().map { modelName ->
                DisplayModelListEntry(modelName, repository.latest(modelName))
            }
        } catch (failure: Exception) {
            player.sendMessage(
                Component.text("Could not list display models: ${failureReason(failure)}.", NamedTextColor.RED)
            )
            return
        }
        if (entries.isEmpty()) {
            player.sendMessage(Component.text("No display models are available.", NamedTextColor.RED))
            return
        }
        val pageCount = (entries.size + DISPLAY_MODEL_PAGE_SIZE - 1) / DISPLAY_MODEL_PAGE_SIZE
        val page = requestedPage.coerceIn(0, pageCount - 1)
        val visibleEntries = entries.drop(page * DISPLAY_MODEL_PAGE_SIZE).take(DISPLAY_MODEL_PAGE_SIZE)
        val structure = (0 until 5).map { row ->
            (0 until 9).joinToString("") { column -> contentKey(row * 9 + column).toString() }
        } + "P###I###N"
        val builder = Gui.builder()
            .setStructure(*structure.toTypedArray())
            .addIngredient('#', GuiItems.background())
            .addIngredient(
                'I',
                Item.simple(
                    ItemStackBuilder.of(Material.PAPER)
                        .name(Component.text("Page ${page + 1} of $pageCount"))
                        .build()
                )
            )
        if (page > 0) {
            builder.addIngredient('P', DisplayModelPageButton("Previous page", page - 1) { show(player, it) })
        }
        if (page + 1 < pageCount) {
            builder.addIngredient('N', DisplayModelPageButton("Next page", page + 1) { show(player, it) })
        }
        visibleEntries.forEachIndexed { index, entry ->
            builder.addIngredient(contentKey(index), ModelButton(entry))
        }
        Window.builder()
            .setUpperGui(builder.build())
            .setTitle(Component.text("Display models"))
            .setViewer(player)
            .build()
            .open()
    }

    private fun importLatest(player: Player, modelName: String) {
        val version = try {
            repository.latest(modelName)
        } catch (failure: Exception) {
            player.sendMessage(
                Component.text(
                    "Could not read the latest version of '$modelName': ${failureReason(failure)}.",
                    NamedTextColor.RED
                )
            )
            return
        }
        if (version == null) {
            player.sendMessage(
                Component.text("Model '$modelName' has no importable versions.", NamedTextColor.RED)
            )
            return
        }
        if (version.modelName != modelName) {
            player.sendMessage(
                Component.text("Model '$modelName' has an invalid latest version.", NamedTextColor.RED)
            )
            return
        }
        importDisplayModel(holder, repository, importer, player, version, onImported)
    }

    private inner class ModelButton(private val entry: DisplayModelListEntry) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider {
            val latest = entry.latest
            val builder = ItemStackBuilder.of(if (latest == null) Material.BARRIER else Material.WRITABLE_BOOK)
                .name(Component.text(entry.modelName))
            if (latest == null) {
                return builder.lore(Component.text("No versions available", NamedTextColor.GRAY))
            }
            return builder.lore(
                Component.text("Latest version: ${latest.version}"),
                Component.text("Source: ${latest.language.name}"),
                Component.text("Left-click: import latest", NamedTextColor.GRAY),
                Component.text("Right-click: choose version", NamedTextColor.GRAY)
            )
        }

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            when (clickType) {
                ClickType.LEFT -> importLatest(player, entry.modelName)
                ClickType.RIGHT -> DisplayModelVersionWindow(
                    holder,
                    entry.modelName,
                    repository,
                    importer,
                    onImported
                ).open(player)
                else -> Unit
            }
        }
    }

    private companion object {
        const val FIRST_CONTENT_CHAR: Int = 256

        fun contentKey(index: Int): Char = (FIRST_CONTENT_CHAR + index).toChar()
    }
}
