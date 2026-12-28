package io.github.lordidra.displaymodeleditor

import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay

object DisplayDuplicator {
    /** Duplicates a display in place and registers the copy with the same creator. */
    @JvmStatic
    fun duplicate(display: Display, holder: DisplayModelCreatorBlock?): Display {
        val copy = when (display) {
            is ItemDisplay -> display.world.spawn(display.location, ItemDisplay::class.java)
            is BlockDisplay -> display.world.spawn(display.location, BlockDisplay::class.java)
            is TextDisplay -> display.world.spawn(display.location, TextDisplay::class.java)
            else -> throw IllegalArgumentException("Unsupported display type")
        }
        try {
            copy.isPersistent = display.isPersistent
            copy.transformation = TransformationUpdates.copyTransformation(display.transformation)
            copy.billboard = display.billboard
            copy.brightness = display.brightness
            copy.glowColorOverride = display.glowColorOverride
            copy.isGlowing = display.isGlowing
            when (display) {
                is ItemDisplay -> {
                    val target = copy as ItemDisplay
                    target.setItemStack(display.itemStack.clone())
                    target.itemDisplayTransform = display.itemDisplayTransform
                }
                is BlockDisplay -> {
                    val target = copy as BlockDisplay
                    target.block = display.block.clone()
                }
                is TextDisplay -> {
                    val target = copy as TextDisplay
                    target.text(display.text())
                    target.alignment = display.alignment
                    target.backgroundColor = display.backgroundColor
                }
            }
            if (holder != null) {
                holder.addEntity("display_${copy.uniqueId}", copy)
            }
            display.customLabel()?.let { copy.setCustomLabel(it) }
            return copy
        } catch (failure: Throwable) {
            copy.remove()
            throw failure
        }
    }
}
