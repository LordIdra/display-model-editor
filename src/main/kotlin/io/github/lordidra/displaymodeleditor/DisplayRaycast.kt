package io.github.lordidra.displaymodeleditor

import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import org.joml.Matrix4f
import org.joml.Vector3f

object DisplayRaycast {
    const val TEMPORARY_TAG = "display-model-editor:temporary"
    const val TUNNELING_TAG = "display-model-editor:tunneling"

    data class Hit(
        val position: Vector,
        val normal: Vector?,
        val block: Block?,
        val display: Display?
    )

    @JvmStatic
    @JvmOverloads
    fun raycast(player: Player, maxDistance: Double = 5.0, includeTunneled: Boolean = false): Hit? {
        val eye = player.eyeLocation
        val direction = eye.direction
        if (maxDistance < 0.0 || direction.lengthSquared() == 0.0) return null

        val blockResult = player.world.rayTraceBlocks(
            eye,
            direction,
            maxDistance,
            FluidCollisionMode.NEVER,
            true
        )
        val blockHit = blockResult?.hitBlock?.let { block ->
            Hit(blockResult.hitPosition, blockResult.hitBlockFace?.direction, block, null)
        }
        val displayHit = raycastDisplays(player.world, eye, direction, maxDistance, includeTunneled)
        val start = eye.toVector()

        return listOfNotNull(blockHit, displayHit)
            .minByOrNull { it.position.distanceSquared(start) }
    }

    /** Uses normal selection first, then includes a tunneled display only when no normal display is hit. */
    @JvmStatic
    @JvmOverloads
    fun raycastForEdit(player: Player, maxDistance: Double = 5.0): Hit? {
        val normal = raycast(player, maxDistance)
        if (normal?.display != null) return normal
        return raycast(player, maxDistance, includeTunneled = true)
    }

    @JvmStatic
    @JvmOverloads
    fun blockHitDistance(player: Player, block: Block, maxDistance: Double = 5.0): Double? {
        val eye = player.eyeLocation
        val direction = eye.direction
        if (maxDistance < 0.0 || direction.lengthSquared() == 0.0) return null
        val result = player.world.rayTraceBlocks(
            eye, direction, maxDistance, FluidCollisionMode.NEVER, true
        ) ?: return null
        if (result.hitBlock != block) return null
        return result.hitPosition.distance(eye.toVector())
    }

    @JvmStatic
    fun raycastDisplays(
        world: World,
        start: Location,
        direction: Vector,
        maxDistance: Double,
        includeTunneled: Boolean = false
    ): Hit? {
        if (maxDistance < 0.0 || direction.lengthSquared() == 0.0) return null

        val startVector = start.toVector()
        return world.entities
            .filterIsInstance<Display>()
            .filter { TEMPORARY_TAG !in it.scoreboardTags && (includeTunneled || TUNNELING_TAG !in it.scoreboardTags) }
            .mapNotNull { raycastDisplay(it, startVector, direction, maxDistance, includeTunneled) }
            .minByOrNull { it.position.distanceSquared(startVector) }
    }

    @JvmStatic
    fun raycastDisplay(
        display: Display,
        start: Vector,
        direction: Vector,
        maxDistance: Double,
        includeTunneled: Boolean = false
    ): Hit? {
        if (maxDistance < 0.0 || direction.lengthSquared() == 0.0) return null
        if (TEMPORARY_TAG in display.scoreboardTags ||
            (!includeTunneled && TUNNELING_TAG in display.scoreboardTags)
        ) return null

        val worldDirection = direction.clone().normalize()
        val matrix = transformationMatrix(display)
        val determinant = matrix.determinant()
        if (determinant == 0.0f || !determinant.isFinite()) return null
        val inverse = Matrix4f(matrix).invert()
        val displayLocation = display.location.toVector()
        val localStart = start.clone().subtract(displayLocation).toVector3f().mulPosition(inverse)
        val localDirection = worldDirection.toVector3f().mulDirection(inverse)
        val localDirectionLength = localDirection.length()
        if (localDirectionLength == 0.0f || !localDirectionLength.isFinite()) return null

        val localHit = bounds(display).rayTrace(
            Vector.fromJOML(localStart),
            Vector.fromJOML(localDirection),
            maxDistance * localDirectionLength
        ) ?: return null
        val relativeHit = Vector3f(localHit.hitPosition.toVector3f()).mulPosition(matrix)
        val hitPosition = displayLocation.add(Vector.fromJOML(relativeHit))
        if (hitPosition.distanceSquared(start) > maxDistance * maxDistance) return null

        val normal = localHit.hitBlockFace?.let { face ->
            val normalMatrix = Matrix4f(inverse).transpose()
            val transformed = face.direction.toVector3f().mulDirection(normalMatrix)
            if (transformed.lengthSquared() == 0.0f) null
            else Vector.fromJOML(transformed.normalize())
        }
        return Hit(hitPosition, normal, null, display)
    }

    @JvmStatic
    fun transformationMatrix(display: Display): Matrix4f {
        val transformation = display.transformation
        return Matrix4f()
            .translate(transformation.translation)
            .rotate(transformation.leftRotation)
            .scale(transformation.scale)
            .rotate(transformation.rightRotation)
    }

    @JvmStatic
    fun bounds(display: Display): BoundingBox = when (display) {
        is BlockDisplay -> BoundingBox(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)
        is TextDisplay -> BoundingBox(-0.5, 0.0, -0.5, 0.5, 1.0, 0.5)
        is ItemDisplay -> BoundingBox(-0.25, -0.25, -0.25, 0.25, 0.25, 0.25)
        else -> BoundingBox(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5)
    }
}
