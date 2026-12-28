package io.github.lordidra.displaymodeleditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridSizeInputWindowTest {
    @Test
    fun `accepts finite positive custom sizes`() {
        assertEquals(0.25f, GridSizeInputWindow.parseSize("0.25")!!, 0.0001f)
        assertEquals(2.0f, GridSizeInputWindow.parseSize("2")!!, 0.0001f)
        assertEquals(0.01f, GridSizeInputWindow.parseSize("1e-2")!!, 0.0001f)
    }

    @Test
    fun `rejects invalid custom sizes`() {
        assertNull(GridSizeInputWindow.parseSize("0"))
        assertNull(GridSizeInputWindow.parseSize("-1"))
        assertNull(GridSizeInputWindow.parseSize("NaN"))
        assertNull(GridSizeInputWindow.parseSize("Infinity"))
        assertNull(GridSizeInputWindow.parseSize("abc"))
        assertNull(GridSizeInputWindow.parseSize(""))
    }
}
