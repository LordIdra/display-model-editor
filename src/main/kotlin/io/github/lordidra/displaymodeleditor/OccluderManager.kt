package io.github.lordidra.displaymodeleditor

import org.bukkit.block.Block
import org.bukkit.block.data.BlockData

class OccluderManager {
    private data class Entry(
        val original: BlockData,
        val temporary: BlockData,
        val owners: MutableSet<String>
    )

    private val entries = mutableMapOf<Block, Entry>()
    private val desiredByOwner = mutableMapOf<String, Set<Block>>()

    fun update(owner: String, desired: Set<Block>) {
        val previous = desiredByOwner[owner].orEmpty()
        desiredByOwner[owner] = desired
        (previous - desired).forEach { release(owner, it) }
        (desired - previous).forEach { acquire(owner, it) }
    }

    fun clear(owner: String) {
        update(owner, emptySet())
        desiredByOwner.remove(owner)
    }

    fun clearAll() {
        entries.forEach { (block, entry) ->
            if (block.blockData == entry.temporary) block.blockData = entry.original
        }
        entries.clear()
        desiredByOwner.clear()
    }

    private fun acquire(owner: String, block: Block) {
        val existing = entries[block]
        if (existing != null) {
            existing.owners.add(owner)
            block.blockData = existing.temporary
            return
        }
        val original = block.blockData.clone()
        val temporary = stainedGlass(block.type).createBlockData()
        entries[block] = Entry(original, temporary, mutableSetOf(owner))
        block.blockData = temporary
    }

    private fun release(owner: String, block: Block) {
        val entry = entries[block] ?: return
        entry.owners.remove(owner)
        if (entry.owners.isNotEmpty()) return
        entries.remove(block)
        if (block.blockData == entry.temporary) block.blockData = entry.original
    }
}
