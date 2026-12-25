package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.block.BlockStorage
import io.github.pylonmc.rebar.block.PhantomBlock
import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import io.github.pylonmc.rebar.util.position.BlockPosition
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.entity.Display

enum class DisplayOwnershipClass {
    OWNED,
    EXTERNAL,
    UNRESOLVED
}

object DisplayOwnership {
    /** Distinguishes creator-owned displays, other Rebar holders, and unresolved markers. */
    fun classify(display: Display): DisplayOwnershipClass {
        val holderKey = display.persistentDataContainer.get(EntityHolderRebarBlock.blockKey)
            ?: return DisplayOwnershipClass.EXTERNAL
        return when (val holder = holder(holderKey)) {
            is DisplayModelCreatorBlock -> DisplayOwnershipClass.OWNED
            null -> DisplayOwnershipClass.UNRESOLVED
            else -> DisplayOwnershipClass.EXTERNAL
        }
    }

    /**
     * Returns the creator origin for owned displays or the current location for external displays.
     * Returns null when an ownership marker cannot be resolved.
     */
    fun origin(display: Display): Location? {
        val holderKey = display.persistentDataContainer.get(EntityHolderRebarBlock.blockKey)
            ?: return display.location
        return when (val holder = holder(holderKey)) {
            is DisplayModelCreatorBlock -> DisplayFactory.modelOrigin(holder)
            null -> null
            else -> display.location
        }
    }

    fun creator(block: Block): DisplayModelCreatorBlock? = creator(BlockPosition(block))

    /** Returns the creator at a loaded holder position, if present. */
    fun creator(holderKey: BlockPosition): DisplayModelCreatorBlock? =
        holder(holderKey) as? DisplayModelCreatorBlock

    internal fun holder(holderKey: BlockPosition) =
        if (holderKey.isChunkLoaded) {
            BlockStorage.get(holderKey)?.takeUnless { it is PhantomBlock }
        } else null
}
