package io.github.lordidra.displaymodeleditor.model

import io.github.pylonmc.rebar.entity.display.transform.TransformBuilder
import org.joml.Vector3f
import org.junit.Assert.assertEquals
import org.junit.Test

class Display2ScaleTest {
    @Test
    fun `display 2 builder scale matches snapshot scale`() {
        val snapshotScale = Vector3Snapshot(1.6f, 1.6f, 2.2f)
        val matrix = TransformBuilder()
            .lookAlong(Vector3f(0.0f, 0.0f, 1.0f))
            .translate(Vector3f(0.0f, -0.6f, 0.0f))
            .scale(Vector3f(snapshotScale.x, snapshotScale.y, snapshotScale.z))
            .buildForItemDisplay()
        val scale = matrix.getScale(Vector3f())

        assertEquals(snapshotScale.x, scale.x, 0.0001f)
        assertEquals(snapshotScale.y, scale.y, 0.0001f)
        assertEquals(snapshotScale.z, scale.z, 0.0001f)
    }
}
