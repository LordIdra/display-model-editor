package io.github.lordidra.displaymodeleditor

import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.util.Transformation
import org.joml.Matrix4f
import kotlin.math.abs

object TransformationUpdates {
    const val INTERPOLATION_DELAY_TICKS: Int = 0
    const val INTERPOLATION_DURATION_TICKS: Int = 2
    private const val MATRIX_EPSILON: Float = 0.0001f

    /** Writes a target display at its creator origin and returns the matrix to store as expected. */
    @JvmStatic
    fun writeTarget(display: Display, creatorOrigin: Location, transformation: Transformation): Matrix4f {
        writeTransformation(display, creatorOrigin, transformation, interpolate = true)
        return DisplayRaycast.transformationMatrix(display)
    }

    /** Writes a transformation, optionally interpolating actual changes. */
    @JvmStatic
    fun writeDisplay(
        display: Display,
        origin: Location,
        transformation: Transformation,
        interpolate: Boolean = false
    ) {
        writeTransformation(display, origin, transformation, interpolate = interpolate)
    }

    @JvmStatic
    fun writeMatrixTarget(display: Display, creatorOrigin: Location, transformationMatrix: Matrix4f): Matrix4f {
        teleportIfNeeded(display, creatorOrigin)
        if (!matricesEqual(DisplayRaycast.transformationMatrix(display), transformationMatrix)) {
            display.interpolationDelay = INTERPOLATION_DELAY_TICKS
            display.interpolationDuration = INTERPOLATION_DURATION_TICKS
            display.setTransformationMatrix(transformationMatrix)
        }
        return DisplayRaycast.transformationMatrix(display)
    }

    internal fun matricesEqual(first: Matrix4f, second: Matrix4f): Boolean {
        for (column in 0..3) {
            for (row in 0..3) {
                val difference = abs(first.get(column, row) - second.get(column, row))
                if (!difference.isFinite() || difference > MATRIX_EPSILON) return false
            }
        }
        return true
    }

    private fun writeTransformation(
        display: Display,
        origin: Location,
        transformation: Transformation,
        interpolate: Boolean
    ) {
        teleportIfNeeded(display, origin)
        if (display.transformation == transformation) return
        if (interpolate) {
            display.interpolationDelay = INTERPOLATION_DELAY_TICKS
            display.interpolationDuration = INTERPOLATION_DURATION_TICKS
        }
        display.transformation = transformation
    }

    private fun teleportIfNeeded(display: Display, origin: Location) {
        if (display.location != origin) display.teleport(origin)
    }
}
