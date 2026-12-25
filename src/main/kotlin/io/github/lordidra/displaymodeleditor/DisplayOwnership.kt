package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.block.BlockStorage
import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import org.bukkit.Location
import org.bukkit.entity.Display

enum class DisplayOwnershipClass {
    OWNED,
    EXTERNAL,
    UNRESOLVED
}

object DisplayOwnership {
    /** Distinguishes external displays from owned displays with an unresolved creator marker. */
    fun classify(display: Display): DisplayOwnershipClass {
        val holderKey = display.persistentDataContainer.get(EntityHolderRebarBlock.blockKey)
            ?: return DisplayOwnershipClass.EXTERNAL
        return if (BlockStorage.getAs(DisplayModelCreatorBlock::class.java, holderKey) == null) {
            DisplayOwnershipClass.UNRESOLVED
        } else {
            DisplayOwnershipClass.OWNED
        }
    }

    /**
     * Returns the creator origin for owned displays or the current location for external displays.
     * Returns null when an ownership marker cannot be resolved.
     */
    fun origin(display: Display): Location? {
        val holderKey = display.persistentDataContainer.get(EntityHolderRebarBlock.blockKey)
            ?: return display.location
        val holder = BlockStorage.getAs(DisplayModelCreatorBlock::class.java, holderKey) ?: return null
        return DisplayFactory.modelOrigin(holder)
    }
}
