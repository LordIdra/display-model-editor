package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.DisplayHolderNaming
import io.github.pylonmc.rebar.block.BlockStorage
import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import org.bukkit.entity.Display
import org.bukkit.persistence.PersistentDataType
import java.util.UUID

fun isValidCustomLabel(label: String): Boolean = DisplayHolderNaming.isValidLabel(label)

fun Display.labelOwner(): DisplayModelCreatorBlock? {
    val position = persistentDataContainer.get(EntityHolderRebarBlock.blockKey) ?: return null
    return BlockStorage.getAs(DisplayModelCreatorBlock::class.java, position)
}

fun Display.customLabel(): String? {
    val owner = labelOwner()
    if (owner != null) {
        val entities = owner.heldEntities
        return ownedKey(entities)?.takeIf(::isValidCustomLabel)
    }
    if (DisplayOwnership.classify(this) != DisplayOwnershipClass.EXTERNAL) return null
    return persistentDataContainer.get(Keys.EXTERNAL_LABEL_KEY, PersistentDataType.STRING)
        ?.takeIf(::isValidCustomLabel)
}

fun Display.canSetCustomLabel(label: String): Boolean {
    if (!isValidCustomLabel(label)) return false
    val owner = labelOwner()
    if (owner == null) return DisplayOwnership.classify(this) == DisplayOwnershipClass.EXTERNAL
    val entities = owner.heldEntities
    val sourceKey = ownedKey(entities) ?: return false
    return sourceKey == label || entities[label] == null
}

fun Display.setCustomLabel(label: String): Boolean {
    if (!canSetCustomLabel(label)) return false
    val owner = labelOwner()
    if (owner == null) {
        if (DisplayOwnership.classify(this) != DisplayOwnershipClass.EXTERNAL) return false
        persistentDataContainer.set(Keys.EXTERNAL_LABEL_KEY, PersistentDataType.STRING, label)
        return true
    }
    val entities = owner.heldEntities
    val sourceKey = ownedKey(entities) ?: return false
    if (sourceKey == label) return true
    if (!isValidCustomLabel(label) || entities[label] != null) return false
    owner.addEntity(label, this)
    entities.remove(sourceKey)
    return true
}

fun Display.clearCustomLabel(): Boolean {
    val owner = labelOwner()
    if (owner == null) {
        if (DisplayOwnership.classify(this) != DisplayOwnershipClass.EXTERNAL) return false
        persistentDataContainer.remove(Keys.EXTERNAL_LABEL_KEY)
        return true
    }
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
