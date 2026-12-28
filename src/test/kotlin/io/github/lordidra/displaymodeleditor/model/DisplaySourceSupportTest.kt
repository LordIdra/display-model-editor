package io.github.lordidra.displaymodeleditor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplaySourceSupportTest {
    @Test
    fun `floats round artifacts and trim zeros`() {
        assertEquals("0.3f", DisplaySourceSupport.float(0.29999924f))
        assertEquals("-0.3f", DisplaySourceSupport.float(-0.29999542f))
        assertEquals("0.70711f", DisplaySourceSupport.float(0.70710677f))
        assertEquals("1f", DisplaySourceSupport.float(1.0f))
    }

    @Test
    fun `transformations use XYZ rotations and omit noops`() {
        val transformation = TransformationSnapshot(
            Vector3Snapshot(0.0f, 0.0f, 0.0f),
            QuaternionSnapshot(0.0f, 0.70710677f, 0.0f, 0.70710677f),
            Vector3Snapshot(1.0f, 1.0f, 1.0f),
            QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f)
        )
        val source = DisplaySourceSupport.transformation(
            transformation,
            DisplayModelSourceLanguage.JAVA
        )
        assertTrue(source.contains(".rotate(new Vector3f"))
        assertFalse(source.contains(".translate("))
        assertFalse(source.contains(".scale("))
        assertFalse(source.contains("Quaternionf"))
        assertTrue(source.contains(".lookAlong(facing)"))
        assertTrue(source.contains("\n    .rotate"))
        assertFalse(source.contains("buildFor"))
    }

    @Test
    fun `identity transformation is omitted`() {
        val transformation = TransformationSnapshot(
            Vector3Snapshot(0.0f, 0.0f, 0.0f),
            QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f),
            Vector3Snapshot(1.0f, 1.0f, 1.0f),
            QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f)
        )
        assertEquals(
            "",
            DisplaySourceSupport.transformation(
                transformation,
                DisplayModelSourceLanguage.KOTLIN
            )
        )
    }
}
