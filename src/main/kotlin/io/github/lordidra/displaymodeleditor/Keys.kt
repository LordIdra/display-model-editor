package io.github.lordidra.displaymodeleditor

import org.bukkit.NamespacedKey

object Keys {
    fun key(name: String) = NamespacedKey(DisplayModelEditor.instance, name)
}
