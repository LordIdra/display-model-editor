package io.github.lordidra.displaymodeleditor

import java.io.File
import java.io.IOException
import java.util.Properties
import java.util.UUID

/** File-backed grid-size settings, independent of the server runtime. */
class GridSettingsStore(private val file: File) {
    private val properties = Properties()

    init {
        if (file.isFile) {
            try {
                file.inputStream().use(properties::load)
            } catch (_: IOException) {
                // A damaged settings file must not prevent the addon from starting.
            }
        }
    }

    fun size(playerId: UUID): Float? = properties.getProperty("size.$playerId")?.toFloatOrNull()

    fun sizes(): Map<UUID, Float> = properties.stringPropertyNames().mapNotNull { key ->
        if (!key.startsWith("size.")) return@mapNotNull null
        val playerId = runCatching { UUID.fromString(key.removePrefix("size.")) }.getOrNull() ?: return@mapNotNull null
        val size = properties.getProperty(key).toFloatOrNull() ?: return@mapNotNull null
        playerId to size
    }.toMap()

    fun setSize(playerId: UUID, size: Float) {
        properties.setProperty("size.$playerId", size.toString())
        save()
    }

    fun save() {
        file.parentFile.mkdirs()
        file.outputStream().use { properties.store(it, null) }
    }
}
