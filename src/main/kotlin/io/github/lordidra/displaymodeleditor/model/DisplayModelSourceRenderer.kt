package io.github.lordidra.displaymodeleditor.model

/** Implemented independently for Java and Kotlin; render returns a constructor-body fragment. */
public interface DisplayModelSourceRenderer {
    public val language: DisplayModelSourceLanguage

    /**
     * Returns `<name>_<version>.<ext>` content with [DisplayModelSourceCodec.embed] as its first line.
     * Apart from that comment, output contains only local display variable declarations, builder/property
     * statements, and `holder.addEntity` calls intended for direct paste into an entity-holder constructor.
     * Package/import/type/method declarations, wrapper classes/objects, `install` methods, and control flow
     * are forbidden. The file is deliberately a fragment, not an independently compilable compilation unit.
     *
     * Statements assume `holder: EntityHolderRebarBlock` and `origin: Location` are already in scope. External
     * types are fully qualified, so no imports are emitted or required. The positive `version` is the allocated
     * file version; it must not produce a declaration or wrapper. Java declares each display as
     * `Type display_N = new Builder()...build(origin);`; Kotlin uses
     * `val display_N = Builder()...build(origin)`. Each display uses ItemDisplayBuilder, BlockDisplayBuilder,
     * or TextDisplayBuilder, is persistent, and is registered as
     * `holder.addEntity(<exact holderKey>, display_N)`. Variable `display_N` uses the one-based canonical
     * snapshot index, never a label. Transformations are direct `Transformation` values in
     * translation/leftRotation/scale/rightRotation order. All common and type-specific snapshot properties
     * are applied, including null resets. Render every float as `Float.toString()` plus `f`; escape every
     * value-derived string with [DisplayModelSourceStrings]. Fragments only add entities; replacement belongs
     * to the runtime importer.
     */
    public fun render(snapshot: DisplayModelSnapshot, version: Int): String
}
