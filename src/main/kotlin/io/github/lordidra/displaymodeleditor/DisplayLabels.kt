package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.DisplayHolderNaming
import io.github.pylonmc.rebar.block.BlockStorage
import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import org.bukkit.entity.Display
import java.util.UUID

fun isValidCustomLabel(label: String): Boolean = DisplayHolderNaming.isValidLabel(label)

fun Display.labelOwner(): DisplayModelCreatorBlock? {
    val position = persistentDataContainer.get(EntityHolderRebarBlock.blockKey) ?: return null
    return BlockStorage.getAs(DisplayModelCreatorBlock::class.java, position)
}

fun Display.customLabel(): String? {
    val entities = labelOwner()?.heldEntities ?: return null
    return ownedKey(entities)?.takeIf(::isValidCustomLabel)
}

fun Display.canSetCustomLabel(label: String): Boolean {
    if (!isValidCustomLabel(label)) return false
    val entities = labelOwner()?.heldEntities ?: return false
    val sourceKey = ownedKey(entities) ?: return false
    return sourceKey == label || entities[label] == null
}

fun Display.setCustomLabel(label: String): Boolean {
    if (!canSetCustomLabel(label)) return false
    val owner = labelOwner() ?: return false
    val entities = owner.heldEntities
    val sourceKey = ownedKey(entities) ?: return false
    if (sourceKey == label) return true
    if (!isValidCustomLabel(label) || entities[label] != null) return false
    owner.addEntity(label, this)
    entities.remove(sourceKey)
    return true
}

fun Display.clearCustomLabel(): Boolean {
    val owner = labelOwner() ?: return false
    val entities = owner.heldEntities
    val sourceKey = ownedKey(entities) ?: return false
    if (DisplayHolderNaming.fallbackNumber(sourceKey) != null) return true
    val fallback = runCatching { DisplayHolderNaming.nextFallbackKey(entities.keys) }.getOrNull() ?: return false
    if (entities[fallback] != null) return false
    owner.addEntity(fallback, this)
    entities.remove(sourceKey)
    return true
}

private fun Display.ownedKey(entities: Map<String, UUID>): String? =
    entities.entries.singleOrNull { it.value == uniqueId }?.key
