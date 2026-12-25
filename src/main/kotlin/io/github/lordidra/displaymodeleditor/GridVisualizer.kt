package io.github.lordidra.displaymodeleditor

import org.bukkit.Axis
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import org.joml.Vector3f

/** A session-owned pool of planar crosses; call [clear] when the owning session ends. */
class GridVisualizer(private val player: Player) {

    data class VisualSpec(
        val frame: GridMath.GridFrame,
        val visualOrigin: Location,
        val activeAxis: Axis,
        val activeVector: Vector3f,
        val thickness: Float
    )

    private data class Cross(val displays: List<ItemDisplay>)

    private val crosses = mutableListOf<Cross>()

    val entityCount: Int get() = crosses.size * DISPLAYS_PER_CROSS

    /** Uses the first MAX_CROSSES grid-space points, nearest-first when supplied by the caller. */
    fun update(spec: VisualSpec, gridPoints: List<Vector3f>) {
        if (player.world != spec.frame.world || spec.visualOrigin.world != spec.frame.world) {
            clear()
            return
        }
        val arms = armDirections(spec)
        if (arms == null) {
            clear()
            return
        }
        val count = minOf(gridPoints.size, MAX_CROSSES)
        while (crosses.size > count) removeCross(crosses.removeAt(crosses.lastIndex))
        for (index in 0 until count) {
            val cross = crosses.getOrElse(index) {
                createCross(spec.visualOrigin).also { crosses.add(it) }
            }
            val center = spec.frame.gridToWorld(gridPoints[index])
            arms.forEachIndexed { armIndex, direction ->
                updateArm(
                    cross.displays[armIndex],
                    spec,
                    center,
                    direction,
                    if (armIndex == 0) Axis.X else Axis.Y
                )
            }
        }
    }

    fun clear() {
        crosses.forEach(::removeCross)
        crosses.clear()
    }

    private fun createCross(origin: Location): Cross {
        val displays = List(DISPLAYS_PER_CROSS) {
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
        spec: VisualSpec,
        center: Vector3f,
        direction: Vector3f,
        sourceAxis: Axis
    ) {
        val rotation = Quaternionf().rotationTo(worldAxis(sourceAxis), direction)
        val armLength = spec.thickness * 2.0f + ARM_OVERHANG
        val crossbarThickness = spec.thickness * CROSSBAR_THICKNESS_RATIO
        val scale = when (sourceAxis) {
            Axis.X -> Vector3f(armLength, crossbarThickness, crossbarThickness)
            Axis.Y -> Vector3f(crossbarThickness, armLength, crossbarThickness)
            Axis.Z -> Vector3f(crossbarThickness, crossbarThickness, armLength)
        }
        val origin = Vector3f(
            spec.visualOrigin.x.toFloat(),
            spec.visualOrigin.y.toFloat(),
            spec.visualOrigin.z.toFloat()
        )
        TransformationUpdates.writeDisplay(
            item,
            spec.visualOrigin,
            Transformation(
                Vector3f(center).sub(origin),
                AxisAngle4f(rotation),
                scale,
                AxisAngle4f()
            )
        )
    }

    private fun armDirections(spec: VisualSpec): List<Vector3f>? {
        val active = normalized(spec.activeVector)
            ?: normalized(spec.frame.axis(spec.activeAxis))
            ?: return null
        val otherAxes = AXES.filter { it != spec.activeAxis }
        val first = otherAxes.asSequence()
            .map { spec.frame.axis(it) }
            .mapNotNull { perpendicular(it, active) }
            .firstOrNull()
            ?: return null
        val secondCandidate = perpendicular(spec.frame.axis(otherAxes[1]), active)
        val second = secondCandidate?.let { candidate ->
            normalized(Vector3f(candidate).sub(Vector3f(first).mul(candidate.dot(first))))
        } ?: normalized(Vector3f(active).cross(first))
        if (second == null) return null
        return listOf(first, second)
    }

    private fun perpendicular(candidate: Vector3f, active: Vector3f): Vector3f? {
        val projection = Vector3f(candidate).sub(Vector3f(active).mul(candidate.dot(active)))
        return normalized(projection)
    }

    private fun normalized(vector: Vector3f): Vector3f? {
        val result = Vector3f(vector)
        if (!result.isFinite() || result.lengthSquared() <= AXIS_EPSILON) return null
        return result.normalize()
    }

    private fun worldAxis(axis: Axis): Vector3f = when (axis) {
        Axis.X -> Vector3f(1.0f, 0.0f, 0.0f)
        Axis.Y -> Vector3f(0.0f, 1.0f, 0.0f)
        Axis.Z -> Vector3f(0.0f, 0.0f, 1.0f)
    }

    private fun removeCross(cross: Cross) {
        cross.displays.forEach { display ->
            DisplayModelEditor.temporaryDisplayManager.remove(player, display)
        }
    }

    companion object {
        const val DISPLAYS_PER_CROSS: Int = 2
        const val MAX_CROSSES: Int = 32
        const val MAX_ENTITIES: Int = MAX_CROSSES * DISPLAYS_PER_CROSS

        private val AXES = listOf(Axis.X, Axis.Y, Axis.Z)
        private const val ARM_OVERHANG = 0.01f
        private const val CROSSBAR_THICKNESS_RATIO = 0.5f
        private const val BRIGHTNESS = 15
        private const val AXIS_EPSILON = 0.0000001f
    }
}
