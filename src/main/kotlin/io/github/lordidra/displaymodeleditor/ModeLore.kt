package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.RebarArgument
import net.kyori.adventure.text.Component
import java.util.Locale

object ModeLore {
    private const val OPTION_PREFIX = "displaymodeleditor.option."

    private val translatedIdentifiers = setOf(
        "GLOBAL", "LOCAL",
        "ITEM", "BLOCK", "TEXT", "ITEM_DISPLAY", "BLOCK_DISPLAY", "TEXT_DISPLAY",
        "LEFT", "CENTER", "RIGHT",
        "FIXED", "VERTICAL", "HORIZONTAL",
        "JAVA", "KOTLIN", "NONE", "CUSTOM",
        "WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
        "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"
    )

    /** Retained for callers that still supply display strings. */
    fun label(name: String): String = name.lowercase(Locale.ROOT).replace('_', ' ')
        .replaceFirstChar { it.uppercase(Locale.ROOT) }

    fun option(identifier: String): Component =
        Component.translatable(OPTION_PREFIX + identifier.lowercase(Locale.ROOT).replace(' ', '_'))

    fun option(identifier: Enum<*>): Component = option(identifier.name)

    fun ofComponents(
        descriptionKey: String,
        instructionKeys: List<String> = emptyList(),
        options: List<Component> = emptyList(),
        selected: Component = Component.empty(),
        cyclic: Boolean = true
    ): List<Component> = buildList {
        add(Component.translatable(descriptionKey))
        instructionKeys.forEach { add(Component.translatable(it)) }
        for (option in options) {
            if (!cyclic) {
                add(option)
                continue
            }
            val key = if (option == selected) {
                "displaymodeleditor.lore.option_selected"
            } else {
                "displaymodeleditor.lore.option"
            }
            add(Component.translatable(key, RebarArgument.of("option", option)))
        }
    }

    /** Compatibility entry point for the original String-based lore API. */
    fun of(
        descriptionKey: String,
        instructionKeys: List<String> = emptyList(),
        options: List<String> = emptyList(),
        selected: String = ""
    ): List<Component> = ofComponents(
        descriptionKey,
        instructionKeys,
        options.map(::legacyOption),
        legacyOption(selected)
    )

    internal fun isTranslatedIdentifier(value: String): Boolean =
        value.uppercase(Locale.ROOT).replace(' ', '_') in translatedIdentifiers

    internal fun legacyOption(value: String): Component =
        if (isTranslatedIdentifier(value)) option(value) else Component.text(value)
}
