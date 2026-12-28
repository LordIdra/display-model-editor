package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.BoundingBox
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.round
import kotlin.math.sin

private enum class RotateAxis(val direction: Vector3f, val material: Material) {
    X(Vector3f(1.0f, 0.0f, 0.0f), Material.RED_CONCRETE),
    Y(Vector3f(0.0f, 1.0f, 0.0f), Material.GREEN_CONCRETE),
    Z(Vector3f(0.0f, 0.0f, 1.0f), Material.CYAN_CONCRETE)
}

private data class RotationCursorRay(val origin: Vector3f, val direction: Vector3f)

private data class RotationBasis(val u: Vector3f, val v: Vector3f)

private data class RotationAngle(val value: Float, val fromDirection: Boolean)

private data class RotationAxisHit(val axis: RotateAxis, val sign: Int, val distanceSquared: Float)

private data class ActiveRotation(
    val axis: RotateAxis,
    val axisSign: Int,
    val mode: TranslationMode,
    val initialLeftRotation: Quaternionf,
    val initialLinear: Matrix4f,
    val localCenter: Vector3f,
    val center: Vector3f,
    val axisVector: Vector3f,
    val basis: RotationBasis,
    val referenceAngle: Float,
    var expectedMatrix: Matrix4f,
    var previousAngle: Float?,
    var previousFromDirection: Boolean,
    var accumulatedAngle: Float,
    var lastSnappedAngle: Float,
    var smoothBaseAngle: Float,
    var snapBaseAngle: Float,
    var smooth: Boolean,
    var appliedAngle: Float = 0.0f
)

private data class RotationSession(
    val player: Player,
    val targetId: UUID,
    val origin: Location,
    var originalTransformation: Transformation,
    val axes: MutableMap<RotateAxis, ItemDisplay> = mutableMapOf(),
    val points: MutableList<ItemDisplay> = mutableListOf(),
    val connectors: MutableList<ItemDisplay> = mutableListOf()
) {
    var hoveredAxis: RotateAxis? = null
    var active: ActiveRotation? = null
    var rebasePending: Boolean = false
}

class RotationManager(private val plugin: JavaPlugin) : Listener {
    private val sessions = mutableMapOf<UUID, RotationSession>()
    private var updateTask: BukkitTask? = null

