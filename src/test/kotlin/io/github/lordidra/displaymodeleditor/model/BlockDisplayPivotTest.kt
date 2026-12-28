package io.github.lordidra.displaymodeleditor.model

import io.github.pylonmc.rebar.entity.display.transform.TransformBuilder
import org.joml.Vector3f
import org.junit.Assert.assertEquals
import org.junit.Test

class BlockDisplayPivotTest {
    @Test
    fun `appended center cancels Rebar block pivot adjustment`() {
        val expected = builder().build()
        val actual = builder()
            .translate(Vector3f(0.5f, 0.5f, 0.5f))
            .buildForBlockDisplay()

        for (column in 0..3) {
            for (row in 0..3) {
                assertEquals(expected.get(column, row), actual.get(column, row), 0.0001f)
            }
        }
    }

    private fun builder() = TransformBuilder()
        .lookAlong(Vector3f(1.0f, 0.0f, 0.0f))
        .translate(Vector3f(1.0f, 2.0f, 3.0f))
        .rotate(Vector3f(0.3f, 0.4f, 0.5f))
        .scale(Vector3f(2.0f, 4.0f, 6.0f))
        .rotate(Vector3f(0.1f, 0.2f, 0.3f))
}
