package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

fun Player.sendHumanizedActionBar(name: String) {
    val label = name.split('_').joinToString(" ") { ModeLore.label(it) }
    sendActionBar(Component.text(label))
}
