package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent
import org.bukkit.Axis
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerMoveEvent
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

private enum class ScaleAxis(val direction: Vector3f, val material: Material) {
    X_POSITIVE(Vector3f(1.0f, 0.0f, 0.0f), Material.RED_CONCRETE),
    X_NEGATIVE(Vector3f(-1.0f, 0.0f, 0.0f), Material.RED_CONCRETE),
    Y_POSITIVE(Vector3f(0.0f, 1.0f, 0.0f), Material.GREEN_CONCRETE),
    Y_NEGATIVE(Vector3f(0.0f, -1.0f, 0.0f), Material.GREEN_CONCRETE),
    Z_POSITIVE(Vector3f(0.0f, 0.0f, 1.0f), Material.CYAN_CONCRETE),
    Z_NEGATIVE(Vector3f(0.0f, 0.0f, -1.0f), Material.CYAN_CONCRETE)
}

private data class ScalingCursorRay(val origin: Vector3f, val direction: Vector3f)

private data class ScalingCameraBasis(val forward: Vector3f, val right: Vector3f, val up: Vector3f)

private data class ScalingAxisHit(val axis: ScaleAxis, val distanceSquared: Float)

private const val HANDLE_DISTANCE = 0.8f

private data class GizmoFrame(
    val mode: TranslationMode,
    val center: Vector3f,
    val lengths: Map<ScaleAxis, Float>,
    val thickness: Float,
    val directions: Map<ScaleAxis, Vector3f>
) {
    fun handle(axis: ScaleAxis): Vector3f? {
        val direction = directions[axis] ?: return null
        val length = lengths[axis] ?: return null
        return Vector3f(center).add(Vector3f(direction).mul(length * HANDLE_DISTANCE))
    }

    fun handleOffset(axis: ScaleAxis): Float? = lengths[axis]?.let { it * HANDLE_DISTANCE }
}

private data class ActiveScaling(
    val axis: ScaleAxis,
    val frame: GizmoFrame,
    val gridFrame: GridMath.GridFrame?,
    val localCenter: Vector3f,
    val initialLinear: Matrix4f,
    val initialTransformation: Transformation,
    val initialScale: Float,
    val initialHandle: Float,
    val planeNormal: Vector3f,
    val initialRight: Vector3f,
    val initialUp: Vector3f,
    val axisVector: Vector3f,
    val initialScalar: Float,
    var expectedMatrix: Matrix4f,
    var lastValidTransformation: Transformation
)

private data class ScalingSession(
    val player: Player,
    val targetId: UUID,
    val origin: Location,
    val axes: MutableMap<ScaleAxis, ItemDisplay> = mutableMapOf()
) {
    val gridVisualizer = GridVisualizer(player)
    var hoveredAxis: ScaleAxis? = null
    var active: ActiveScaling? = null
    var lastEye: Location? = null
    var lastMatrix: Matrix4f? = null
    var lastGridSettings: GridManager.Settings? = null
    var rebasePending: Boolean = false
    var rebaseTask: BukkitTask? = null
}

class ScalingManager(private val plugin: JavaPlugin) : Listener {
    private val sessions = mutableMapOf<UUID, ScalingSession>()
    private var updateTask: BukkitTask? = null

