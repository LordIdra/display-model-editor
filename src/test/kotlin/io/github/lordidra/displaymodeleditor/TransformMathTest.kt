package io.github.lordidra.displaymodeleditor

import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransformMathTest {
    @Test
    fun `snapScalar rounds in both directions`() {
        assertEquals(0.5f, TransformMath.snapScalar(0.26f, 0.5f), 0.0001f)
        assertEquals(-0.5f, TransformMath.snapScalar(-0.26f, 0.5f), 0.0001f)
    }

    @Test
    fun `snapScale preserves sign and avoids zero`() {
        assertEquals(0.5f, TransformMath.snapScale(0.26f, 0.5f), 0.0001f)
        assertEquals(-0.5f, TransformMath.snapScale(-0.26f, 0.5f), 0.0001f)
        assertEquals(0.5f, TransformMath.snapScale(0.01f, 0.5f), 0.0001f)
        assertEquals(-0.5f, TransformMath.snapScale(-0.01f, 0.5f), 0.0001f)
    }

    @Test
    fun `absolute local scale uses cursor position and base size`() {
        assertEquals(1.0f, TransformMath.absoluteScale(0.8f, 1.0f), 0.0001f)
        assertEquals(2.0f, TransformMath.absoluteScale(1.6f, 1.0f), 0.0001f)
        assertEquals(0.5f, TransformMath.absoluteScale(0.4f, 1.0f), 0.0001f)
    }

    @Test
    fun `global factor reaches the same absolute world size`() {
        assertEquals(1.0f, TransformMath.globalScaleFactor(1.6f, 2.0f, 2.0f), 0.0001f)
        assertEquals(0.5f, TransformMath.globalScaleFactor(1.6f, 4.0f, 4.0f), 0.0001f)
        assertEquals(2.0f, TransformMath.globalScaleFactor(3.2f, 2.0f, 2.0f), 0.0001f)
    }

    @Test
    fun `invalid base size falls back to minimum scale`() {
        assertEquals(
            TransformMath.MIN_SCALE,
            TransformMath.absoluteScale(1.0f, 0.0f),
            0.0001f
        )
    }

    @Test
    fun `closest axis point is projected without a server`() {
        val result = TransformMath.closestAxisScalar(
            Vector3f(2.0f, 0.0f, 5.0f),
            Vector3f(0.0f, 0.0f, -1.0f),
            Vector3f(),
            Vector3f(1.0f, 0.0f, 0.0f),
            5.0f
        )
        assertEquals(2.0f, result!!, 0.0001f)
    }

    @Test
    fun `uncapped projection preserves negative axis coordinates`() {
        val result = TransformMath.closestAxisScalar(
            Vector3f(-2.0f, 0.0f, 5.0f),
            Vector3f(0.0f, 0.0f, -1.0f),
            Vector3f(),
            Vector3f(1.0f, 0.0f, 0.0f),
            null
        )
        assertEquals(-2.0f, result!!, 0.0001f)
    }

    @Test
    fun `local ring basis starts at the reference cardinal direction`() {
        val basis = TransformMath.basisFromReference(
            Vector3f(0.0f, 1.0f, 0.0f),
            Vector3f(0.0f, 0.0f, -1.0f)
        )!!
        assertEquals(0.0f, basis.u.x, 0.0001f)
        assertEquals(0.0f, basis.u.y, 0.0001f)
        assertEquals(-1.0f, basis.u.z, 0.0001f)
        assertEquals(-1.0f, basis.v.x, 0.0001f)
        assertEquals(0.0f, basis.u.dot(basis.v), 0.0001f)
    }

    @Test
    fun `quaternion continuity avoids sign flips`() {
        val current = Quaternionf()
        val next = Quaternionf(0.0f, 0.0f, 0.0f, -1.0f)
        val result = TransformMath.continuousQuaternion(current, next)
        assertEquals(1.0f, result.w, 0.0001f)
    }

    @Test
    fun `matrix edge rotation preserves display roll`() {
        val matrix = Matrix4f().rotateY(Math.PI.toFloat() / 2.0f)
        val rotation = TransformMath.rotationFromMatrixAndLocalDirection(
            matrix,
            Vector3f(1.0f, 0.0f, 0.0f)
        )!!
        val edgeDirection = Vector3f(0.0f, 1.0f, 0.0f).rotate(rotation)
        val faceDirection = Vector3f(0.0f, 0.0f, 1.0f).rotate(rotation)
        assertEquals(0.0f, edgeDirection.x, 0.0001f)
        assertEquals(0.0f, edgeDirection.y, 0.0001f)
        assertEquals(-1.0f, edgeDirection.z, 0.0001f)
        assertEquals(1.0f, faceDirection.x, 0.0001f)
        assertEquals(0.0f, faceDirection.y, 0.0001f)
        assertEquals(0.0f, faceDirection.z, 0.0001f)
    }

    @Test
    fun `scaled edge rotation keeps transformed direction`() {
        val matrix = Matrix4f()
            .rotateY(Math.PI.toFloat() / 2.0f)
            .scale(Vector3f(2.0f, 1.0f, 1.0f))
        val localDirection = Vector3f(1.0f, 0.0f, 0.0f)
        val rotation = TransformMath.rotationFromMatrixAndLocalDirection(matrix, localDirection)!!
        val actual = Vector3f(0.0f, 1.0f, 0.0f).rotate(rotation).normalize()
        val expected = Vector3f(localDirection).mulDirection(matrix).normalize()
        assertEquals(expected.x, actual.x, 0.0001f)
        assertEquals(expected.y, actual.y, 0.0001f)
        assertEquals(expected.z, actual.z, 0.0001f)
    }

    @Test
    fun `ring intersection uses cursor position instead of view direction`() {
        val result = TransformMath.rotationAngle(
            Vector3f(1.0f, 0.0f, 5.0f),
            Vector3f(0.0f, 0.0f, -1.0f),
            Vector3f(),
            Vector3f(0.0f, 1.0f, 0.0f),
            Vector3f(1.0f, 0.0f, 0.0f),
            Vector3f(0.0f, 0.0f, 1.0f),
            2.0f
        )!!
        assertEquals(Math.PI / 3.0, result.value.toDouble(), 0.0001)
    }

    @Test
    fun `center line keeps direction fallback without flipping`() {
        val result = TransformMath.rotationAngle(
            Vector3f(0.0f, 0.0f, 5.0f),
            Vector3f(0.0f, 0.0f, -1.0f),
            Vector3f(),
            Vector3f(0.0f, 1.0f, 0.0f),
            Vector3f(0.0f, 0.0f, -1.0f),
            Vector3f(-1.0f, 0.0f, 0.0f),
            1.0f
        )!!
        assertEquals(0.0f, result.value, 0.0001f)
    }

    @Test
    fun `parallel rays have no unique closest axis point`() {
        assertNull(
            TransformMath.closestAxisScalar(
                Vector3f(),
                Vector3f(1.0f, 0.0f, 0.0f),
                Vector3f(),
                Vector3f(1.0f, 0.0f, 0.0f),
                5.0f
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `invalid grid size is rejected`() {
        TransformMath.snapScalar(1.0f, 0.0f)
    }
}
