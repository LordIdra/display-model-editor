package io.github.lordidra.displaymodeleditor.model

/** Implemented independently for Java and Kotlin; render returns a constructor-body fragment. */
public interface DisplayModelSourceRenderer {
    public val language: DisplayModelSourceLanguage

    /**
     * Returns `<name>_<version>.<ext>` content with [DisplayModelSourceCodec.embed] as its first line.
     * Apart from that comment, output contains only builder/property statements and direct `addEntity` calls intended
     * for direct paste into an entity-holder constructor. Package/import/type/method declarations, wrapper classes/objects,
     * `install` methods, and control flow are forbidden. The file is deliberately a fragment, not an independently
     * compilable compilation unit.
     *
     * Statements declare `Location origin = ...` in Java and `val origin = ...` in Kotlin without removing or clearing
     * existing held entities. Translation components are emitted unchanged. No imports are
     * emitted. Display creation is inlined into `addEntity`, with no display local variables. Displays use inbuilt item/block/text builders and pass `TransformBuilder` directly to `transformation`
     * without calling `buildFor…`. Spawned defaults are omitted, including persistent, default materials, billboard,
     * alignment, brightness, glow, and background values. Block billboard is the sole raw Bukkit assignment because
     * Rebar's block builder has no billboard method. Each display is registered as `addEntity(<exact holderKey>, <inline display>)`. Render every float as `Float.toString()` plus `f`;
     * escape every value-derived string with [DisplayModelSourceStrings]. Fragments only add entities; replacement
     * belongs to the runtime importer.
     */
    public fun render(snapshot: DisplayModelSnapshot, version: Int): String
}
