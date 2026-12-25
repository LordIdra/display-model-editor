package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.DisplayModelRepository
import io.github.lordidra.displaymodeleditor.model.DisplayModelRuntimeImporter
import io.github.lordidra.displaymodeleditor.model.DisplayModelVersion
import io.github.pylonmc.rebar.i18n.RebarArgument
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider

internal const val DISPLAY_MODEL_PAGE_SIZE: Int = 45

internal data class DisplayModelListEntry(
    val modelName: String,
    val latest: DisplayModelVersion?
)

internal class DisplayModelPageButton(
    private val label: Component,
    private val targetPage: Int,
    private val onPage: (Int) -> Unit
) : AbstractBoundItem() {
    constructor(label: String, targetPage: Int, onPage: (Int) -> Unit) : this(
        Component.text(label), targetPage, onPage
    )

    override fun getItemProvider(player: Player): ItemProvider =
        ItemStackBuilder.of(Material.ARROW).name(label)

    override fun handleClick(clickType: ClickType, player: Player, click: Click) {
        if (clickType == ClickType.LEFT) onPage(targetPage)
    }
}

internal fun importDisplayModel(
    holder: DisplayModelCreatorBlock,
    repository: DisplayModelRepository,
    importer: DisplayModelRuntimeImporter,
    player: Player,
    version: DisplayModelVersion,
    onImported: (Player, DisplayModelVersion) -> Unit
) {
    val snapshot = try {
        repository.read(version).also {
            if (it.name != version.modelName) {
                throw IllegalArgumentException("snapshot name '${it.name}' does not match '${version.modelName}'")
            }
        }
    } catch (failure: Exception) {
        importFailed(player, version, failureReason(failure))
        return
    }
    try {
        importer.importModel(holder, snapshot)
    } catch (failure: Exception) {
        importFailed(player, version, failureReason(failure))
        return
    }
    player.closeInventory()
    player.sendMessage(
        Component.translatable(
            "displaymodeleditor.gui.imported",
            RebarArgument.of("modelName", version.modelName),
            RebarArgument.of("version", version.version)
        ).color(NamedTextColor.GREEN)
    )
    onImported(player, version)
}

internal fun failureReason(failure: Exception): String =
    failure.message?.takeIf { it.isNotBlank() } ?: failure.javaClass.simpleName

private fun importFailed(player: Player, version: DisplayModelVersion, reason: String) {
    player.sendMessage(
        Component.translatable(
            "displaymodeleditor.gui.import_failed",
            RebarArgument.of("modelName", version.modelName),
            RebarArgument.of("version", version.version),
            RebarArgument.of("reason", reason)
        ).color(NamedTextColor.RED)
    )
}
