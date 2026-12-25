package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import java.util.UUID

class TextBackgroundColorWindow(private val displayId: UUID) {
    fun open(player: Player) {
        if (Bukkit.getEntity(displayId) !is TextDisplay) return
        ColorPickerWindow(Component.translatable("displaymodeleditor.gui.text_background_color")) { menuPlayer, color ->
            val display = Bukkit.getEntity(displayId) as? TextDisplay ?: return@ColorPickerWindow
            display.setBackgroundColor(color.color)
            EditTextMenu(displayId).open(menuPlayer)
        }.open(player)
    }
}
