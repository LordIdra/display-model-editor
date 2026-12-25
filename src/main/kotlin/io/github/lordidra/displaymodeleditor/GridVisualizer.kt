package io.github.lordidra.displaymodeleditor

import org.bukkit.Axis
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import org.joml.Vector3f

/** A session-owned pool of crosses; call [clear] when the owning session ends. */
class GridVisualizer(private val player: Player) {

    private data class Cross(val displays: List<ItemDisplay>)

    private val crosses = mutableListOf<Cross>()

    val entityCount: Int get() = crosses.size * DISPLAYS_PER_CROSS

    /** Uses the first MAX_CROSSES grid-space points, nearest-first when supplied by the caller. */
    fun update(frame: GridMath.GridFrame, gridPoints: List<Vector3f>) {
        if (player.world != frame.world) {
            clear()
            return
        }
        val count = minOf(gridPoints.size, MAX_CROSSES)
        while (crosses.size > count) removeCross(crosses.removeAt(crosses.lastIndex))
        for (index in 0 until count) {
            val cross = crosses.getOrElse(index) {
                createCross(frame).also { crosses.add(it) }
            }
            val center = frame.gridToWorld(gridPoints[index])
            AXES.forEachIndexed { armIndex, axis ->
                updateArm(cross.displays[armIndex], frame, center, axis)
            }
        }
    }

    fun clear() {
        crosses.forEach(::removeCross)
        crosses.clear()
    }

    private fun createCross(frame: GridMath.GridFrame): Cross {
        val origin = frame.originLocation()
        val displays = AXES.map {
            DisplayModelEditor.temporaryDisplayManager.spawn(
                player,
                origin,
                ItemStack(Material.YELLOW_CONCRETE)
            ).apply {
                itemDisplayTransform = ItemDisplay.ItemDisplayTransform.FIXED
                brightness = Display.Brightness(BRIGHTNESS, BRIGHTNESS)
            }
        }
        return Cross(displays)
    }

    private fun updateArm(
        item: ItemDisplay,
        frame: GridMath.GridFrame,
        center: Vector3f,
        axis: Axis
    ) {
        val sourceDirection = when (axis) {
            Axis.X -> Vector3f(1.0f, 0.0f, 0.0f)
            Axis.Y -> Vector3f(0.0f, 1.0f, 0.0f)
            Axis.Z -> Vector3f(0.0f, 0.0f, 1.0f)
        }
        val rotation = Quaternionf().rotationTo(sourceDirection, frame.axis(axis))
        val scale = when (axis) {
            Axis.X -> Vector3f(ARM_LENGTH, ARM_THICKNESS, ARM_THICKNESS)
            Axis.Y -> Vector3f(ARM_THICKNESS, ARM_LENGTH, ARM_THICKNESS)
            Axis.Z -> Vector3f(ARM_THICKNESS, ARM_THICKNESS, ARM_LENGTH)
        }
        TransformationUpdates.writeDisplay(
            item,
            frame.originLocation(),
            Transformation(
                Vector3f(center).sub(frame.origin),
                AxisAngle4f(rotation),
                scale,
                AxisAngle4f()
            )
        )
    }

    private fun removeCross(cross: Cross) {
        cross.displays.forEach { display ->
            DisplayModelEditor.temporaryDisplayManager.remove(player, display)
        }
    }

    companion object {
        const val DISPLAYS_PER_CROSS: Int = 3
        const val MAX_CROSSES: Int = 32
        const val MAX_ENTITIES: Int = MAX_CROSSES * DISPLAYS_PER_CROSS

        private val AXES = listOf(Axis.X, Axis.Y, Axis.Z)
        private const val ARM_LENGTH = 0.16f
        private const val ARM_THICKNESS = 0.025f
        private const val BRIGHTNESS = 15
    }
}
