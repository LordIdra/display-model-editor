package io.github.lordidra.displaymodeleditor

import org.joml.AxisAngle4f
import org.joml.Matrix3f
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector2f
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.atan2
import kotlin.math.sqrt

/** Pure transformation math shared by the editors and server-independent tests. */
object TransformMath {
    const val HANDLE_DISTANCE: Float = 0.8f
    const val MIN_HANDLE_LENGTH: Float = 0.35f
    const val MIN_SCALE: Float = 0.01f
    const val MAX_SCALE: Float = 100.0f

    @JvmStatic
    fun snapScalar(value: Float, size: Float): Float {
        require(value.isFinite()) { "Grid value must be finite" }
        require(size.isFinite() && size > 0.0f) { "Grid size must be positive and finite" }
        return (round(value.toDouble() / size.toDouble()) * size.toDouble()).toFloat()
    }

    @JvmStatic
    fun snapScale(component: Float, size: Float): Float {
        if (!component.isFinite() || component == 0.0f || !size.isFinite() || size <= 0.0f) {
            return component
        }
        val snapped = snapScalar(component, size)
        val sameSign = (snapped < 0.0f) == (component < 0.0f)
        if (snapped.isFinite() && snapped != 0.0f && sameSign) return snapped
        if (!snapped.isFinite()) {
            return if (component < 0.0f) -Float.MAX_VALUE else Float.MAX_VALUE
        }
        return if (component < 0.0f) -size else size
    }

