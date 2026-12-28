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

private const val HANDLE_DISTANCE = TransformMath.HANDLE_DISTANCE
private const val MIN_SCALE_HANDLE_LENGTH = TransformMath.MIN_HANDLE_LENGTH

private fun renderedAxisLength(size: Float): Float {
    if (!size.isFinite()) return MIN_SCALE_HANDLE_LENGTH
    return maxOf(size, MIN_SCALE_HANDLE_LENGTH)
}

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
        return Vector3f(center).add(
            Vector3f(direction).mul(renderedAxisLength(length) * HANDLE_DISTANCE)
        )
    }

    fun rawHandleOffset(axis: ScaleAxis): Float? = lengths[axis]?.let { it * HANDLE_DISTANCE }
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
    var originalTransformation: Transformation,
    val axes: MutableMap<ScaleAxis, ItemDisplay> = mutableMapOf()
) {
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
                val initialHandle = frame.rawHandleOffset(hit.axis) ?: return true
                val initialScalar = startingScalar(ray, frame.center, axisVector, initialHandle) ?: return true
                val transformation = display.transformation
                val matrix = DisplayRaycast.transformationMatrix(display)
                if (mode == TranslationMode.GLOBAL &&
                    (!validMatrix(matrix) || !validScale(transformation.scale))
                ) return true
                current.originalTransformation = TransformationUpdates.copyTransformation(display.transformation)
                current.active = ActiveScaling(
                    hit.axis,
                    frame,
                    captureGridFrame(current, display, mode),
                    boundsCenter(DisplayRaycast.bounds(display)),
                    linearMatrix(matrix),
                    TransformationUpdates.copyTransformation(transformation),
                    sanitizeScale(scaleComponent(transformation.scale, hit.axis)),
                    initialHandle,
                    basis.forward,
                    basis.right,
                    basis.up,
                    axisVector,
                    initialScalar,
                    Matrix4f(matrix),
                    TransformationUpdates.copyTransformation(transformation)
                )
                current.hoveredAxis = hit.axis
                current.lastEye = null
                current.lastMatrix = Matrix4f(matrix)
                current.lastGridSettings = DisplayModelEditor.gridManager.settings(player)
                current.rebaseTask?.cancel()
                current.rebaseTask = null
                current.rebasePending = false
                updateAxes(current)
                current.active?.let { showCurrentSize(current, display, it) }
                updateOccluders(current, eye)
                return true
            }
        }

        val suppressCreatorClick = current != null && creatorBlockInteraction &&
            findScalingAxisHit(current, ray) != null
        val displayHit = DisplayRaycast.raycastForEdit(player, REACH) ?: return suppressCreatorClick
        if (occlusionDistance != null &&
            displayHit.position.distanceSquared(eye.toVector()) > occlusionDistance * occlusionDistance
        ) return suppressCreatorClick
        val display = displayHit.display ?: return suppressCreatorClick
        if (DisplayRaycast.TUNNELING_TAG in display.scoreboardTags) {
            DisplayModelEditor.selectionManager.restoreTunneledDisplay(player, display)
        }
        if (current == null || current.targetId != display.uniqueId) {
            clear(player.uniqueId)
            createSession(player, display)
        }
        updatePlayer(player, eye)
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
        session.hoveredAxis = findScalingAxisHit(session, cursorRay(eye))?.axis
        updateAxes(session)
        updateOccluders(session, eye)
    }

    private fun createSession(player: Player, display: Display) {
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return
        val origin = DisplayOwnership.origin(display) ?: return
        normalizeOrigin(display, origin)
        val session = ScalingSession(
            player,
            display.uniqueId,
            origin,
            TransformationUpdates.copyTransformation(display.transformation)
        )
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
            axis to size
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
    ): GridMath.GridFrame = if (mode == TranslationMode.GLOBAL) {
        GridMath.globalFrame(display.world)
    } else {
        GridMath.rawLocalFrame(
            session.origin,
            Matrix4f()
                .rotate(display.transformation.leftRotation)
                .scale(Vector3f(boundsSize(DisplayRaycast.bounds(display))))
        )
    }

    private fun updateAxes(session: ScalingSession) {
        val display = targetDisplay(session) ?: return
        val frame = currentFrame(session, display)
        val origin = Vector3f(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )
        val displayRotation = Quaternionf(display.transformation.leftRotation)
            .mul(display.transformation.rightRotation)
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
                    AxisAngle4f(displayRotation),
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

    private fun axisThickness(matrix: Matrix4f, bounds: BoundingBox): Float {
        val size = displaySize(matrix, bounds)
        return (0.02 * ln(1.0 + size * 10.0)).coerceIn(0.01, 0.04).toFloat()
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
        val session = sessions.remove(playerId) ?: return
        clearCurrentSize(session)
        session.rebaseTask?.cancel()
        session.rebaseTask = null
        session.rebasePending = false
        restoreOccluders(session)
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
        clearCurrentSize(session)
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
        session.lastEye = eye.clone()
        session.lastGridSettings = gridSettings
        if (active.frame.mode == TranslationMode.GLOBAL) {
            val initialWorldSize = active.frame.lengths[active.axis] ?: return
            val factor = TransformMath.globalScaleFactor(
                cursorScalar,
                initialWorldSize,
                active.initialScale
            )
            if (!applyGlobal(session, display, active, factor)) {
                rejectGlobal(session, display, active, eye)
                return
            }
        } else {
            scaleLocal(session, display, active, cursorScalar)
        }
        session.lastMatrix = Matrix4f(active.expectedMatrix)
        showCurrentSize(session, display, active)
        updateAxes(session)
        updateOccluders(session, eye)
    }

    private fun globalFactor(
        session: ScalingSession,
        active: ActiveScaling,
        rawFactor: Float
    ): Float {
        val settings = DisplayModelEditor.gridManager.settings(session.player)
        if (!settings.enabled || session.player.isSneaking || active.gridFrame == null || !validGridSize(settings.size)) return rawFactor
        val initialMagnitude = active.frame.lengths[active.axis] ?: return rawFactor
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
        active.lastValidTransformation = TransformationUpdates.copyTransformation(transformation)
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
            TransformationUpdates.copyTransformation(active.lastValidTransformation)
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
            TransformationUpdates.copyTransformation(active.lastValidTransformation)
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
        cursorScalar: Float
    ) {
        val initial = active.initialTransformation
        val baseSize = boundsSize(DisplayRaycast.bounds(display))
        val scale = updatedScale(session, active, cursorScalar, baseSize)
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
        active.lastValidTransformation = TransformationUpdates.copyTransformation(display.transformation)
    }

    private fun updatedScale(
        session: ScalingSession,
        active: ActiveScaling,
        cursorScalar: Float,
        baseSize: Float
    ): Vector3f {
        val initialScale = active.initialTransformation.scale
        val scale = Vector3f(
            sanitizeScale(initialScale.x),
            sanitizeScale(initialScale.y),
            sanitizeScale(initialScale.z)
        )
        if (!cursorScalar.isFinite()) return scale
        val rawComponent = TransformMath.absoluteScale(cursorScalar, baseSize)
        val settings = DisplayModelEditor.gridManager.settings(session.player)
        val snappedComponent = if (settings.enabled && !session.player.isSneaking && active.gridFrame != null &&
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
        session.active = active.copy(
            expectedMatrix = Matrix4f(matrix),
            lastValidTransformation = TransformationUpdates.copyTransformation(transformation)
        )
        session.hoveredAxis = active.axis
        session.lastEye = null
        session.lastMatrix = Matrix4f(matrix)
        session.lastGridSettings = DisplayModelEditor.gridManager.settings(session.player)
        updateAxes(session)
        session.active?.let { showCurrentSize(session, display, it) }
        updateOccluders(session, eye)
    }

    private fun showCurrentSize(session: ScalingSession, display: Display, active: ActiveScaling) {
        val axisScale = scaleComponent(display.transformation.scale, active.axis)
        if (!axisScale.isFinite()) return
        session.player.sendPersistentActionBar(yellowNumber(axisScale))
    }

    private fun clearCurrentSize(session: ScalingSession) {
        session.player.clearPersistentActionBar()
        if (session.player.isOnline) {
            DisplayModelEditor.selectionManager.refreshHoverLabel(session.player)
        }
    }

    private fun activeCursorScalar(active: ActiveScaling, ray: ScalingCursorRay): Float? {
        if (abs(active.axisVector.dot(active.planeNormal)) > PLANE_AXIS_PARALLEL) {
            return fallbackScalar(active, ray).takeIf { it.isFinite() }
        }
        return closestAxisScalar(ray, active.frame.center, active.axisVector)
    }

    private fun fallbackScalar(active: ActiveScaling, ray: ScalingCursorRay): Float {
        val speed = FALLBACK_SPEED
        val delta = fallbackDelta(
            ray,
            active.planeNormal,
            active.axisVector,
            active.initialRight,
            active.initialUp,
            speed
        )
        return if (delta.isFinite()) active.initialScalar + delta else Float.NaN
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
            val mouseDelta = if (abs(mouseX) > abs(mouseY)) mouseX else mouseY
            return mouseDelta * sign * speed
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
        axisVector: Vector3f,
        initialHandle: Float
    ): Float? {
        val fallbackHandle = if (initialHandle > 0.0f) {
            initialHandle
        } else {
            MIN_SCALE_HANDLE_LENGTH * HANDLE_DISTANCE
        }
        if (initialHandle <= 0.0f || abs(ray.direction.dot(axisVector)) > PLANE_AXIS_PARALLEL) {
            return fallbackHandle
        }
        return closestAxisScalar(ray, center, axisVector)
    }

    /** Returns the axis coordinate closest to the cursor ray, limiting the ray to interaction reach. */
    private fun closestAxisScalar(
        ray: ScalingCursorRay,
        center: Vector3f,
        axisVector: Vector3f
    ): Float? {
        return TransformMath.closestAxisScalar(
            ray.origin,
            ray.direction,
            center,
            axisVector,
            REACH.toFloat()
        )
    }

    @EventHandler
    fun onScroll(event: PlayerItemHeldEvent) {
        clear(event.player.uniqueId)
    }

    @EventHandler
    fun onInventoryChange(event: PlayerInventorySlotChangeEvent) {
        if (event.slot != event.player.inventory.heldItemSlot) return
        val previous = RebarItem.fromStack(event.oldItemStack, ScaleTool::class.java) ?: return
        val current = RebarItem.fromStack(event.newItemStack, ScaleTool::class.java)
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
        private const val PLANE_AXIS_PARALLEL = 0.95f
        private const val MIN_SCREEN_AXIS = 0.02f
        private const val FALLBACK_SPEED = 4.0f
        private const val AXIS_HIT_RADIUS = 0.12f
        private const val DEFAULT_BRIGHTNESS = 4
        private const val HOVER_BRIGHTNESS = 10
        private const val ACTIVE_BRIGHTNESS = 15
        private const val OCCLUDER_STEP = 0.1f
        private const val UPDATE_PERIOD_TICKS = 2L
        private const val MIN_SCALE = TransformMath.MIN_SCALE
        private const val MAX_SCALE = TransformMath.MAX_SCALE
        private const val READBACK_EPSILON = 0.001f
        private const val TRANSFORM_EPSILON = 0.0001f
        private const val LOCATION_EPSILON_SQUARED = 0.000001
    }
}
