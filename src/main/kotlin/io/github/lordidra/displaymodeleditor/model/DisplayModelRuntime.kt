package io.github.lordidra.displaymodeleditor.model

import io.github.lordidra.displaymodeleditor.DisplayModelCreatorBlock

public interface DisplaySnapshotCapture {
    /**
     * Captures only `holder.heldEntities`, never a world scan or temporary displays. Resolve every mapped UUID
     * before building the result; an unloaded/missing entity, non-display, or unsupported display aborts with
     * IllegalStateException rather than being dropped. Custom keys are labels. Preserve valid display_N keys
     * and canonicalize legacy display_* and UUID keys with [DisplayHolderNaming.canonicalKeys], then sort with
     * [DisplayHolderNaming.KEY_ORDER]. Read the entity's Bukkit TRS components with
     * [TransformationSnapshot.fromTransformation], which normalizes quaternion norm and sign without changing
     * scale signs. Require [TransformationSnapshot.requireMatrixRoundTrip] against the entity matrix; never
     * guess a decomposition for sheared or singular matrices, and abort if the tolerance check fails. Capture
     * plain material/text properties and all common snapshot state. Text is plain text, not arbitrary
     * Component serialization.
     */
    public fun capture(holder: DisplayModelCreatorBlock, modelName: String): DisplayModelSnapshot
}

public interface DisplayModelRuntimeImporter {
    /**
     * Replaces the creator's current model using raw world.spawn, setTransformation(Transformation), property
     * setters, and `holder.addEntity`; builders and generated-source execution are forbidden. The origin is
     * DisplayFactory.modelOrigin(holder), and every new display is persistent.
     *
     * Validate the snapshot and resolve every old held entity first; unloaded or unsupported old entities abort
     * the import. Spawn and configure every new display before changing the old model. Any failure during this
     * phase removes all new entities and leaves old entities and mappings untouched. After all new displays
     * exist, remove every old entity, clear `heldEntities`, and call `addEntity` exactly once per snapshot
     * display with its exact holderKey. Any commit failure, including one during old-entity removal, removes
     * every old and new entity that still exists and clears all held mappings, leaving an empty model rather
     * than stale keys or a partial model. Success leaves exactly the snapshot keys mapped to the new UUIDs,
     * with no old or unregistered entities orphaned.
     */
    public fun importModel(holder: DisplayModelCreatorBlock, snapshot: DisplayModelSnapshot)
}
