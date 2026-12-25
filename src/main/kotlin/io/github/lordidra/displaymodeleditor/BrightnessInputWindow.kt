package io.github.lordidra.displaymodeleditor

import org.bukkit.Bukkit
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import java.util.UUID

class BrightnessInputWindow(private val displayId: UUID) {
    fun open(player: Player) {
        val display = Bukkit.getEntity(displayId) as? Display ?: return
        val initialBrightness = display.brightness?.blockLight ?: 0
        AnvilInputWindow(
            initialText = initialBrightness.toString(),
            title = "Brightness",
            validator = { value -> value.toIntOrNull()?.let { it in 0..15 } == true },
            onConfirm = { menuPlayer, value ->
                val target = Bukkit.getEntity(displayId) as? Display ?: return@AnvilInputWindow
                val brightness = value.toInt()
                target.brightness = Display.Brightness(brightness, brightness)
                menuPlayer.closeInventory()
            }
        ).open(player)
    }
}
