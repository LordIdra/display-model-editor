package io.github.lordidra.displaymodeleditor

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.UUID

private val explicitActionBarUntil = mutableMapOf<UUID, Long>()
private const val EXPLICIT_ACTION_BAR_MILLIS = 3_000L

fun Player.sendHumanizedActionBar(name: String) {
    val label = name.split('_').joinToString(" ") { ModeLore.label(it) }
    explicitActionBarUntil[uniqueId] = System.currentTimeMillis() + EXPLICIT_ACTION_BAR_MILLIS
    sendActionBar(Component.text(label))
}

internal fun Player.hasExplicitActionBarMessage(): Boolean {
    val until = explicitActionBarUntil[uniqueId] ?: return false
    if (System.currentTimeMillis() < until) return true
    explicitActionBarUntil.remove(uniqueId)
    return false
}

internal fun clearExplicitActionBarMessage(playerId: UUID) {
    explicitActionBarUntil.remove(playerId)
}

internal fun clearExplicitActionBarMessages() {
    explicitActionBarUntil.clear()
}