    init {
        plugin.server.pluginManager.registerEvents(this, plugin)
        updateTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            plugin.server.onlinePlayers.forEach(::updatePlayer)
        }, 0L, UPDATE_PERIOD_TICKS)
    }

    fun onRightClick(
        player: Player,
        occlusionDistance: Double? = null,
        creatorBlockInteraction: Boolean = occlusionDistance != null
    ): Boolean {
        val eye = player.eyeLocation.clone()
        val sneaking = player.isSneaking
        sessions[player.uniqueId]?.let { session ->
            if (!validSession(session, eye)) clear(player.uniqueId)
        }
        val current = sessions[player.uniqueId]
        if (current?.active != null) {
            stopActive(current)
            updatePlayer(player)
            return true
        }

        val ray = cursorRay(eye)
        if (current != null) {
            val hit = findRotationAxisHit(current, ray, occlusionDistance)
            if (hit != null) {
                val display = targetDisplay(current) ?: return true
                val matrix = DisplayRaycast.transformationMatrix(display)
                val mode = rotateTool(player)?.currentMode() ?: TranslationMode.GLOBAL
                val axisVector = axisDirection(display, hit.axis, matrix, mode, hit.sign) ?: return true
                val center = displayCenter(display, matrix)
                val basis = rotationBasis(display, hit.axis, axisVector, mode)
                val referenceAngle = rotationReferenceAngle(display, hit.axis, axisVector, mode, basis)
                val startAngle = rayRotationAngle(ray, center, axisVector, basis, axisLength(matrix, DisplayRaycast.bounds(display))) ?: return true
                val absoluteStartAngle = normalizeAngle(startAngle.value - referenceAngle)
                val snappedStartAngle = snapAngle(absoluteStartAngle)
                current.rebasePending = false
                current.originalTransformation = TransformationUpdates.copyTransformation(display.transformation)
                current.active = ActiveRotation(
                    axis = hit.axis,
                    axisSign = hit.sign,
                    mode = mode,
                    initialLeftRotation = Quaternionf().set(display.transformation.leftRotation),
                    initialLinear = linearMatrix(matrix),
                    localCenter = localBoundsCenter(display),
                    center = center,
                    axisVector = axisVector,
                    basis = basis,
                    referenceAngle = referenceAngle,
                    expectedMatrix = Matrix4f(matrix),
                    previousAngle = absoluteStartAngle,
                    previousFromDirection = startAngle.fromDirection,
                    accumulatedAngle = absoluteStartAngle,
                    lastSnappedAngle = snappedStartAngle,
                    smoothBaseAngle = absoluteStartAngle,
                    snapBaseAngle = snappedStartAngle,
                    smooth = sneaking
                )
                current.hoveredAxis = hit.axis
                updateAxes(current)
                updatePoints(current)
                current.active?.let { showRotationAngle(current, it) }
                updateOccluders(current, eye)
                return true
            }
        }

        val suppressCreatorClick = current != null && creatorBlockInteraction &&
            findRotationAxisHit(current, ray) != null
        val displayHit = DisplayRaycast.raycastForEdit(player, REACH) ?: return suppressCreatorClick
        if (occlusionDistance != null &&
            displayHit.position.distanceSquared(eye.toVector()) >
            occlusionDistance * occlusionDistance
        ) return suppressCreatorClick
        val display = displayHit.display ?: return suppressCreatorClick
        if (DisplayRaycast.TUNNELING_TAG in display.scoreboardTags) {
            DisplayModelEditor.selectionManager.restoreTunneledDisplay(player, display)
        }
        if (current == null || current.targetId != display.uniqueId) {
            clear(player.uniqueId)
            createSession(player, display)
        }
        updatePlayer(player)
        return true
    }

    fun onLeftClick(player: Player) {
        revertAndClear(player.uniqueId)
    }

    private fun revertAndClear(playerId: UUID) {
        val session = sessions[playerId]
        val display = session?.let { targetDisplay(it) }
        if (session?.active != null && display != null && display.world == session.origin.world) {
            TransformationUpdates.restore(display, session.origin, session.originalTransformation)
        }
        clear(playerId)
    }

    private fun updatePlayer(player: Player) {
        if (rotateTool(player) == null) {
            clear(player.uniqueId)
            return
        }
        val session = sessions[player.uniqueId] ?: return
        val eye = player.eyeLocation.clone()
        val sneaking = player.isSneaking
        if (!validSession(session, eye)) {
            clear(player.uniqueId)
            return
        }
        if (session.active != null) {
            rotateActive(player, eye, sneaking)
            return
        }
        session.hoveredAxis = findRotationAxisHit(session, cursorRay(eye))?.axis
        updateAxes(session)
        updateOccluders(session, eye)
    }

    private fun createSession(player: Player, display: Display) {
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return
        val origin = DisplayOwnership.origin(display) ?: return
        normalizeOrigin(display, origin)
        val session = RotationSession(
            player,
            display.uniqueId,
            origin,
            TransformationUpdates.copyTransformation(display.transformation)
        )
        RotateAxis.entries.forEach { axis ->
            val item = DisplayModelEditor.temporaryDisplayManager.spawn(
                player,
                origin,
                ItemStack(axis.material)
            )
            item.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.FIXED
            item.brightness = Display.Brightness(DEFAULT_BRIGHTNESS, DEFAULT_BRIGHTNESS)
            session.axes[axis] = item
        }
        sessions[player.uniqueId] = session
    }

    private fun normalizeOrigin(display: Display, origin: Location) {
        val oldLocation = display.location
        if (oldLocation == origin) return
        if (oldLocation.world != origin.world) return
        val oldTranslation = display.transformation.translation
        val translation = Vector3f(
            (oldLocation.x - origin.x).toFloat() + oldTranslation.x,
            (oldLocation.y - origin.y).toFloat() + oldTranslation.y,
            (oldLocation.z - origin.z).toFloat() + oldTranslation.z
        )
        val transformation = display.transformation
        TransformationUpdates.writeTarget(
            display,
            origin,
            Transformation(
                translation,
                transformation.leftRotation,
                transformation.scale,
                transformation.rightRotation
            )
        )
    }

    private fun validSession(
        session: RotationSession,
        eye: Location
    ): Boolean {
        val player = session.player
        if (!player.isOnline || rotateTool(player) == null) return false
        val display = targetDisplay(session) ?: return false
        if (display.world != eye.world || display.world != session.origin.world) return false
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return false
        if (display.location.distanceSquared(session.origin) > LOCATION_EPSILON) return false
        val center = displayCenter(display, DisplayRaycast.transformationMatrix(display))
        if (!center.isFinite()) return false
        val offset = Vector3f(center).sub(
            eye.x.toFloat(),
            eye.y.toFloat(),
            eye.z.toFloat()
        )
        return offset.lengthSquared() <= (REACH * REACH).toFloat()
    }

    private fun targetDisplay(session: RotationSession): Display? =
        Bukkit.getEntity(session.targetId) as? Display

    private fun rotateTool(player: Player): RotateTool? = RebarItem.fromStack(
        player.inventory.itemInMainHand,
        RotateTool::class.java
    )

    private fun updateAxes(session: RotationSession) {
        val display = targetDisplay(session) ?: return
        val active = session.active
        val matrix = DisplayRaycast.transformationMatrix(display)
        val center = active?.center ?: displayCenter(display, matrix)
        val bounds = DisplayRaycast.bounds(display)
        val length = axisLength(matrix, bounds)
        val thickness = axisThickness(matrix, bounds)
        val origin = Vector3f(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )
        val mode = active?.mode ?: rotateTool(session.player)?.currentMode() ?: TranslationMode.GLOBAL
        RotateAxis.entries.forEach { axis ->
            val item = session.axes[axis] ?: return@forEach
            val direction = if (active != null && active.axis == axis) {
                active.axisVector
            } else {
                axisDirection(display, axis, matrix, mode) ?: return@forEach
            }
            val translation = Vector3f(center).sub(origin)
            val rotation = Quaternionf().rotationTo(Vector3f(0.0f, 1.0f, 0.0f), direction).mul(
                Quaternionf().rotationAxis(GIZMO_ROLL, Vector3f(0.0f, 1.0f, 0.0f))
            )
            TransformationUpdates.writeDisplay(
                item,
                session.origin,
                Transformation(
                    translation,
                    AxisAngle4f(rotation),
                    Vector3f(thickness * 2.0f, length * 4.0f, thickness * 2.0f),
                    AxisAngle4f()
                ),
                interpolate = true
            )
            val brightness = when (axis) {
                active?.axis -> ACTIVE_BRIGHTNESS
                session.hoveredAxis -> HOVER_BRIGHTNESS
                else -> DEFAULT_BRIGHTNESS
            }
            item.brightness = Display.Brightness(brightness, brightness)
        }
    }

    private fun updatePoints(session: RotationSession) {
        val active = session.active ?: return
        val display = targetDisplay(session) ?: return
        ensureRingPool(session, active)
        val matrix = DisplayRaycast.transformationMatrix(display)
        val bounds = DisplayRaycast.bounds(display)
        val radius = axisLength(matrix, bounds)
        val pointSize = axisThickness(matrix, bounds) * 2.0f
        val origin = Vector3f(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )
        val ringPoints = Array(POINT_COUNT) { index -> rotationRingPoint(active, index, radius) }
        val selectedPoint = selectedPointIndex(active)
        session.points.forEachIndexed { index, item ->
            val point = ringPoints[index]
            val size = if (index % MAJOR_POINT_INTERVAL == 0) {
                pointSize * MAJOR_POINT_SIZE_MULTIPLIER
            } else {
                pointSize
            }
            TransformationUpdates.writeDisplay(
                item,
                session.origin,
                Transformation(
                    Vector3f(point).sub(origin),
                    AxisAngle4f(),
                    Vector3f(size),
                    AxisAngle4f()
                )
            )
            val brightness = when {
                active.smooth -> DEFAULT_BRIGHTNESS
                index == selectedPoint -> ACTIVE_BRIGHTNESS
                else -> UNSELECTED_POINT_BRIGHTNESS
            }
            item.brightness = Display.Brightness(brightness, brightness)
        }
        if (active.smooth) {
            session.connectors.forEachIndexed { index, item ->
                updateConnector(
                    session,
                    item,
                    ringPoints[index],
                    ringPoints[(index + 1) % POINT_COUNT],
                    origin,
                    pointSize
                )
            }
        }
    }

    private fun ensureRingPool(session: RotationSession, active: ActiveRotation) {
        while (session.points.size < POINT_COUNT) {
            session.points.add(spawnRingDisplay(session, active.axis.material))
        }
        if (!active.smooth) {
            removeConnectors(session)
            return
        }
        while (session.connectors.size < POINT_COUNT) {
            session.connectors.add(spawnRingDisplay(session, Material.LIGHT_GRAY_CONCRETE))
        }
    }

    private fun spawnRingDisplay(session: RotationSession, material: Material): ItemDisplay {
        val item = DisplayModelEditor.temporaryDisplayManager.spawn(
            session.player,
            session.origin,
            ItemStack(material)
        )
        item.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.FIXED
        item.brightness = Display.Brightness(RING_BRIGHTNESS, RING_BRIGHTNESS)
        return item
    }

    private fun rotationRingPoint(active: ActiveRotation, index: Int, radius: Float): Vector3f {
        val angle = active.referenceAngle + index * ANGLE_STEP
        val offset = Vector3f(active.basis.u).mul(cos(angle.toDouble()).toFloat())
            .add(Vector3f(active.basis.v).mul(sin(angle.toDouble()).toFloat()))
            .mul(radius)
        return Vector3f(active.center).add(offset)
    }

    private fun selectedPointIndex(active: ActiveRotation): Int {
        val normalizedAngle = (active.accumulatedAngle % FULL_TURN + FULL_TURN) % FULL_TURN
        val index = round(normalizedAngle / ANGLE_STEP).toInt()
        return ((index % POINT_COUNT) + POINT_COUNT) % POINT_COUNT
    }

    private fun updateConnector(
        session: RotationSession,
        item: ItemDisplay,
        start: Vector3f,
        end: Vector3f,
        origin: Vector3f,
        thickness: Float
    ) {
        item.brightness = Display.Brightness(RING_BRIGHTNESS, RING_BRIGHTNESS)
        val direction = Vector3f(end).sub(start)
        val length = direction.length()
        if (length < AXIS_EPSILON || !length.isFinite()) return
        direction.normalize()
        val midpoint = Vector3f(start).add(end).mul(0.5f)
        val rotation = Quaternionf().rotationTo(Vector3f(0.0f, 1.0f, 0.0f), direction)
        TransformationUpdates.writeDisplay(
            item,
            session.origin,
            Transformation(
                midpoint.sub(origin),
                AxisAngle4f(rotation),
                Vector3f(thickness * 0.5f, length * 2.0f, thickness * 0.5f),
                AxisAngle4f()
            )
        )
    }

    private fun removeConnectors(session: RotationSession) {
        session.connectors.forEach { connector ->
            DisplayModelEditor.temporaryDisplayManager.remove(session.player, connector)
        }
        session.connectors.clear()
    }

    private fun removeRing(session: RotationSession) {
        session.points.forEach { point ->
            DisplayModelEditor.temporaryDisplayManager.remove(session.player, point)
        }
        removeConnectors(session)
        session.points.clear()
    }

    private fun stopActive(session: RotationSession) {
        session.active = null
        session.rebasePending = false
        session.player.clearPersistentActionBar()
        removeRing(session)
    }

    private fun showRotationAngle(session: RotationSession, active: ActiveRotation) {
        val degrees = Math.toDegrees(normalizeAngle(active.appliedAngle).toDouble()).toFloat()
        session.player.sendPersistentActionBar(yellowNumber(degrees, "°"))
    }

    private fun localBoundsCenter(display: Display): Vector3f {
        val bounds = DisplayRaycast.bounds(display)
        return Vector3f(
            ((bounds.min.x + bounds.max.x) * 0.5).toFloat(),
            ((bounds.min.y + bounds.max.y) * 0.5).toFloat(),
            ((bounds.min.z + bounds.max.z) * 0.5).toFloat()
        )
    }

    private fun displayCenter(display: Display, matrix: Matrix4f): Vector3f {
        val center = localBoundsCenter(display).mulPosition(matrix)
        return center.add(
            display.location.x.toFloat(),
            display.location.y.toFloat(),
            display.location.z.toFloat()
        )
    }

    private fun linearMatrix(matrix: Matrix4f): Matrix4f =
        Matrix4f(matrix).setTranslation(0.0f, 0.0f, 0.0f)

    private fun axisDirection(
        display: Display,
        axis: RotateAxis,
        matrix: Matrix4f,
        mode: TranslationMode,
        sign: Int = 1
    ): Vector3f? {
        val direction = Vector3f(axis.direction)
        if (mode == TranslationMode.LOCAL) {
            direction.mulDirection(Matrix4f().rotate(display.transformation.leftRotation))
        }
        if (!direction.isFinite() || direction.lengthSquared() < AXIS_EPSILON) return null
        return direction.normalize().mul(sign.toFloat())
    }

    private fun rotationBasis(axis: Vector3f): RotationBasis {
        val helper = if (abs(axis.y) < 0.9f) Vector3f(0.0f, 1.0f, 0.0f) else Vector3f(1.0f, 0.0f, 0.0f)
        val u = Vector3f(axis).cross(helper).normalize()
        val v = Vector3f(axis).cross(u).normalize()
        return RotationBasis(u, v)
    }

    private fun rotationBasis(
        display: Display,
        axisType: RotateAxis,
        axisVector: Vector3f,
        mode: TranslationMode
    ): RotationBasis {
        if (mode == TranslationMode.LOCAL) {
            val reference = rotationReference(display, axisType, mode)
            val basis = TransformMath.basisFromReference(axisVector, reference)
            if (basis != null) return RotationBasis(basis.u, basis.v)
        }
        return rotationBasis(axisVector)
    }

    private fun rotationReference(display: Display, axis: RotateAxis, mode: TranslationMode): Vector3f {
        val reference = when (axis) {
            RotateAxis.Z -> Vector3f(-1.0f, 0.0f, 0.0f)
            else -> Vector3f(0.0f, 0.0f, -1.0f)
        }
        if (display is TextDisplay) {
            reference.mulDirection(Matrix4f().rotate(display.transformation.leftRotation))
            reference.negate()
        } else if (mode == TranslationMode.LOCAL) {
            reference.mulDirection(Matrix4f().rotate(display.transformation.leftRotation))
        }
        return reference
    }

    private fun rotationReferenceAngle(
        display: Display,
        axis: RotateAxis,
        axisVector: Vector3f,
        mode: TranslationMode,
        basis: RotationBasis
    ): Float {
        if (mode == TranslationMode.LOCAL) return 0.0f
        val reference = rotationReference(display, axis, mode)
        if (!reference.isFinite()) return 0.0f
        reference.sub(Vector3f(axisVector).mul(reference.dot(axisVector)))
        if (!reference.isFinite() || reference.lengthSquared() < AXIS_EPSILON) return 0.0f
        reference.normalize()
        val angle = atan2(reference.dot(basis.v).toDouble(), reference.dot(basis.u).toDouble()).toFloat()
        return angle.takeIf { it.isFinite() } ?: 0.0f
    }

    private fun cursorRay(location: Location): RotationCursorRay {
        val direction = location.direction
        if (direction.lengthSquared() == 0.0) direction.setX(1.0)
        direction.normalize()
        return RotationCursorRay(
            Vector3f(location.x.toFloat(), location.y.toFloat(), location.z.toFloat()),
            Vector3f(direction.x.toFloat(), direction.y.toFloat(), direction.z.toFloat()).normalize()
        )
    }

    private fun findRotationAxisHit(
        session: RotationSession,
        ray: RotationCursorRay,
        occlusionDistance: Double? = null
    ): RotationAxisHit? {
        val display = targetDisplay(session) ?: return null
        val matrix = DisplayRaycast.transformationMatrix(display)
        val center = displayCenter(display, matrix)
        val length = axisLength(matrix, DisplayRaycast.bounds(display))
        val mode = rotateTool(session.player)?.currentMode() ?: TranslationMode.GLOBAL
        return RotateAxis.entries.mapNotNull { axis ->
            val direction = axisDirection(display, axis, matrix, mode) ?: return@mapNotNull null
            val scalar = closestAxisScalar(ray, center, direction) ?: return@mapNotNull null
            val clampedScalar = scalar.coerceIn(-length, length)
            val axisPoint = Vector3f(center).add(Vector3f(direction).mul(clampedScalar))
            val rayScalar = Vector3f(axisPoint).sub(ray.origin).dot(ray.direction)
            if (rayScalar < 0.0f || rayScalar > REACH.toFloat() ||
                (occlusionDistance != null && rayScalar.toDouble() > occlusionDistance)
            ) return@mapNotNull null
            val rayPoint = Vector3f(ray.origin).add(Vector3f(ray.direction).mul(rayScalar))
            val distanceSquared = axisPoint.distanceSquared(rayPoint)
            if (distanceSquared > AXIS_HIT_RADIUS * AXIS_HIT_RADIUS) return@mapNotNull null
            RotationAxisHit(axis, if (scalar < 0.0f) -1 else 1, distanceSquared)
        }.minByOrNull { it.distanceSquared }
    }

    private fun axisLength(matrix: Matrix4f, bounds: BoundingBox): Float {
        val size = displaySize(matrix, bounds)
        return (0.5 * ln(1.0 + size * 4.0)).coerceIn(0.35, 1.2).toFloat()
    }

    private fun axisThickness(matrix: Matrix4f, bounds: BoundingBox): Float {
        val size = displaySize(matrix, bounds)
        return (0.02 * ln(1.0 + size * 10.0)).coerceIn(0.01, 0.04).toFloat()
    }

    private fun displaySize(matrix: Matrix4f, bounds: BoundingBox): Float {
        val scale = matrix.getScale(Vector3f())
        val localSize = maxOf(
            bounds.max.x - bounds.min.x,
            bounds.max.y - bounds.min.y,
            bounds.max.z - bounds.min.z
        )
        return (localSize * maxOf(scale.x, scale.y, scale.z)).toFloat()
    }

    private fun closestAxisScalar(ray: RotationCursorRay, center: Vector3f, axisDirection: Vector3f): Float? {
        return TransformMath.closestAxisScalar(
            ray.origin,
            ray.direction,
            center,
            axisDirection,
            null,
            0.02f
        )
    }

    private fun rayRotationAngle(
        ray: RotationCursorRay,
        center: Vector3f,
        axis: Vector3f,
        basis: RotationBasis,
        radius: Float
    ): RotationAngle? {
        val result = TransformMath.rotationAngle(
            ray.origin,
            ray.direction,
            center,
            axis,
            basis.u,
            basis.v,
            radius,
            RAY_PLANE_EPSILON
        ) ?: return null
        return RotationAngle(result.value, result.fromDirection)
    }

    private fun updateOccluders(session: RotationSession, eye: Location) {
        val owner = ownerKey(session.player.uniqueId)
        val axis = session.active?.axis ?: session.hoveredAxis
        if (axis == null) {
            DisplayModelEditor.occluderManager.clear(owner)
            return
        }
        val display = targetDisplay(session)
        if (display == null) {
            DisplayModelEditor.occluderManager.clear(owner)
            return
        }
        if (eye.world != display.world) {
            DisplayModelEditor.occluderManager.clear(owner)
            return
        }
        val matrix = DisplayRaycast.transformationMatrix(display)
        val center = session.active?.center ?: displayCenter(display, matrix)
        DisplayModelEditor.occluderManager.update(owner, occludingBlocks(eye, center))
    }

    private fun occludingBlocks(eye: Location, target: Vector3f): Set<Block> {
        val world = eye.world
        val start = Vector3f(eye.x.toFloat(), eye.y.toFloat(), eye.z.toFloat())
        val offset = Vector3f(target).sub(start)
        val distance = offset.length()
        if (distance == 0.0f || !distance.isFinite()) return emptySet()
        val direction = Vector3f(offset).div(distance)
        val rayLength = distance.coerceAtMost(REACH.toFloat())
        val steps = ceil(rayLength / OCCLUDER_STEP).toInt().coerceAtLeast(1)
        val stepDistance = rayLength / steps
        val blocks = linkedSetOf<Block>()
        for (step in 0..steps) {
            val point = Vector3f(start).add(Vector3f(direction).mul(step * stepDistance))
            val block = world.getBlockAt(
                floor(point.x.toDouble()).toInt(),
                floor(point.y.toDouble()).toInt(),
                floor(point.z.toDouble()).toInt()
            )
            if (block.type.isSolid) blocks.add(block)
        }
        return blocks
    }

    private fun ownerKey(playerId: UUID): String = "rotation:$playerId"

    private fun clear(playerId: UUID) {
        DisplayModelEditor.occluderManager.clear(ownerKey(playerId))
        val session = sessions.remove(playerId) ?: return
        session.player.clearPersistentActionBar()
        session.axes.values.forEach { display ->
            DisplayModelEditor.temporaryDisplayManager.remove(session.player, display)
        }
        removeRing(session)
    }

    private fun rotateActive(player: Player, eye: Location, sneaking: Boolean) {
        val session = sessions[player.uniqueId] ?: return
        val active = session.active ?: return
        if (!validSession(session, eye)) {
            clear(player.uniqueId)
            return
        }
        val display = targetDisplay(session) ?: return
        val matrix = DisplayRaycast.transformationMatrix(display)
        val rebasePending = session.rebasePending
        if (rebasePending) {
            session.rebasePending = false
            active.smooth = sneaking
        }
        if (rebasePending || !matricesEqual(matrix, active.expectedMatrix)) {
            rebaseActive(session, display, eye)
        } else {
            val angle = rayRotationAngle(cursorRay(eye), active.center, active.axisVector, active.basis, axisLength(matrix, DisplayRaycast.bounds(display)))
            if (angle == null) {
                active.previousAngle = null
            } else {
                val absoluteAngle = normalizeAngle(angle.value - active.referenceAngle)
                val previous = active.previousAngle
                val sourceChanged = active.previousFromDirection != angle.fromDirection
                if (previous == null || sourceChanged) {
                    rebaseActive(session, display, eye)
                } else {
                    val delta = normalizeAngle(absoluteAngle - previous)
                    if (abs(delta) > MAX_ANGLE_DELTA) {
                        rebaseActive(session, display, eye)
                    } else {
                        active.previousAngle = absoluteAngle
                        active.previousFromDirection = angle.fromDirection
                        acceptDelta(session, display, active, delta)
                    }
                }
            }
        }
        updateAxes(session)
        updatePoints(session)
        session.active?.let { showRotationAngle(session, it) }
        updateOccluders(session, eye)
    }

    /** Rebases cursor angles in the new basis without forcing a snap. */
    private fun rebaseActive(
        session: RotationSession,
        display: Display,
        eye: Location
    ) {
        val active = session.active ?: return
        val matrix = DisplayRaycast.transformationMatrix(display)
        val axisVector = axisDirection(display, active.axis, matrix, active.mode, active.axisSign)
        if (axisVector == null) {
            stopActive(session)
            return
        }
        val center = displayCenter(display, matrix)
        val basis = rotationBasis(display, active.axis, axisVector, active.mode)
        val referenceAngle = rotationReferenceAngle(display, active.axis, axisVector, active.mode, basis)
        val cursorAngle = rayRotationAngle(cursorRay(eye), center, axisVector, basis, axisLength(matrix, DisplayRaycast.bounds(display)))
        val absoluteStartAngle = cursorAngle?.let {
            normalizeAngle(it.value - referenceAngle)
        } ?: normalizeAngle(active.accumulatedAngle)
        val snappedStartAngle = snapAngle(absoluteStartAngle)
        val snapBaseAngle = active.snapBaseAngle
        session.active = ActiveRotation(
            axis = active.axis,
            axisSign = active.axisSign,
            mode = active.mode,
            initialLeftRotation = active.initialLeftRotation,
            initialLinear = active.initialLinear,
            localCenter = localBoundsCenter(display),
            center = center,
            axisVector = axisVector,
            basis = basis,
            referenceAngle = referenceAngle,
            expectedMatrix = Matrix4f(matrix),
            previousAngle = cursorAngle?.let { absoluteStartAngle },
            previousFromDirection = cursorAngle?.fromDirection ?: active.previousFromDirection,
            accumulatedAngle = absoluteStartAngle,
            lastSnappedAngle = snappedStartAngle,
            smoothBaseAngle = absoluteStartAngle,
            snapBaseAngle = snapBaseAngle,
            smooth = active.smooth,
            appliedAngle = active.appliedAngle
        )
    }

    private fun matricesEqual(first: Matrix4f, second: Matrix4f): Boolean {
        for (row in 0..3) {
            for (column in 0..3) {
                if (abs(first.get(row, column) - second.get(row, column)) > MATRIX_EPSILON) return false
            }
        }
        return true
    }

    private fun snapAngle(angle: Float): Float = round(angle / ANGLE_STEP) * ANGLE_STEP

    private fun normalizeAngle(angle: Float): Float =
        atan2(sin(angle.toDouble()), cos(angle.toDouble())).toFloat()

    private fun acceptDelta(
        session: RotationSession,
        display: Display,
        active: ActiveRotation,
        delta: Float
    ) {
        var accumulated = active.accumulatedAngle + delta
        var applied = active.appliedAngle
        var smoothBase = active.smoothBaseAngle
        var snapBase = active.snapBaseAngle
        var lastSnapped = active.lastSnappedAngle
        val turns = floor((accumulated + HALF_TURN).toDouble() / FULL_TURN).toInt()
        if (turns != 0) {
            val wrap = turns * FULL_TURN
            accumulated -= wrap
            applied -= wrap
            smoothBase -= wrap
            snapBase -= wrap
            lastSnapped -= wrap
        }
        val snapped = snapAngle(accumulated)
        val target = if (active.smooth) accumulated - smoothBase else snapped - snapBase
        val targetDelta = normalizeAngle(target - applied)
        val ringChanged = abs(normalizeAngle(snapped - lastSnapped)) > ANGLE_EPSILON
        active.accumulatedAngle = accumulated
        active.appliedAngle = applied
        active.smoothBaseAngle = smoothBase
        active.snapBaseAngle = snapBase
        active.lastSnappedAngle = lastSnapped
        if (!active.smooth && !ringChanged) {
            active.lastSnappedAngle = snapped
            return
        }
        if (abs(targetDelta) > ANGLE_EPSILON) {
            val nextApplied = applied + targetDelta
            applyRotation(session, display, active, nextApplied)
            active.appliedAngle = nextApplied
        }
        active.lastSnappedAngle = snapped
    }

    /** Applies Q*L and compensates translation so the transformed local bounds center stays fixed. */
    private fun applyRotation(
        session: RotationSession,
        display: Display,
        active: ActiveRotation,
        angle: Float
    ) {
        val transformation = display.transformation
        val centerOffset = Vector3f(active.localCenter).mulPosition(active.initialLinear)
        val previousDelta = Quaternionf().rotationAxis(active.appliedAngle, active.axisVector)
        val nextDelta = Quaternionf().rotationAxis(angle, active.axisVector)
        val translation = Vector3f(transformation.translation)
            .add(Vector3f(centerOffset).rotate(previousDelta))
            .sub(Vector3f(centerOffset).rotate(nextDelta))
        val leftRotation = Quaternionf(nextDelta).mul(active.initialLeftRotation)
        active.expectedMatrix = TransformationUpdates.writeTarget(
            display,
            session.origin,
            Transformation(
                translation,
                leftRotation,
                transformation.scale,
                transformation.rightRotation
            )
        )
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onToggleSneak(event: PlayerToggleSneakEvent) {
        val session = sessions[event.player.uniqueId] ?: return
        if (session.active != null) session.rebasePending = true
    }

    @EventHandler
    fun onScroll(event: PlayerItemHeldEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler
    fun onInventoryChange(event: PlayerInventorySlotChangeEvent) {
        if (event.slot != event.player.inventory.heldItemSlot) return
        val previous = RebarItem.fromStack(event.oldItemStack, RotateTool::class.java) ?: return
        val current = RebarItem.fromStack(event.newItemStack, RotateTool::class.java)
        if (current == null) {
            clear(event.player.uniqueId)
        } else if (current.currentMode() != previous.currentMode()) {
            sessions[event.player.uniqueId]?.let { if (it.active != null) stopActive(it) }
            updatePlayer(event.player)
            event.player.sendModeActionBar(current.currentMode())
        }
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerTeleport(event: PlayerTeleportEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler
    fun onPlayerRespawn(event: PlayerRespawnEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin != plugin) return
        updateTask?.cancel()
        updateTask = null
        sessions.keys.toList().forEach(::clear)
        DisplayModelEditor.occluderManager.clearAll()
    }

    companion object {
        private const val REACH = 5.0
        private const val LOCATION_EPSILON = 0.0001
        private const val MATRIX_EPSILON = 0.0001f
        private const val RAY_PLANE_EPSILON = 0.1f
        private const val AXIS_EPSILON = 0.000001f
        private const val MAX_ANGLE_DELTA = 1.0471976f
        private const val ANGLE_EPSILON = 0.0001f
        private const val AXIS_HIT_RADIUS = 0.12f
        private const val DEFAULT_BRIGHTNESS = 4
        private const val HOVER_BRIGHTNESS = 10
        private const val RING_BRIGHTNESS = 10
        private const val UNSELECTED_POINT_BRIGHTNESS = 8
        private const val ACTIVE_BRIGHTNESS = 15
        private const val OCCLUDER_STEP = 0.1f
        private const val UPDATE_PERIOD_TICKS = 1L
        private const val POINT_COUNT = 24
        private const val MAJOR_POINT_INTERVAL = 3
        private const val MAJOR_POINT_SIZE_MULTIPLIER = 1.25f
        private val GIZMO_ROLL = (Math.PI / 4.0).toFloat()
        private val FULL_TURN = (2.0 * Math.PI).toFloat()
        private val ANGLE_STEP = FULL_TURN / POINT_COUNT.toFloat()
        private val HALF_TURN = FULL_TURN / 2.0f
    }
}
