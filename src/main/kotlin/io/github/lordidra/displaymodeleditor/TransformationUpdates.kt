package io.github.lordidra.displaymodeleditor

import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.util.Transformation
import org.joml.Matrix4f

object TransformationUpdates {
    const val INTERPOLATION_DELAY_TICKS: Int = 0
    const val INTERPOLATION_DURATION_TICKS: Int = 2

    /** Writes a target display at its creator origin and returns the matrix to store as expected. */
    @JvmStatic
    fun writeTarget(display: Display, creatorOrigin: Location, transformation: Transformation): Matrix4f {
        writeTransformation(display, creatorOrigin, transformation, interpolate = true)
        return DisplayRaycast.transformationMatrix(display)
    }

    /** Writes a transformation without changing interpolation metadata. */
    @JvmStatic
    fun writeDisplay(display: Display, origin: Location, transformation: Transformation) {
        writeTransformation(display, origin, transformation, interpolate = false)
    }

    @JvmStatic
    fun writeMatrixTarget(display: Display, creatorOrigin: Location, transformationMatrix: Matrix4f): Matrix4f {
        teleportIfNeeded(display, creatorOrigin)
        if (DisplayRaycast.transformationMatrix(display) != transformationMatrix) {
            display.interpolationDelay = INTERPOLATION_DELAY_TICKS
            display.interpolationDuration = INTERPOLATION_DURATION_TICKS
            display.setTransformationMatrix(transformationMatrix)
        }
        return DisplayRaycast.transformationMatrix(display)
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
