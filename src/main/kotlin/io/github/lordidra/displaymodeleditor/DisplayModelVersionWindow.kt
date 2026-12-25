package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.BukkitDisplayModelRuntimeImporter
import io.github.lordidra.displaymodeleditor.model.DisplayModelNames
import io.github.lordidra.displaymodeleditor.model.DisplayModelRepository
import io.github.lordidra.displaymodeleditor.model.DisplayModelRuntimeImporter
import io.github.lordidra.displaymodeleditor.model.DisplayModelSourceLanguage
import io.github.lordidra.displaymodeleditor.model.DisplayModelVersion
import io.github.lordidra.displaymodeleditor.model.FileDisplayModelRepository
import io.github.pylonmc.rebar.i18n.RebarArgument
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

class DisplayModelVersionWindow(
    private val holder: DisplayModelCreatorBlock,
    private val modelName: String,
    private val repository: DisplayModelRepository = FileDisplayModelRepository(),
    private val importer: DisplayModelRuntimeImporter = BukkitDisplayModelRuntimeImporter(),
    private val onImported: (Player, DisplayModelVersion) -> Unit = { _, _ -> }
) {
    fun open(player: Player) = show(player, 0)

    private fun show(player: Player, requestedPage: Int) {
        if (!DisplayModelNames.isValid(modelName)) {
            player.sendMessage(
                Component.translatable(
                    "displaymodeleditor.gui.invalid_model_name",
                    RebarArgument.of("modelName", modelName)
                ).color(NamedTextColor.RED)
            )
            return
        }
        val versions = try {
            repository.listVersions(modelName).sortedWith(
                compareByDescending<DisplayModelVersion> { it.version }
                    .thenBy { if (it.language == DisplayModelSourceLanguage.JAVA) 0 else 1 }
            )
        } catch (failure: Exception) {
            player.sendMessage(
                Component.translatable(
                    "displaymodeleditor.gui.versions_list_failed",
                    RebarArgument.of("modelName", modelName),
                    RebarArgument.of("reason", failureReason(failure))
                ).color(NamedTextColor.RED)
            )
            return
        }
        if (versions.isEmpty()) {
            player.sendMessage(
                Component.translatable(
                    "displaymodeleditor.gui.no_importable_versions",
                    RebarArgument.of("modelName", modelName)
                ).color(NamedTextColor.RED)
            )
            return
        }
        val pageCount = (versions.size + DISPLAY_MODEL_PAGE_SIZE - 1) / DISPLAY_MODEL_PAGE_SIZE
        val page = requestedPage.coerceIn(0, pageCount - 1)
        val visibleVersions = versions.drop(page * DISPLAY_MODEL_PAGE_SIZE).take(DISPLAY_MODEL_PAGE_SIZE)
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
                        .name(
                            Component.translatable(
                                "displaymodeleditor.gui.page",
                                RebarArgument.of("page", page + 1),
                                RebarArgument.of("pageCount", pageCount)
                            )
                        )
                        .build()
                )
            )
        if (page > 0) {
            builder.addIngredient(
                'P',
                DisplayModelPageButton(
                    Component.translatable("displaymodeleditor.gui.previous_page"), page - 1
                ) { show(player, it) }
            )
        }
        if (page + 1 < pageCount) {
            builder.addIngredient(
                'N',
                DisplayModelPageButton(
                    Component.translatable("displaymodeleditor.gui.next_page"), page + 1
                ) { show(player, it) }
            )
        }
        visibleVersions.forEachIndexed { index, version ->
            builder.addIngredient(contentKey(index), VersionButton(version))
        }
        Window.builder()
            .setUpperGui(builder.build())
            .setTitle(
                Component.translatable(
                    "displaymodeleditor.gui.versions_title",
                    RebarArgument.of("modelName", modelName)
                )
            )
            .setViewer(player)
            .build()
            .open()
    }

    private inner class VersionButton(private val version: DisplayModelVersion) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.PAPER)
                .name(
                    Component.translatable(
                        "displaymodeleditor.gui.version",
                        RebarArgument.of("modelName", modelName),
                        RebarArgument.of("version", version.version)
                    )
                )
                .clearLore()
                .lore(
                    Component.translatable(
                        "displaymodeleditor.lore.model.source",
                        RebarArgument.of("source", ModeLore.option(version.language))
                    ),
                    Component.translatable(
                        "displaymodeleditor.lore.model.file",
                        RebarArgument.of("fileName", version.fileName)
                    ),
                    Component.translatable("displaymodeleditor.lore.model.import_exact")
                )

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            if (version.modelName != modelName) {
                player.sendMessage(
                    Component.translatable(
                        "displaymodeleditor.gui.invalid_version",
                        RebarArgument.of("modelName", modelName)
                    ).color(NamedTextColor.RED)
                )
                return
            }
            importDisplayModel(holder, repository, importer, player, version, onImported)
        }
    }

    private companion object {
        const val FIRST_CONTENT_CHAR: Int = 256

        fun contentKey(index: Int): Char = (FIRST_CONTENT_CHAR + index).toChar()
    }
}
