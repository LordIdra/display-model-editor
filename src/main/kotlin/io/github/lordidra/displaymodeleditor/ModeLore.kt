package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.RebarArgument
import net.kyori.adventure.text.Component

object ModeLore {
    fun label(name: String): String = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun of(
        descriptionKey: String,
        instructionKeys: List<String>,
        options: List<String>,
        selected: String
    ): List<Component> = buildList {
        add(Component.translatable(descriptionKey))
        instructionKeys.forEach { add(Component.translatable(it)) }
        for (option in options) {
            val key = if (option == selected) {
                "displaymodeleditor.lore.option_selected"
            } else {
                "displaymodeleditor.lore.option"
            }
            add(Component.translatable(key, RebarArgument.of("option", option)))
        }
    }
}
