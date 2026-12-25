package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.RebarArgument
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.UUID

private val explicitActionBarUntil = mutableMapOf<UUID, Long>()
private const val EXPLICIT_ACTION_BAR_MILLIS = 3_000L

fun Player.sendHumanizedActionBar(name: String) {
    val component = when {
        name == "GRID_ENABLED" -> Component.translatable("displaymodeleditor.action_bar.grid_enabled")
        name == "GRID_DISABLED" -> Component.translatable("displaymodeleditor.action_bar.grid_disabled")
        name.startsWith("GRID_SIZE_") -> Component.translatable(
            "displaymodeleditor.action_bar.grid_size",
            RebarArgument.of("size", name.removePrefix("GRID_SIZE_"))
        )
        name == "ITEM_DISPLAY" -> ModeLore.option("ITEM_DISPLAY")
        name == "BLOCK_DISPLAY" -> ModeLore.option("BLOCK_DISPLAY")
        name == "TEXT_DISPLAY" -> ModeLore.option("TEXT_DISPLAY")
        ModeLore.isTranslatedIdentifier(name) -> ModeLore.legacyOption(name)
        else -> Component.text(name.split('_').joinToString(" ") { ModeLore.label(it) })
    }
    sendHumanizedActionBar(component)
}

fun Player.sendHumanizedActionBar(component: Component) {
    explicitActionBarUntil[uniqueId] = System.currentTimeMillis() + EXPLICIT_ACTION_BAR_MILLIS
    sendActionBar(component)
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
