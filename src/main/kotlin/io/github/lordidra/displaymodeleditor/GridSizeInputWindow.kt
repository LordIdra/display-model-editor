package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.RebarArgument
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

class GridSizeInputWindow {
    fun open(player: Player) {
        val currentSize = DisplayModelEditor.gridManager.size(player)
        AnvilInputWindow(
            initialText = currentSize.toString(),
            title = Component.translatable("displaymodeleditor.gui.grid_size"),
            validator = { parseSize(it) != null },
            invalidMessage = Component.translatable("displaymodeleditor.gui.grid_size_invalid"),
            onCancel = { GridSizeMenu().open(it) },
            onConfirm = { menuPlayer, value ->
                val size = parseSize(value) ?: return@AnvilInputWindow
                DisplayModelEditor.gridManager.setSize(menuPlayer, size)
                DisplayModelEditor.gridManager.setEnabled(menuPlayer, true)
                menuPlayer.sendHumanizedActionBar(
                    Component.translatable(
                        "displaymodeleditor.action_bar.grid_size",
                        RebarArgument.of("size", size)
                    )
                )
                menuPlayer.closeInventory()
            }
        ).open(player)
    }

    companion object {
        @JvmStatic
        fun parseSize(value: String): Float? = value.toFloatOrNull()?.takeIf { it.isFinite() && it > 0.0f }
    }
}
