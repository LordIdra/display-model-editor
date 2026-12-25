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
        display.teleport(creatorOrigin)
        display.interpolationDelay = INTERPOLATION_DELAY_TICKS
        display.interpolationDuration = INTERPOLATION_DURATION_TICKS
        display.transformation = transformation
        return DisplayRaycast.transformationMatrix(display)
    }

    @JvmStatic
    fun writeMatrixTarget(display: Display, creatorOrigin: Location, transformationMatrix: Matrix4f): Matrix4f {
        display.teleport(creatorOrigin)
        display.interpolationDelay = INTERPOLATION_DELAY_TICKS
        display.interpolationDuration = INTERPOLATION_DURATION_TICKS
        display.setTransformationMatrix(transformationMatrix)
        return DisplayRaycast.transformationMatrix(display)
    }
}
