package io.github.lordidra.displaymodeleditor.model

/** Stores constructor-body fragments only below [DisplayModelPaths.ROOT], never the plugin data folder. */
public interface DisplayModelRepository {
    /** Safe model names with at least one valid version, sorted lexically. */
    public fun listModels(): List<String>

    /** Direct, non-symlink .java/.kt files only, sorted by numeric version and then JAVA before KOTLIN. */
    public fun listVersions(modelName: String): List<DisplayModelVersion>

    public fun latest(modelName: String): DisplayModelVersion?

    /** One plus the greatest version across both languages, or 1; never derived from lexical file order. */
    public fun nextVersion(modelName: String): Int

    /** Extracts the embedded snapshot without compiling or parsing the fragment; its name must match the path. */
    public fun read(version: DisplayModelVersion): DisplayModelSnapshot

    /**
     * Allocates [nextVersion], renders the constructor-body fragment, verifies that its embedded snapshot
     * round-trips, and creates `<root>/<name>/<name>_<version>.<ext>` with CREATE_NEW. Existing files are
     * never overwritten.
     */
    public fun save(snapshot: DisplayModelSnapshot, renderer: DisplayModelSourceRenderer): DisplayModelVersion
}