    /** Computes an absolute local scale from the cursor's axis position and display base size. */
    @JvmStatic
    fun absoluteScale(cursorScalar: Float, baseSize: Float): Float {
        if (!cursorScalar.isFinite() || !baseSize.isFinite() || baseSize <= 0.0f) return MIN_SCALE
        return (cursorScalar / (baseSize * HANDLE_DISTANCE)).coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /** Computes the matrix factor needed to reach an absolute world-space scale target. */
    @JvmStatic
    fun globalScaleFactor(cursorScalar: Float, initialWorldSize: Float, initialScale: Float): Float {
        if (!cursorScalar.isFinite() || !initialWorldSize.isFinite() || initialWorldSize <= 0.0f) return 1.0f
        val targetWorldSize = (cursorScalar / HANDLE_DISTANCE).coerceIn(MIN_SCALE, MAX_SCALE)
        val magnitude = kotlin.math.abs(initialScale).coerceAtLeast(MIN_SCALE)
        val minFactor = MIN_SCALE / magnitude
        val maxFactor = MAX_SCALE / magnitude
        val factor = (targetWorldSize / initialWorldSize).coerceIn(minFactor, maxFactor)
        return if (factor.isFinite() && factor > 0.0f) factor else minFactor
    }

    /** Composes the display's matrix rotation with a local edge alignment. */
    @JvmStatic
    fun rotationFromMatrix(matrix: Matrix4f): Quaternionf =
        Quaternionf(matrix.getRotation(AxisAngle4f()))

    @JvmStatic
    fun rotationFromMatrixAndLocalDirection(matrix: Matrix4f, localDirection: Vector3f): Quaternionf? {
        if (!localDirection.isFinite() || localDirection.lengthSquared() <= 0.000001f) return null
        val displayRotation = rotationFromMatrix(matrix)
        val localAlignment = Quaternionf().rotationTo(
            Vector3f(0.0f, 1.0f, 0.0f),
            localDirection.normalize()
        )
        val candidate = displayRotation.mul(localAlignment)
        val worldDirection = Vector3f(localDirection).mulDirection(matrix).normalize()
        val candidateX = Vector3f(1.0f, 0.0f, 0.0f).rotate(candidate)
        val x = Vector3f(candidateX).sub(Vector3f(worldDirection).mul(candidateX.dot(worldDirection)))
        if (!x.isFinite() || x.lengthSquared() <= 0.000001f) return candidate
        x.normalize()
        val z = Vector3f(x).cross(worldDirection).normalize()
        val basis = Matrix3f()
            .setColumn(0, x)
            .setColumn(1, worldDirection)
            .setColumn(2, z)
        return basis.getNormalizedRotation(Quaternionf())
    }

    /** Keeps quaternion interpolation on the shortest path when the sign flips. */
    @JvmStatic
    fun continuousQuaternion(current: Quaternionf, next: Quaternionf): Quaternionf {
        val result = Quaternionf(next)
        if (current.dot(next) < 0.0f) result.set(-result.x, -result.y, -result.z, -result.w)
        return result
    }

    data class Basis(val u: Vector3f, val v: Vector3f)

    /** Builds an orthonormal ring basis whose first axis is the supplied reference direction. */
    @JvmStatic
    fun basisFromReference(axisVector: Vector3f, reference: Vector3f): Basis? {
        val projected = Vector3f(reference).sub(
            Vector3f(axisVector).mul(reference.dot(axisVector))
        )
        if (!projected.isFinite() || projected.lengthSquared() <= 0.000001f) return null
        val u = projected.normalize()
        val v = Vector3f(axisVector).cross(u).normalize()
        return Basis(u, v)
    }

    data class RotationAngle(val value: Float, val fromDirection: Boolean)

    /** Computes the cursor angle around an axis, using ring intersection when available. */
    @JvmStatic
    fun rotationAngle(
        rayOrigin: Vector3f,
        rayDirection: Vector3f,
        center: Vector3f,
        axis: Vector3f,
        u: Vector3f,
        v: Vector3f,
        radius: Float,
        planeEpsilon: Float = 0.1f
    ): RotationAngle? {
        val offset = Vector3f(center).sub(rayOrigin)
        val denominator = rayDirection.dot(axis)
        val origin2 = Vector2f(-offset.dot(u), -offset.dot(v))
        val direction2 = Vector2f(rayDirection.dot(u), rayDirection.dot(v))
        val a = direction2.lengthSquared()
        val cross = origin2.x * direction2.y - origin2.y * direction2.x
        if (a > 0.000001f && radius > 0.0f && abs(cross) > 0.0001f) {
            val b = 2.0f * origin2.dot(direction2)
            val c = origin2.lengthSquared() - radius * radius
            val discriminant = b * b - 4.0f * a * c
            if (discriminant >= 0.0f) {
                val root = sqrt(discriminant.toDouble()).toFloat()
                val distances = listOf(
                    (-b - root) / (2.0f * a),
                    (-b + root) / (2.0f * a)
                ).filter { it >= 0.0f && it.isFinite() }
                val distance = distances.minOrNull()
                if (distance != null) {
                    val point = Vector2f(origin2).add(Vector2f(direction2).mul(distance))
                    val angle = atan2(point.y.toDouble(), point.x.toDouble()).toFloat()
                    return RotationAngle(angle, abs(denominator) < planeEpsilon)
                }
            }
        }

        if (abs(denominator) >= planeEpsilon) {
            val distance = offset.dot(axis) / denominator
            if (distance >= 0.0f && distance.isFinite()) {
                val point = Vector3f(rayOrigin).add(Vector3f(rayDirection).mul(distance)).sub(center)
                val planar = Vector3f(point).sub(Vector3f(axis).mul(point.dot(axis)))
                if (planar.isFinite() && planar.lengthSquared() > 0.000001f) {
                    val angle = atan2(planar.dot(v).toDouble(), planar.dot(u).toDouble()).toFloat()
                    return RotationAngle(angle, false)
                }
            }
        }

        val x = rayDirection.dot(u)
        val y = rayDirection.dot(v)
        if (x * x + y * y <= 0.000001f) return null
        return RotationAngle(atan2(y.toDouble(), x.toDouble()).toFloat(), true)
    }

    /** Returns the axis coordinate closest to a cursor ray, optionally capping the ray distance. */
    @JvmStatic
    fun closestAxisScalar(
        rayOrigin: Vector3f,
        rayDirection: Vector3f,
        center: Vector3f,
        axisVector: Vector3f,
        maxDistance: Float?,
        denominatorEpsilon: Float = 0.05f
    ): Float? {
        val offset = Vector3f(rayOrigin).sub(center)
        val projection = rayDirection.dot(axisVector)
        val denominator = 1.0f - projection * projection
        if (denominator <= denominatorEpsilon || !denominator.isFinite()) return null
        val originDot = rayDirection.dot(offset)
        val axisDot = axisVector.dot(offset)
        val rawDistance = (projection * axisDot - originDot) / denominator
        if (!rawDistance.isFinite()) return null
        val distance = maxDistance?.let { rawDistance.coerceIn(0.0f, it) } ?: rawDistance
        return (axisDot + projection * distance).takeIf { it.isFinite() }
    }
}