    init {
        plugin.server.pluginManager.registerEvents(this, plugin)
        updateTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            plugin.server.onlinePlayers.forEach { player -> updatePlayer(player) }
        }, 0L, UPDATE_PERIOD_TICKS)
    }

    fun onRightClick(
        player: Player,
        occlusionDistance: Double? = null,
        creatorBlockInteraction: Boolean = occlusionDistance != null
    ): Boolean {
        val eye = player.eyeLocation
        val current = sessions[player.uniqueId]
        if (current?.active != null) {
            stopActive(current)
            updatePlayer(player, eye)
            return true
        }

        val ray = cursorRay(eye)
        if (current != null) {
            val hit = findScalingAxisHit(current, ray, occlusionDistance)
            if (hit != null) {
                val display = targetDisplay(current) ?: return true
                val mode = scaleTool(player)?.currentMode() ?: TranslationMode.GLOBAL
                val frame = computeFrame(display, mode)
                val axisVector = frame.directions[hit.axis] ?: return true
                val basis = cameraBasis(eye)
                val initialScalar = startingScalar(ray, frame.center, basis, axisVector) ?: return true
                val initialHandle = frame.handleOffset(hit.axis) ?: return true
                val transformation = display.transformation
                val matrix = DisplayRaycast.transformationMatrix(display)
                if (mode == TranslationMode.GLOBAL &&
                    (!validMatrix(matrix) || !validScale(transformation.scale))
                ) return true
                current.active = ActiveScaling(
                    hit.axis,
                    frame,
                    captureGridFrame(current, display, mode),
                    boundsCenter(DisplayRaycast.bounds(display)),
                    linearMatrix(matrix),
                    copyTransformation(transformation),
                    sanitizeScale(scaleComponent(transformation.scale, hit.axis)),
                    initialHandle,
                    basis.forward,
                    basis.right,
                    basis.up,
                    axisVector,
                    initialScalar,
                    Matrix4f(matrix),
                    copyTransformation(transformation)
                )
                current.hoveredAxis = hit.axis
                current.lastEye = null
                current.lastMatrix = Matrix4f(matrix)
                current.lastGridSettings = DisplayModelEditor.gridManager.settings(player)
                current.rebaseTask?.cancel()
                current.rebaseTask = null
                current.rebasePending = false
                updateAxes(current)
                updateGridVisual(current)
                current.active?.let { showCurrentSize(current, display, it) }
                updateOccluders(current, eye)
                return true
            }
        }

        val suppressCreatorClick = current != null && creatorBlockInteraction &&
            findScalingAxisHit(current, ray) != null
        val displayHit = DisplayRaycast.raycastDisplays(
            player.world,
            eye,
            eye.direction,
            REACH
        ) ?: return suppressCreatorClick
        if (occlusionDistance != null &&
            displayHit.position.distanceSquared(eye.toVector()) > occlusionDistance * occlusionDistance
        ) return suppressCreatorClick
        val display = displayHit.display ?: return suppressCreatorClick
        if (current == null || current.targetId != display.uniqueId) {
            clear(player.uniqueId)
            createSession(player, display)
        }
        updatePlayer(player, eye)
        return true
    }

    fun onLeftClick(player: Player) {
        clear(player.uniqueId)
    }

    private fun updatePlayer(
        player: Player,
        eye: Location = player.eyeLocation,
        forceRebase: Boolean = false
    ) {
        if (scaleTool(player) == null) {
            clear(player.uniqueId)
            return
        }
        val session = sessions[player.uniqueId] ?: return
        if (!validSession(session)) {
            clear(player.uniqueId)
            return
        }
        if (session.active != null) {
            if (session.rebasePending && !forceRebase) {
                updateOccluders(session, eye)
                return
            }
            if (forceRebase || session.rebasePending) {
                session.rebasePending = false
                val display = targetDisplay(session) ?: run {
                    clear(player.uniqueId)
                    return
                }
                rebase(session, display, eye)
            } else {
                scaleActive(player, eye)
            }
            return
        }
        session.rebasePending = false
        val display = targetDisplay(session) ?: run {
            clear(player.uniqueId)
            return
        }
        val matrix = DisplayRaycast.transformationMatrix(display)
        val gridSettings = DisplayModelEditor.gridManager.settings(player)
        val matrixChanged = session.lastMatrix?.let { !matricesEqual(matrix, it) } ?: true
        if (session.lastEye == eye && !matrixChanged && session.lastGridSettings == gridSettings) {
            updateOccluders(session, eye)
            return
        }
        session.lastEye = eye.clone()
        session.lastMatrix = Matrix4f(matrix)
        session.lastGridSettings = gridSettings
        session.gridVisualizer.clear()
        session.hoveredAxis = findScalingAxisHit(session, cursorRay(eye))?.axis
        updateAxes(session)
        updateOccluders(session, eye)
    }

    private fun createSession(player: Player, display: Display) {
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return
        val origin = DisplayOwnership.origin(display) ?: return
        normalizeOrigin(display, origin)
        val session = ScalingSession(player, display.uniqueId, origin)
        ScaleAxis.entries.forEach { spawnAxis(session, it) }
        sessions[player.uniqueId] = session
    }

    private fun spawnAxis(session: ScalingSession, axis: ScaleAxis): ItemDisplay {
        val item = DisplayModelEditor.temporaryDisplayManager.spawn(
            session.player,
            session.origin,
            ItemStack(axis.material)
        )
        item.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.FIXED
        item.brightness = Display.Brightness(DEFAULT_BRIGHTNESS, DEFAULT_BRIGHTNESS)
        session.axes[axis] = item
        return item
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

    private fun validSession(session: ScalingSession): Boolean {
        val player = session.player
        if (!player.isOnline || scaleTool(player) == null) return false
        val display = targetDisplay(session) ?: return false
        if (display.world != player.world || display.world != session.origin.world) return false
        if (display.location.distanceSquared(session.origin) > LOCATION_EPSILON_SQUARED) return false
        return DisplayRaycast.TEMPORARY_TAG !in display.scoreboardTags
    }

    private fun targetDisplay(session: ScalingSession): Display? =
        Bukkit.getEntity(session.targetId) as? Display

    private fun scaleTool(player: Player): ScaleTool? = RebarItem.fromStack(
        player.inventory.itemInMainHand,
        ScaleTool::class.java
    )

    private fun currentFrame(session: ScalingSession, display: Display): GizmoFrame {
        val mode = session.active?.frame?.mode
            ?: scaleTool(session.player)?.currentMode()
            ?: TranslationMode.GLOBAL
        return computeFrame(display, mode)
    }

    private fun computeFrame(display: Display, mode: TranslationMode): GizmoFrame {
        val transformation = display.transformation
        val matrix = DisplayRaycast.transformationMatrix(display)
        val bounds = DisplayRaycast.bounds(display)
        val directions = ScaleAxis.entries.mapNotNull { axis ->
            axisDirection(axis, transformation, mode)?.let { axis to it }
        }.toMap()
        val lengths = ScaleAxis.entries.associate { axis ->
            val size = when (mode) {
                TranslationMode.GLOBAL -> globalHandleSize(matrix, bounds, axis)
                TranslationMode.LOCAL -> localHandleSize(bounds, transformation.scale, axis)
            }
            axis to axisLength(size)
        }
        return GizmoFrame(
            mode,
            displayCenter(display, matrix),
            lengths,
            axisThickness(matrix, bounds),
            directions
        )
    }

    private fun captureGridFrame(
        session: ScalingSession,
        display: Display,
        mode: TranslationMode
    ): GridMath.GridFrame? = try {
        if (mode == TranslationMode.GLOBAL) {
            GridMath.globalFrame(display.world)
        } else {
            GridMath.localFrame(
                session.origin,
                Matrix4f().rotate(display.transformation.leftRotation)
            )
        }
    } catch (_: RuntimeException) {
        null
    }

    private fun updateAxes(session: ScalingSession) {
        val display = targetDisplay(session) ?: return
        val frame = currentFrame(session, display)
        val origin = Vector3f(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )
        ScaleAxis.entries.forEach { axis ->
            val direction = frame.directions[axis]
            if (direction == null) {
                session.axes.remove(axis)?.let {
                    DisplayModelEditor.temporaryDisplayManager.remove(session.player, it)
                }
                return@forEach
            }
            val item = session.axes[axis] ?: spawnAxis(session, axis)
            val endpoint = frame.handle(axis) ?: return@forEach
            val translation = Vector3f(endpoint).sub(origin)
            TransformationUpdates.writeDisplay(
                item,
                session.origin,
                Transformation(
                    translation,
                    AxisAngle4f(),
                    Vector3f(frame.thickness * 2.0f),
                    AxisAngle4f()
                )
            )
            val brightness = when (axis) {
                session.active?.axis -> ACTIVE_BRIGHTNESS
                session.hoveredAxis -> HOVER_BRIGHTNESS
                else -> DEFAULT_BRIGHTNESS
            }
            item.brightness = Display.Brightness(brightness, brightness)
        }
    }

    private fun displayCenter(display: Display, matrix: Matrix4f, location: Location = display.location): Vector3f {
        val center = boundsCenter(DisplayRaycast.bounds(display)).mulPosition(matrix)
        return center.add(location.x.toFloat(), location.y.toFloat(), location.z.toFloat())
    }

    private fun boundsCenter(bounds: BoundingBox): Vector3f = Vector3f(
        ((bounds.min.x + bounds.max.x) * 0.5).toFloat(),
        ((bounds.min.y + bounds.max.y) * 0.5).toFloat(),
        ((bounds.min.z + bounds.max.z) * 0.5).toFloat()
    )

    private fun axisDirection(
        axis: ScaleAxis,
        transformation: Transformation,
        mode: TranslationMode
    ): Vector3f? {
        if (mode == TranslationMode.GLOBAL) return Vector3f(axis.direction)
        val direction = Vector3f(axis.direction).mulDirection(
            Matrix4f().rotate(transformation.leftRotation)
        )
        if (direction.lengthSquared() == 0.0f || !direction.isFinite()) return null
        return direction.normalize()
    }

    private fun cursorRay(location: Location): ScalingCursorRay {
        val direction = location.direction
        if (direction.lengthSquared() == 0.0) direction.setX(1.0)
        direction.normalize()
        return ScalingCursorRay(
            Vector3f(location.x.toFloat(), location.y.toFloat(), location.z.toFloat()),
            Vector3f(direction.x.toFloat(), direction.y.toFloat(), direction.z.toFloat()).normalize()
        )
    }

    private fun findScalingAxisHit(
        session: ScalingSession,
        ray: ScalingCursorRay,
        occlusionDistance: Double? = null
    ): ScalingAxisHit? {
        val display = targetDisplay(session) ?: return null
        val frame = currentFrame(session, display)
        return frame.directions.keys.mapNotNull { axis ->
            val endpoint = frame.handle(axis) ?: return@mapNotNull null
            val rayScalar = Vector3f(endpoint).sub(ray.origin).dot(ray.direction)
            if (rayScalar < 0.0f || rayScalar > REACH.toFloat() ||
                (occlusionDistance != null && rayScalar.toDouble() > occlusionDistance)
            ) return@mapNotNull null
            val rayPoint = Vector3f(ray.origin).add(Vector3f(ray.direction).mul(rayScalar))
            val distanceSquared = endpoint.distanceSquared(rayPoint)
            val hitRadius = maxOf(AXIS_HIT_RADIUS, frame.thickness)
            if (distanceSquared > hitRadius * hitRadius) return@mapNotNull null
            ScalingAxisHit(axis, distanceSquared)
        }.minByOrNull { it.distanceSquared }
    }

    private fun axisLength(matrix: Matrix4f, bounds: BoundingBox): Float =
        axisLength(displaySize(matrix, bounds))

    private fun axisLength(size: Float): Float {
        if (!size.isFinite()) return MIN_AXIS_LENGTH
        return (0.5 * ln(1.0 + size * 4.0))
            .coerceIn(MIN_AXIS_LENGTH.toDouble(), MAX_AXIS_LENGTH.toDouble())
            .toFloat()
    }

    private fun rawAxisLength(size: Float): Float {
        if (!size.isFinite() || size < 0.0f) return Float.NaN
        return (0.5 * ln(1.0 + size * 4.0)).toFloat()
    }

    private fun axisThickness(matrix: Matrix4f, bounds: BoundingBox): Float {
        val size = displaySize(matrix, bounds)
        return (0.04 * ln(1.0 + size * 10.0)).coerceIn(0.02, 0.08).toFloat()
    }

    private fun boundsSize(bounds: BoundingBox): Float = maxOf(
        bounds.max.x - bounds.min.x,
        bounds.max.y - bounds.min.y,
        bounds.max.z - bounds.min.z
    ).toFloat()

    private fun displaySize(matrix: Matrix4f, bounds: BoundingBox): Float {
        val scale = matrix.getScale(Vector3f())
        val largestScale = maxOf(abs(scale.x), abs(scale.y), abs(scale.z))
        return boundsSize(bounds) * largestScale
    }

    private fun globalHandleSize(matrix: Matrix4f, bounds: BoundingBox, axis: ScaleAxis): Float =
        boundsSize(bounds) * axisRow(matrix, axis).length()

    private fun localHandleSize(bounds: BoundingBox, scale: Vector3f, axis: ScaleAxis): Float =
        boundsSize(bounds) * abs(scaleComponent(scale, axis))

    private fun updateOccluders(session: ScalingSession, eye: Location) {
        val axis = session.active?.axis ?: session.hoveredAxis
        if (axis == null) {
            restoreOccluders(session)
            return
        }
        val display = targetDisplay(session) ?: return
        val center = displayCenter(display, DisplayRaycast.transformationMatrix(display))
        if (eye.world != display.world) {
            restoreOccluders(session)
            return
        }
        DisplayModelEditor.occluderManager.update(ownerKey(session), occludingBlocks(eye, center))
    }

    private fun occludingBlocks(eye: Location, target: Vector3f): Set<Block> {
        val world = eye.world
        val start = Vector3f(eye.x.toFloat(), eye.y.toFloat(), eye.z.toFloat())
        val offset = Vector3f(target).sub(start)
        val distance = offset.length()
        if (distance == 0.0f || !distance.isFinite()) return emptySet()
        val direction = Vector3f(offset).div(distance)
        val steps = ceil(distance / OCCLUDER_STEP).toInt().coerceAtLeast(1)
        val stepDistance = distance / steps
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

    private fun ownerKey(session: ScalingSession): String = "scaling:${session.player.uniqueId}"

    private fun restoreOccluders(session: ScalingSession) {
        DisplayModelEditor.occluderManager.clear(ownerKey(session))
    }

    private fun clear(playerId: UUID) {
        val session = sessions.remove(playerId)
        val player = session?.player ?: Bukkit.getPlayer(playerId)
        if (session != null) clearCurrentSize(session) else player?.clearPersistentActionBar()
        if (session == null) return
        session.rebaseTask?.cancel()
        session.rebaseTask = null
        session.rebasePending = false
        restoreOccluders(session)
        session.gridVisualizer.clear()
        session.axes.values.forEach { display ->
            DisplayModelEditor.temporaryDisplayManager.remove(session.player, display)
        }
    }

    private fun stopActive(session: ScalingSession) {
        session.rebaseTask?.cancel()
        session.rebaseTask = null
        session.rebasePending = false
        session.active = null
        session.lastEye = null
        session.gridVisualizer.clear()
        clearCurrentSize(session)
    }

    private fun updateGridVisual(session: ScalingSession) {
        val active = session.active
        val frame = active?.gridFrame
        val settings = DisplayModelEditor.gridManager.settings(session.player)
        if (active == null || frame == null || !settings.enabled || !validGridSize(settings.size)) {
            session.gridVisualizer.clear()
            return
        }
        val display = targetDisplay(session)
        if (display == null) {
            session.gridVisualizer.clear()
            return
        }
        val current = currentFrame(session, display)
        val activeVector = current.directions[active.axis]
        if (activeVector == null) {
            session.gridVisualizer.clear()
            return
        }
        session.gridVisualizer.update(
            GridVisualizer.VisualSpec(
                frame = frame,
                visualOrigin = session.origin,
                activeAxis = gridAxis(active.axis),
                activeVector = activeVector,
                thickness = current.thickness
            ),
            gridPoints(active, frame, settings.size, current)
        )
    }

    private fun gridPoints(
        active: ActiveScaling,
        frame: GridMath.GridFrame,
        size: Float,
        visualFrame: GizmoFrame
    ): List<Vector3f> {
        if (!validGridSize(size)) return emptyList()
        val center = frame.worldToGrid(visualFrame.center)
        if (!center.isFinite()) return emptyList()
        val nearest = Vector3f(
            GridMath.snapScalar(center.x, size),
            GridMath.snapScalar(center.y, size),
            GridMath.snapScalar(center.z, size)
        )
        val activeAxis = gridAxis(active.axis)
        val otherAxes = listOf(Axis.X, Axis.Y, Axis.Z).filter { it != activeAxis }
        val slice = gridCoordinate(nearest, activeAxis)
        val points = mutableListOf<Vector3f>()
        for (firstOffset in -GRID_VISUAL_RADIUS..GRID_VISUAL_RADIUS) {
            for (secondOffset in -GRID_VISUAL_RADIUS..GRID_VISUAL_RADIUS) {
                val point = Vector3f(nearest)
                setGridCoordinate(
                    point,
                    otherAxes[0],
                    gridCoordinate(nearest, otherAxes[0]) + firstOffset * size
                )
                setGridCoordinate(
                    point,
                    otherAxes[1],
                    gridCoordinate(nearest, otherAxes[1]) + secondOffset * size
                )
                setGridCoordinate(point, activeAxis, slice)
                points.add(point)
            }
        }
        return points.sortedBy { it.distanceSquared(center) }.take(GridVisualizer.MAX_CROSSES)
    }

    private fun gridAxis(axis: ScaleAxis): Axis = when (axis) {
        ScaleAxis.X_POSITIVE, ScaleAxis.X_NEGATIVE -> Axis.X
        ScaleAxis.Y_POSITIVE, ScaleAxis.Y_NEGATIVE -> Axis.Y
        ScaleAxis.Z_POSITIVE, ScaleAxis.Z_NEGATIVE -> Axis.Z
    }

    private fun gridCoordinate(point: Vector3f, axis: Axis): Float = when (axis) {
        Axis.X -> point.x
        Axis.Y -> point.y
        Axis.Z -> point.z
    }

    private fun setGridCoordinate(point: Vector3f, axis: Axis, value: Float) {
        when (axis) {
            Axis.X -> point.x = value
            Axis.Y -> point.y = value
            Axis.Z -> point.z = value
        }
    }

    private fun scaleActive(player: Player, eye: Location) {
        val session = sessions[player.uniqueId] ?: return
        val active = session.active ?: return
        if (!validSession(session)) {
            clear(player.uniqueId)
            return
        }
        val display = targetDisplay(session) ?: run {
            clear(player.uniqueId)
            return
        }
        val currentMatrix = DisplayRaycast.transformationMatrix(display)
        val matrixChanged = !matricesEqual(currentMatrix, active.expectedMatrix)
        val gridSettings = DisplayModelEditor.gridManager.settings(player)
        if (!matrixChanged && session.lastGridSettings == gridSettings && session.lastEye == eye) {
            updateOccluders(session, eye)
            return
        }
        if (matrixChanged) {
            rebase(session, display, eye)
            return
        }
        val ray = cursorRay(eye)
        val cursorScalar = activeCursorScalar(active, ray) ?: run {
            rebase(session, display, eye)
            return
        }
        val delta = cursorScalar - active.initialScalar
        if (abs(delta) <= CURSOR_EPSILON) {
            session.lastEye = eye.clone()
            session.lastGridSettings = gridSettings
            updateOccluders(session, eye)
            return
        }
        val targetHandle = active.initialHandle + delta
        val factor = scaleFactor(display, active, targetHandle, delta)
        session.lastEye = eye.clone()
        session.lastGridSettings = gridSettings
        if (active.frame.mode == TranslationMode.GLOBAL) {
            if (!applyGlobal(session, display, active, factor)) {
                rejectGlobal(session, display, active, eye)
                return
            }
        } else {
            scaleLocal(session, display, active, factor)
        }
        session.lastMatrix = Matrix4f(active.expectedMatrix)
        showCurrentSize(session, display, active)
        updateAxes(session)
        updateGridVisual(session)
        updateOccluders(session, eye)
    }

    private fun globalFactor(
        session: ScalingSession,
        active: ActiveScaling,
        rawFactor: Float
    ): Float {
        val settings = DisplayModelEditor.gridManager.settings(session.player)
        if (!settings.enabled || active.gridFrame == null || !validGridSize(settings.size)) return rawFactor
        val initialMagnitude = axisRow(active.initialLinear, active.axis).length()
        if (!initialMagnitude.isFinite() || initialMagnitude <= 0.0f) return rawFactor
        val effectiveMagnitude = initialMagnitude * rawFactor
        if (!effectiveMagnitude.isFinite() || effectiveMagnitude <= 0.0f) return rawFactor
        val snappedMagnitude = GridMath.snapScale(effectiveMagnitude, settings.size)
        if (!snappedMagnitude.isFinite() || snappedMagnitude <= 0.0f) return rawFactor
        val factor = snappedMagnitude / initialMagnitude
        return factor.takeIf { it.isFinite() && it > 0.0f } ?: rawFactor
    }

    private fun applyGlobal(
        session: ScalingSession,
        display: Display,
        active: ActiveScaling,
        rawFactor: Float
    ): Boolean {
        if (!rawFactor.isFinite() || rawFactor <= 0.0f) return false
        val factor = globalFactor(session, active, rawFactor)

        val candidate = globalCandidate(session, active, factor)
        if (candidate != null && writeGlobalCandidate(session, display, active, candidate)) return true
        if (!DisplayModelEditor.gridManager.isEnabled(session.player) && factor != rawFactor) {
            val rawCandidate = globalCandidate(session, active, rawFactor)
            if (rawCandidate != null && writeGlobalCandidate(session, display, active, rawCandidate)) {
                return true
            }
        }
        val clampedCandidate = clampedGlobalCandidate(session, active, factor)
        if (clampedCandidate != null && writeGlobalCandidate(session, display, active, clampedCandidate)) {
            return true
        }
        if (!DisplayModelEditor.gridManager.isEnabled(session.player) && factor != rawFactor) {
            val clampedRawCandidate = clampedGlobalCandidate(session, active, rawFactor)
            if (clampedRawCandidate != null &&
                writeGlobalCandidate(session, display, active, clampedRawCandidate)
            ) {
                return true
            }
        }
        return restoreLastValid(session, display, active)
    }

    private fun globalCandidate(
        session: ScalingSession,
        active: ActiveScaling,
        factor: Float
    ): Matrix4f? {
        if (!factor.isFinite() || factor <= 0.0f) return null
        val scale = Vector3f(1.0f)
        setScaleComponent(scale, active.axis, factor)
        val linear = Matrix4f().scale(scale).mul(active.initialLinear)
        val scaledCenter = Vector3f(active.localCenter).mulPosition(linear)
        val pivot = active.frame.center
        val origin = session.origin
        val translation = Vector3f(
            pivot.x - origin.x.toFloat() - scaledCenter.x,
            pivot.y - origin.y.toFloat() - scaledCenter.y,
            pivot.z - origin.z.toFloat() - scaledCenter.z
        )
        val candidate = Matrix4f(linear).setTranslation(translation)
        return candidate.takeIf(::validMatrix)
    }

    private fun clampedGlobalCandidate(
        session: ScalingSession,
        active: ActiveScaling,
        factor: Float
    ): Matrix4f? {
        if (!factor.isFinite() || factor <= 0.0f || factor == 1.0f) return null
        val initial = globalCandidate(session, active, 1.0f) ?: return null
        var validFactor = 1.0f
        var invalidFactor = factor
        repeat(16) {
            val midpoint = validFactor + (invalidFactor - validFactor) * 0.5f
            if (midpoint == validFactor || midpoint == invalidFactor) return@repeat
            if (globalCandidate(session, active, midpoint) == null) {
                invalidFactor = midpoint
            } else {
                validFactor = midpoint
            }
        }
        return if (validFactor == 1.0f) initial else globalCandidate(session, active, validFactor)
    }

    private fun writeGlobalCandidate(
        session: ScalingSession,
        display: Display,
        active: ActiveScaling,
        candidate: Matrix4f
    ): Boolean {
        val (readback, transformation) = try {
            TransformationUpdates.writeMatrixTarget(display, session.origin, candidate) to
                display.transformation
        } catch (_: RuntimeException) {
            return false
        }
        if (!validMatrix(readback) || !validScale(transformation.scale) ||
            !matricesClose(candidate, readback)
        ) return false
        if ((candidate.determinant() < 0.0f) != (readback.determinant() < 0.0f)) return false
        active.expectedMatrix = readback
        active.lastValidTransformation = copyTransformation(transformation)
        return true
    }

    private fun restoreLastValid(
        session: ScalingSession,
        display: Display,
        active: ActiveScaling
    ): Boolean = try {
        active.expectedMatrix = TransformationUpdates.writeTarget(
            display,
            session.origin,
            copyTransformation(active.lastValidTransformation)
        )
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun rejectGlobal(
        session: ScalingSession,
        display: Display,
        active: ActiveScaling,
        eye: Location
    ) {
        TransformationUpdates.writeTarget(
            display,
            session.origin,
            copyTransformation(active.lastValidTransformation)
        )
        stopActive(session)
        session.hoveredAxis = null
        updateAxes(session)
        updateOccluders(session, eye)
    }

    private fun scaleLocal(
        session: ScalingSession,
        display: Display,
        active: ActiveScaling,
        factor: Float
    ) {
        val initial = active.initialTransformation
        val scale = updatedScale(session, active, factor)
        val linear = Matrix4f()
            .rotate(initial.leftRotation)
            .scale(scale)
            .rotate(initial.rightRotation)
        val scaledCenter = Vector3f(active.localCenter).mulPosition(linear)
        val pivot = active.frame.center
        val origin = session.origin
        val translation = Vector3f(
            pivot.x - origin.x.toFloat() - scaledCenter.x,
            pivot.y - origin.y.toFloat() - scaledCenter.y,
            pivot.z - origin.z.toFloat() - scaledCenter.z
        )
        val transformation = Transformation(
            translation,
            initial.leftRotation,
            scale,
            initial.rightRotation
        )
        active.expectedMatrix = TransformationUpdates.writeTarget(display, session.origin, transformation)
        active.lastValidTransformation = copyTransformation(display.transformation)
    }

    private fun updatedScale(
        session: ScalingSession,
        active: ActiveScaling,
        factor: Float
    ): Vector3f {
        val initialScale = active.initialTransformation.scale
        val scale = Vector3f(
            sanitizeScale(initialScale.x),
            sanitizeScale(initialScale.y),
            sanitizeScale(initialScale.z)
        )
        if (!factor.isFinite() || factor <= 0.0f) return scale
        val rawComponent = active.initialScale * factor
        val settings = DisplayModelEditor.gridManager.settings(session.player)
        val snappedComponent = if (settings.enabled && active.gridFrame != null &&
            validGridSize(settings.size) && rawComponent.isFinite() && rawComponent != 0.0f
        ) {
            GridMath.snapScale(rawComponent, settings.size)
        } else {
            rawComponent
        }
        val component = sanitizeScale(snappedComponent)
        setScaleComponent(scale, active.axis, component)
        return scale
    }

    private fun axisRow(matrix: Matrix4f, axis: ScaleAxis): Vector3f {
        val row = when (axis) {
            ScaleAxis.X_POSITIVE, ScaleAxis.X_NEGATIVE -> 0
            ScaleAxis.Y_POSITIVE, ScaleAxis.Y_NEGATIVE -> 1
            ScaleAxis.Z_POSITIVE, ScaleAxis.Z_NEGATIVE -> 2
        }
        return Vector3f(
            matrix.get(0, row),
            matrix.get(1, row),
            matrix.get(2, row)
        )
    }

    private fun scaleComponent(scale: Vector3f, axis: ScaleAxis): Float = when (axis) {
        ScaleAxis.X_POSITIVE, ScaleAxis.X_NEGATIVE -> scale.x
        ScaleAxis.Y_POSITIVE, ScaleAxis.Y_NEGATIVE -> scale.y
        ScaleAxis.Z_POSITIVE, ScaleAxis.Z_NEGATIVE -> scale.z
    }

    private fun setScaleComponent(scale: Vector3f, axis: ScaleAxis, value: Float) {
        when (axis) {
            ScaleAxis.X_POSITIVE, ScaleAxis.X_NEGATIVE -> scale.x = value
            ScaleAxis.Y_POSITIVE, ScaleAxis.Y_NEGATIVE -> scale.y = value
            ScaleAxis.Z_POSITIVE, ScaleAxis.Z_NEGATIVE -> scale.z = value
        }
    }

    private fun validGridSize(value: Float): Boolean = value.isFinite() && value > 0.0f

    private fun sanitizeScale(value: Float): Float {
        if (value.isNaN()) return 1.0f
        if (value == Float.POSITIVE_INFINITY) return MAX_SCALE
        if (value == Float.NEGATIVE_INFINITY) return -MAX_SCALE
        val magnitude = abs(value).coerceIn(MIN_SCALE, MAX_SCALE)
        val negative = value < 0.0f || (value == 0.0f && value.toRawBits() < 0)
        return if (negative) -magnitude else magnitude
    }

    private fun linearMatrix(matrix: Matrix4f): Matrix4f =
        Matrix4f(matrix).setTranslation(0.0f, 0.0f, 0.0f)

    private fun copyTransformation(transformation: Transformation): Transformation = Transformation(
        Vector3f(transformation.translation),
        Quaternionf(transformation.leftRotation),
        Vector3f(transformation.scale),
        Quaternionf(transformation.rightRotation)
    )

    private fun validMatrix(matrix: Matrix4f): Boolean {
        for (column in 0..3) {
            for (row in 0..3) {
                if (!matrix.get(column, row).isFinite()) return false
            }
        }
        if (matrix.m03() != 0.0f || matrix.m13() != 0.0f ||
            matrix.m23() != 0.0f || matrix.m33() != 1.0f
        ) return false
        val determinant = matrix.determinant()
        if (!determinant.isFinite() || determinant == 0.0f) return false
        return validScale(matrix.getScale(Vector3f()))
    }

    private fun validScale(scale: Vector3f): Boolean =
        validMatrixScale(scale.x) && validMatrixScale(scale.y) && validMatrixScale(scale.z)

    private fun validMatrixScale(value: Float): Boolean {
        if (!value.isFinite()) return false
        val magnitude = abs(value)
        return magnitude >= MIN_SCALE && magnitude <= MAX_SCALE
    }

    private fun matricesClose(first: Matrix4f, second: Matrix4f): Boolean {
        val tolerance = READBACK_EPSILON * maxOf(matrixMagnitude(first), matrixMagnitude(second))
        for (column in 0..3) {
            for (row in 0..3) {
                val difference = abs(first.get(column, row) - second.get(column, row))
                if (!difference.isFinite() || difference > tolerance) return false
            }
        }
        return true
    }

    private fun matrixMagnitude(matrix: Matrix4f): Float {
        var magnitude = 1.0f
        for (column in 0..2) {
            for (row in 0..3) {
                magnitude = maxOf(magnitude, abs(matrix.get(column, row)))
            }
        }
        return magnitude
    }

    private fun matricesEqual(first: Matrix4f, second: Matrix4f): Boolean {
        for (column in 0..3) {
            for (row in 0..3) {
                val difference = abs(first.get(column, row) - second.get(column, row))
                if (!difference.isFinite() || difference > TRANSFORM_EPSILON) return false
            }
        }
        return true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        if (event is PlayerTeleportEvent) return
        val eye = event.to.clone().add(0.0, event.player.eyeHeight, 0.0)
        updatePlayer(event.player, eye)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerTeleport(event: PlayerTeleportEvent) {
        requestRebase(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onToggleSneak(event: PlayerToggleSneakEvent) {
        requestRebase(event.player)
    }

    private fun requestRebase(player: Player) {
        val session = sessions[player.uniqueId] ?: return
        if (session.active == null) return
        session.rebasePending = true
        session.rebaseTask?.cancel()
        session.rebaseTask = plugin.server.scheduler.runTask(plugin, Runnable {
            session.rebaseTask = null
            if (sessions[player.uniqueId] !== session) return@Runnable
            val eye = player.eyeLocation
            updatePlayer(player, eye, forceRebase = true)
        })
    }

    private fun rebase(session: ScalingSession, display: Display, eye: Location) {
        val active = session.active ?: return
        val transformation = display.transformation
        val matrix = DisplayRaycast.transformationMatrix(display)
        if (active.frame.mode == TranslationMode.GLOBAL &&
            (!validMatrix(matrix) || !validScale(transformation.scale))
        ) {
            rejectGlobal(session, display, active, eye)
            return
        }
        val frame = computeFrame(display, active.frame.mode)
        val axisVector = frame.directions[active.axis]
        val basis = cameraBasis(eye)
        val ray = cursorRay(eye)
        val scalar = axisVector?.let { startingScalar(ray, frame.center, basis, it) }
        if (axisVector == null || scalar == null) {
            stopActive(session)
            session.hoveredAxis = null
            updateAxes(session)
            updateOccluders(session, eye)
            return
        }
        val initialHandle = frame.handleOffset(active.axis) ?: run {
            stopActive(session)
            session.hoveredAxis = null
            updateAxes(session)
            updateOccluders(session, eye)
            return
        }
        session.active = ActiveScaling(
            active.axis,
            frame,
            captureGridFrame(session, display, active.frame.mode),
            boundsCenter(DisplayRaycast.bounds(display)),
            linearMatrix(matrix),
            copyTransformation(transformation),
            sanitizeScale(scaleComponent(transformation.scale, active.axis)),
            initialHandle,
            basis.forward,
            basis.right,
            basis.up,
            axisVector,
            scalar,
            Matrix4f(matrix),
            copyTransformation(transformation)
        )
        session.hoveredAxis = active.axis
        session.lastEye = null
        session.lastMatrix = Matrix4f(matrix)
        session.lastGridSettings = DisplayModelEditor.gridManager.settings(session.player)
        updateAxes(session)
        updateGridVisual(session)
        session.active?.let { showCurrentSize(session, display, it) }
        updateOccluders(session, eye)
    }

    private fun showCurrentSize(session: ScalingSession, display: Display, active: ActiveScaling) {
        val matrix = DisplayRaycast.transformationMatrix(display)
        val size = displaySize(matrix, DisplayRaycast.bounds(display))
        val axisScale = scaleComponent(display.transformation.scale, active.axis)
        if (!size.isFinite() || !axisScale.isFinite()) return
        session.player.sendPersistentActionBar(ScaleTool.sizeComponent(size, axisScale))
    }

    private fun clearCurrentSize(session: ScalingSession) {
        session.player.clearPersistentActionBar()
        if (session.player.isOnline) {
            DisplayModelEditor.selectionManager.refreshHoverLabel(session.player)
        }
    }

    private fun activeCursorScalar(active: ActiveScaling, ray: ScalingCursorRay): Float? {
        if (abs(active.axisVector.dot(active.planeNormal)) > PLANE_AXIS_PARALLEL) {
            return fallbackScalar(active, ray)
        }
        val intersection = rayPlaneScalar(
            ray,
            active.frame.center,
            active.planeNormal,
            active.axisVector
        ) ?: return null
        val delta = intersection - active.initialScalar
        if (!delta.isFinite()) return null
        return active.initialScalar + delta.coerceIn(-MAX_CURSOR_DELTA, MAX_CURSOR_DELTA)
    }

    private fun fallbackScalar(active: ActiveScaling, ray: ScalingCursorRay): Float {
        val speed = if (abs(active.initialScale) < SMALL_SIZE_SCALE) {
            SMALL_SIZE_FALLBACK_SPEED
        } else {
            FALLBACK_SPEED
        }
        val delta = fallbackDelta(
            ray,
            active.planeNormal,
            active.axisVector,
            active.initialRight,
            active.initialUp,
            speed
        )
        return if (delta.isFinite()) delta.coerceIn(-MAX_CURSOR_DELTA, MAX_CURSOR_DELTA) else 0.0f
    }

    private fun fallbackDelta(
        ray: ScalingCursorRay,
        planeNormal: Vector3f,
        axisVector: Vector3f,
        initialRight: Vector3f,
        initialUp: Vector3f,
        speed: Float
    ): Float {
        val axisX = axisVector.dot(initialRight)
        val axisY = axisVector.dot(initialUp)
        val screenLengthSquared = axisX * axisX + axisY * axisY
        val deltaForward = Vector3f(ray.direction).sub(planeNormal)
        val mouseX = deltaForward.dot(initialRight)
        val mouseY = deltaForward.dot(initialUp)
        if (screenLengthSquared < MIN_SCREEN_AXIS) {
            val sign = if (axisVector.dot(planeNormal) >= 0.0f) 1.0f else -1.0f
            return mouseY * sign * speed
        }
        return (mouseX * axisX + mouseY * axisY) / maxOf(screenLengthSquared, 0.25f) * speed
    }

    private fun cameraBasis(location: Location): ScalingCameraBasis {
        val direction = location.direction
        if (direction.lengthSquared() == 0.0) direction.setX(1.0)
        direction.normalize()
        val forward = Vector3f(
            direction.x.toFloat(),
            direction.y.toFloat(),
            direction.z.toFloat()
        ).normalize()
        val yaw = Math.toRadians(location.yaw.toDouble())
        val right = Vector3f(
            -kotlin.math.cos(yaw).toFloat(),
            0.0f,
            -kotlin.math.sin(yaw).toFloat()
        ).normalize()
        val up = Vector3f(right).cross(forward).normalize()
        return ScalingCameraBasis(forward, right, up)
    }

    private fun startingScalar(
        ray: ScalingCursorRay,
        center: Vector3f,
        basis: ScalingCameraBasis,
        axisVector: Vector3f
    ): Float? {
        if (abs(axisVector.dot(basis.forward)) > PLANE_AXIS_PARALLEL) return 0.0f
        return rayPlaneScalar(ray, center, basis.forward, axisVector)
    }

    private fun rayPlaneScalar(
        ray: ScalingCursorRay,
        planePoint: Vector3f,
        planeNormal: Vector3f,
        axisVector: Vector3f
    ): Float? {
        val denominator = ray.direction.dot(planeNormal)
        if (abs(denominator) < RAY_PLANE_EPSILON || !denominator.isFinite()) return null
        val rawDistance = Vector3f(planePoint).sub(ray.origin).dot(planeNormal) / denominator
        if (!rawDistance.isFinite() || rawDistance < -RAY_PLANE_EPSILON) return null
        val distance = rawDistance.coerceAtLeast(0.0f)
        val point = Vector3f(ray.origin).add(Vector3f(ray.direction).mul(distance))
        return Vector3f(point).sub(planePoint).dot(axisVector).takeIf { it.isFinite() }
    }

    private fun scaleFactor(
        display: Display,
        active: ActiveScaling,
        targetHandle: Float,
        delta: Float
    ): Float {
        if (!targetHandle.isFinite() || !delta.isFinite()) return 1.0f
        if (abs(delta) <= CURSOR_EPSILON) return 1.0f
        val bounds = DisplayRaycast.bounds(display)
        val rawInitialOffset = rawHandleOffset(active, 1.0f, bounds)
        if (!rawInitialOffset.isFinite() || !targetHandle.isFinite()) return 1.0f
        val smallSize = rawInitialOffset <= MIN_AXIS_LENGTH + HANDLE_EPSILON
        val initiallySaturated = rawInitialOffset < MIN_AXIS_LENGTH - HANDLE_EPSILON ||
            rawInitialOffset > MAX_AXIS_LENGTH + HANDLE_EPSILON
        val (minFactor, maxFactor) = factorBounds(active)
        if (smallSize || initiallySaturated) return reducedDeltaFactor(active, delta)
        val initialProbe = rawHandleOffset(active, 1.01f, bounds)
        if (!initialProbe.isFinite() ||
            abs(initialProbe - rawInitialOffset) <= HANDLE_EPSILON
        ) return reducedDeltaFactor(active, delta)
        if (targetHandle <= 0.0f) return minFactor

        val lowOffset = handleOffsetForFactor(active, minFactor, bounds)
        val highOffset = handleOffsetForFactor(active, maxFactor, bounds)
        if (!lowOffset.isFinite() || !highOffset.isFinite() ||
            highOffset <= lowOffset + HANDLE_EPSILON
        ) return reducedDeltaFactor(active, delta)
        val wanted = targetHandle.coerceIn(lowOffset, highOffset)
        if (wanted <= lowOffset) return minFactor
        if (wanted >= highOffset) return maxFactor

        var low = minFactor
        var high = maxFactor
        repeat(HANDLE_SEARCH_ITERATIONS) {
            val midpoint = sqrt(low.toDouble() * high.toDouble()).toFloat()
            val offset = handleOffsetForFactor(active, midpoint, bounds)
            if (!offset.isFinite()) return reducedDeltaFactor(active, delta)
            if (offset < wanted) low = midpoint else high = midpoint
        }
        val factor = sqrt(low.toDouble() * high.toDouble()).toFloat()
        return if (factor.isFinite() && factor > 0.0f) factor else reducedDeltaFactor(active, delta)
    }

    /** Anchors a monotonic candidate handle function to the visible handle captured at drag start. */
    private fun handleOffsetForFactor(active: ActiveScaling, factor: Float, bounds: BoundingBox): Float {
        val initial = rawHandleOffset(active, 1.0f, bounds)
        val offset = rawHandleOffset(active, factor, bounds)
        if (!initial.isFinite() || initial <= 0.0f || !offset.isFinite()) return Float.NaN
        return active.initialHandle * (offset / initial)
    }

    private fun candidateScale(active: ActiveScaling, factor: Float): Vector3f {
        val initial = active.initialTransformation
        val scale = Vector3f(
            sanitizeScale(initial.scale.x),
            sanitizeScale(initial.scale.y),
            sanitizeScale(initial.scale.z)
        )
        setScaleComponent(scale, active.axis, sanitizeScale(active.initialScale * factor))
        return scale
    }

    private fun candidateLinear(active: ActiveScaling, factor: Float): Matrix4f {
        if (active.frame.mode == TranslationMode.GLOBAL) {
            val scale = Vector3f(1.0f)
            setScaleComponent(scale, active.axis, factor)
            return Matrix4f().scale(scale).mul(active.initialLinear)
        }
        val initial = active.initialTransformation
        return Matrix4f()
            .rotate(initial.leftRotation)
            .scale(candidateScale(active, factor))
            .rotate(initial.rightRotation)
    }

    private fun rawHandleOffset(active: ActiveScaling, factor: Float, bounds: BoundingBox): Float {
        if (!factor.isFinite() || factor <= 0.0f) return Float.NaN
        val size = when (active.frame.mode) {
            TranslationMode.GLOBAL -> globalHandleSize(
                candidateLinear(active, factor),
                bounds,
                active.axis
            )
            TranslationMode.LOCAL -> localHandleSize(bounds, candidateScale(active, factor), active.axis)
        }
        if (!size.isFinite()) return Float.NaN
        val offset = rawAxisLength(size)
        return if (offset.isFinite() && offset >= 0.0f) offset else Float.NaN
    }

    private fun factorBounds(active: ActiveScaling): Pair<Float, Float> {
        val magnitude = abs(active.initialScale).coerceAtLeast(MIN_SCALE)
        val minFactor = (MIN_SCALE / magnitude).coerceIn(MIN_FACTOR, MAX_FACTOR)
        val maxFactor = (MAX_SCALE / magnitude).coerceIn(minFactor, MAX_FACTOR)
        return minFactor to maxFactor
    }

    private fun reducedDeltaFactor(active: ActiveScaling, delta: Float): Float {
        val (minFactor, maxFactor) = factorBounds(active)
        val safeDelta = if (delta.isFinite()) {
            delta.coerceIn(-MAX_CURSOR_DELTA, MAX_CURSOR_DELTA)
        } else {
            0.0f
        }
        val factor = (1.0f + safeDelta * SMALL_SIZE_DELTA_SCALE).coerceIn(minFactor, maxFactor)
        return if (factor.isFinite() && factor > 0.0f) factor else minFactor
    }

    @EventHandler
    fun onScroll(event: PlayerItemHeldEvent) {
        val tool = RebarItem.fromStack(
            event.player.inventory.getItem(event.previousSlot),
            ScaleTool::class.java
        ) ?: return
        clear(event.player.uniqueId)
        if (!event.player.isSneaking) return
        event.isCancelled = true
        tool.toggleMode()
        event.player.sendHumanizedActionBar(ModeLore.option(tool.currentMode()))
    }

    @EventHandler
    fun onInventoryChange(event: PlayerInventorySlotChangeEvent) {
        if (event.slot != event.player.inventory.heldItemSlot) return
        val previous = RebarItem.fromStack(event.oldItemStack, ScaleTool::class.java) ?: return
        val current = RebarItem.fromStack(event.newItemStack, ScaleTool::class.java)
        if (current == null || current.currentMode() != previous.currentMode()) clear(event.player.uniqueId)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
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
        plugin.server.onlinePlayers.forEach { it.clearPersistentActionBar() }
        clearPersistentActionBarMessages()
        DisplayModelEditor.occluderManager.clearAll()
    }

    companion object {
        private const val REACH = 5.0
        private val MAX_CURSOR_DELTA = REACH.toFloat()
        private const val PLANE_AXIS_PARALLEL = 0.95f
        private const val MIN_SCREEN_AXIS = 0.02f
        private const val FALLBACK_SPEED = 4.0f
        private const val SMALL_SIZE_FALLBACK_SPEED = 1.0f
        private const val RAY_PLANE_EPSILON = 0.05f
        private const val AXIS_HIT_RADIUS = 0.12f
        private const val DEFAULT_BRIGHTNESS = 5
        private const val HOVER_BRIGHTNESS = 10
        private const val ACTIVE_BRIGHTNESS = 15
        private const val OCCLUDER_STEP = 0.1f
        private const val UPDATE_PERIOD_TICKS = 2L
        private const val GRID_VISUAL_RADIUS = 2
        private const val MIN_AXIS_LENGTH = 0.35f
        private const val MAX_AXIS_LENGTH = 1.2f
        private const val HANDLE_EPSILON = 0.0001f
        private const val CURSOR_EPSILON = 0.0001f
        private const val SMALL_SIZE_SCALE = 0.05f
        private const val SMALL_SIZE_DELTA_SCALE = 0.1f
        private const val MIN_FACTOR = 0.0001f
        private const val MAX_FACTOR = 10000.0f
        private const val HANDLE_SEARCH_ITERATIONS = 24
        private const val MIN_SCALE = 0.01f
        private const val MAX_SCALE = 100.0f
        private const val READBACK_EPSILON = 0.001f
        private const val TRANSFORM_EPSILON = 0.0001f
        private const val LOCATION_EPSILON_SQUARED = 0.000001
    }
}
