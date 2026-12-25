package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import java.util.UUID

class TextInputWindow(private val displayId: UUID) {
    fun open(player: Player) {
        val display = Bukkit.getEntity(displayId) as? TextDisplay ?: return
        val initialText = PlainTextComponentSerializer.plainText().serialize(display.text())
        AnvilInputWindow(initialText, Component.translatable("displaymodeleditor.gui.edit_text")) { menuPlayer, value ->
            val target = Bukkit.getEntity(displayId) as? TextDisplay ?: return@AnvilInputWindow
            target.text(Component.text(value))
            EditTextMenu(displayId).open(menuPlayer)
        }.open(player)
    }
}
