package io.github.lordidra.displaymodeleditor

import org.bukkit.DyeColor
import org.bukkit.Material
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.ItemStack

fun Display.applyMaterial(material: Material) {
    when (this) {
        is ItemDisplay -> setItemStack(ItemStack.of(material))
        is BlockDisplay -> setBlock(material.createBlockData())
    }
}

fun Display.currentMaterial(): Material? = when (this) {
    is ItemDisplay -> itemStack.type
    is BlockDisplay -> block.material
    else -> null
}

fun stainedGlass(material: Material): Material {
    val color = DyeColor.entries.firstOrNull { material.name.startsWith("${it.name}_") } ?: DyeColor.WHITE
    return Material.valueOf("${color.name}_STAINED_GLASS")
}
