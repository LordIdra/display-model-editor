package io.github.lordidra.displaymodeleditor

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayDefaultsTest {
    @Test
    fun `default scales are type specific`() {
        assertEquals(0.2f, DisplayDefaults.scale(DisplayType.ITEM), 0.0001f)
        assertEquals(0.3f, DisplayDefaults.scale(DisplayType.BLOCK), 0.0001f)
        assertEquals(0.25f, DisplayDefaults.scale(DisplayType.TEXT), 0.0001f)
    }
}
