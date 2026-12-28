package io.github.lordidra.displaymodeleditor

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID

class GridSettingsStoreTest {
    @Test
    fun `grid size persists across store instances`() {
        val directory = Files.createTempDirectory("grid-settings-test").toFile()
        try {
            val playerId = UUID.randomUUID()
            val file = File(directory, "grid.properties")
            GridSettingsStore(file).setSize(playerId, 0.5f)

            val restored = GridSettingsStore(file)
            assertEquals(0.5f, restored.size(playerId)!!, 0.0001f)
            assertEquals(0.5f, restored.sizes().getValue(playerId), 0.0001f)
        } finally {
            directory.deleteRecursively()
        }
    }
}
