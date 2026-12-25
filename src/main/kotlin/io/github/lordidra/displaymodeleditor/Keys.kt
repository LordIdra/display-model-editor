package io.github.lordidra.displaymodeleditor

import org.bukkit.NamespacedKey

object Keys {
    val EXTERNAL_LABEL_KEY by lazy { key("external_label") }

    fun key(name: String) = NamespacedKey(DisplayModelEditor.instance, name)
}
