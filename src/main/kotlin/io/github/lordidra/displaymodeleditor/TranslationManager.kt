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
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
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

private enum class TranslateAxis(val direction: Vector3f, val material: Material) {
    X_POSITIVE(Vector3f(1.0f, 0.0f, 0.0f), Material.RED_CONCRETE),
    X_NEGATIVE(Vector3f(-1.0f, 0.0f, 0.0f), Material.RED_CONCRETE),
    Y_POSITIVE(Vector3f(0.0f, 1.0f, 0.0f), Material.GREEN_CONCRETE),
    Y_NEGATIVE(Vector3f(0.0f, -1.0f, 0.0f), Material.GREEN_CONCRETE),
    Z_POSITIVE(Vector3f(0.0f, 0.0f, 1.0f), Material.CYAN_CONCRETE),
    Z_NEGATIVE(Vector3f(0.0f, 0.0f, -1.0f), Material.CYAN_CONCRETE)
}

private data class CursorRay(val origin: Vector3f, val direction: Vector3f)

private data class CameraBasis(val forward: Vector3f, val right: Vector3f, val up: Vector3f)

private data class AxisHit(val axis: TranslateAxis, val distanceSquared: Float)

private data class ActiveTranslation(
    val axis: TranslateAxis,
    val mode: TranslationMode,
    val initialMatrix: Matrix4f,
    val initialTranslation: Vector3f,
    val planePoint: Vector3f,
    val planeNormal: Vector3f,
    val initialRight: Vector3f,
    val initialUp: Vector3f,
    val axisVector: Vector3f,
    val initialScalar: Float,
    val gridFrame: GridMath.GridFrame,
    val gridSize: Float,
    var expectedMatrix: Matrix4f,
    var lastEye: Location,
    var needsUpdate: Boolean = true
)

private data class TranslationSession(
    val player: Player,
    val targetId: UUID,
    val origin: Location,
    val axes: MutableMap<TranslateAxis, ItemDisplay> = mutableMapOf(),
    val gridVisualizer: GridVisualizer = GridVisualizer(player)
) {
    var hoveredAxis: TranslateAxis? = null
    var active: ActiveTranslation? = null
    var activeUpdateTask: BukkitTask? = null
    var rebasePending: Boolean = false
}

class TranslationManager(private val plugin: JavaPlugin) : Listener {
    private val sessions = mutableMapOf<UUID, TranslationSession>()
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
        val current = sessions[player.uniqueId]
        if (current?.active != null) {
            stopActive(current)
            updatePlayer(player)
            return true
        }

        val eye = player.eyeLocation
        val ray = cursorRay(eye)
        if (current != null) {
            val hit = findAxisHit(current, ray, occlusionDistance)
            if (hit != null) {
                val display = targetDisplay(current) ?: return true
                val matrix = DisplayRaycast.transformationMatrix(display)
                val mode = translateTool(player)?.currentMode() ?: TranslationMode.LOCAL
                val axisVector = axisDirection(hit.axis, matrix, mode)
                val center = displayCenter(display, matrix)
                val basis = cameraBasis(eye)
                val initialScalar = startingScalar(ray, center, basis, axisVector) ?: return true
                val gridFrame = when (mode) {
                    TranslationMode.GLOBAL -> GridMath.globalFrame(display.world)
                    TranslationMode.LOCAL -> GridMath.rawLocalFrame(current.origin, matrix)
                }
                current.active = ActiveTranslation(
                    hit.axis,
                    mode,
                    Matrix4f(matrix),
                    Vector3f(display.transformation.translation),
                    center,
                    basis.forward,
                    basis.right,
                    basis.up,
                    axisVector,
                    initialScalar,
                    gridFrame,
                    DisplayModelEditor.gridManager.size(player),
                    Matrix4f(matrix),
                    eye.clone()
                )
                current.hoveredAxis = hit.axis
                updateAxes(current)
                updateGrid(current, display)
                updateOccluders(current, eye)
                return true
            }
        }

        val suppressCreatorClick = current != null && creatorBlockInteraction &&
            findAxisHit(current, ray) != null
        val displayHit = DisplayRaycast.raycastDisplays(
            player.world,
            eye,
            eye.direction,
            REACH
        ) ?: return suppressCreatorClick
        if (occlusionDistance != null &&
            displayHit.position.distanceSquared(eye.toVector()) >
            occlusionDistance * occlusionDistance
        ) return suppressCreatorClick
        val display = displayHit.display ?: return suppressCreatorClick
        if (current == null || current.targetId != display.uniqueId) {
            clear(player.uniqueId)
            createSession(player, display)
        }
        updatePlayer(player)
        return true
    }

    fun onLeftClick(player: Player) {
        clear(player.uniqueId)
    }

    private fun updatePlayer(player: Player) {
        if (translateTool(player) == null) {
            clear(player.uniqueId)
            return
        }
        val session = sessions[player.uniqueId] ?: return
        val eye = player.eyeLocation
        if (!validSession(session, eye)) {
            clear(player.uniqueId)
            return
        }
        if (session.active != null) {
            if (session.activeUpdateTask == null) translateActive(player, eye)
            return
        }
        session.gridVisualizer.clear()
        session.hoveredAxis = findAxisHit(session, cursorRay(eye))?.axis
        updateAxes(session)
        updateOccluders(session, eye)
    }

    private fun createSession(player: Player, display: Display) {
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return
        val origin = DisplayOwnership.origin(display) ?: return
        normalizeOrigin(display, origin)
        val session = TranslationSession(player, display.uniqueId, origin)
        TranslateAxis.entries.forEach { axis ->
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

    private fun validSession(session: TranslationSession, eye: Location): Boolean {
        val player = session.player
        if (!player.isOnline || translateTool(player) == null) return false
        val display = targetDisplay(session) ?: return false
        if (display.world != player.world || display.world != session.origin.world) return false
        if (display.location.distanceSquared(session.origin) > LOCATION_EPSILON_SQUARED) return false
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return false
        val center = displayCenter(display, DisplayRaycast.transformationMatrix(display))
        if (!center.isFinite()) return false
        val offset = Vector3f(center).sub(
            eye.x.toFloat(),
            eye.y.toFloat(),
            eye.z.toFloat()
        )
        if (session.active == null && offset.lengthSquared() > (REACH * REACH).toFloat()) return false
        return true
    }

    private fun targetDisplay(session: TranslationSession): Display? =
        Bukkit.getEntity(session.targetId) as? Display

    private fun translateTool(player: Player): TranslateTool? = RebarItem.fromStack(
        player.inventory.itemInMainHand,
        TranslateTool::class.java
    )

    private fun updateAxes(session: TranslationSession) {
        val display = targetDisplay(session) ?: return
        val matrix = DisplayRaycast.transformationMatrix(display)
        val center = displayCenter(display, matrix)
        val bounds = DisplayRaycast.bounds(display)
        val length = axisLength(matrix, bounds)
        val thickness = axisThickness(matrix, bounds)
        val origin = Vector3f(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )
        val mode = session.active?.mode ?: translateTool(session.player)?.currentMode() ?: TranslationMode.LOCAL
        TranslateAxis.entries.forEach { axis ->
            val item = session.axes[axis] ?: return@forEach
            val direction = axisDirection(axis, matrix, mode)
            val midpoint = Vector3f(center).add(Vector3f(direction).mul(length * 0.5f))
            val translation = Vector3f(midpoint).sub(origin)
            val rotation = Quaternionf().rotationTo(Vector3f(0.0f, 1.0f, 0.0f), direction)
            TransformationUpdates.writeDisplay(
                item,
                session.origin,
                Transformation(
                    translation,
                    AxisAngle4f(rotation),
                    Vector3f(thickness * 2.0f, length * 2.0f, thickness * 2.0f),
                    AxisAngle4f()
                ),
                interpolate = true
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
        val bounds = DisplayRaycast.bounds(display)
        val localCenter = Vector3f(
            ((bounds.min.x + bounds.max.x) * 0.5).toFloat(),
            ((bounds.min.y + bounds.max.y) * 0.5).toFloat(),
            ((bounds.min.z + bounds.max.z) * 0.5).toFloat()
        )
        val center = localCenter.mulPosition(matrix)
        return center.add(location.x.toFloat(), location.y.toFloat(), location.z.toFloat())
    }

    private fun axisDirection(axis: TranslateAxis, matrix: Matrix4f, mode: TranslationMode): Vector3f {
        val direction = Vector3f(axis.direction)
        if (mode == TranslationMode.LOCAL) direction.mulDirection(matrix)
        if (direction.lengthSquared() == 0.0f || !direction.isFinite()) return Vector3f(axis.direction)
        return direction.normalize()
    }

    private fun cursorRay(location: Location): CursorRay {
        val direction = location.direction
        if (direction.lengthSquared() == 0.0) direction.setX(1.0)
        direction.normalize()
        return CursorRay(
            Vector3f(location.x.toFloat(), location.y.toFloat(), location.z.toFloat()),
            Vector3f(direction.x.toFloat(), direction.y.toFloat(), direction.z.toFloat()).normalize()
        )
    }

    private fun findAxisHit(
        session: TranslationSession,
        ray: CursorRay,
        occlusionDistance: Double? = null
    ): AxisHit? {
        val display = targetDisplay(session) ?: return null
        val matrix = DisplayRaycast.transformationMatrix(display)
        val center = displayCenter(display, matrix)
        val length = axisLength(matrix, DisplayRaycast.bounds(display))
        val mode = session.active?.mode ?: translateTool(session.player)?.currentMode() ?: TranslationMode.LOCAL
        return TranslateAxis.entries.mapNotNull { axis ->
            val direction = axisDirection(axis, matrix, mode)
            val scalar = closestAxisScalar(ray, center, direction) ?: return@mapNotNull null
            val clampedScalar = scalar.coerceIn(0.0f, length)
            val axisPoint = Vector3f(center).add(Vector3f(direction).mul(clampedScalar))
            val rayScalar = Vector3f(axisPoint).sub(ray.origin).dot(ray.direction)
            if (rayScalar < 0.0f || rayScalar > REACH.toFloat() ||
                (occlusionDistance != null && rayScalar.toDouble() > occlusionDistance)
            ) return@mapNotNull null
            val rayPoint = Vector3f(ray.origin).add(Vector3f(ray.direction).mul(rayScalar))
            val distanceSquared = axisPoint.distanceSquared(rayPoint)
            if (distanceSquared > AXIS_HIT_RADIUS * AXIS_HIT_RADIUS) return@mapNotNull null
            AxisHit(axis, distanceSquared)
        }.minByOrNull { it.distanceSquared }
    }

    private fun axisLength(matrix: Matrix4f, bounds: org.bukkit.util.BoundingBox): Float {
        val size = displaySize(matrix, bounds)
        return (0.5 * ln(1.0 + size * 4.0)).coerceIn(0.35, 1.2).toFloat()
    }

    private fun axisThickness(matrix: Matrix4f, bounds: org.bukkit.util.BoundingBox): Float {
        val size = displaySize(matrix, bounds)
        return (0.04 * ln(1.0 + size * 10.0)).coerceIn(0.02, 0.08).toFloat()
    }

    private fun displaySize(matrix: Matrix4f, bounds: org.bukkit.util.BoundingBox): Float {
        val scale = matrix.getScale(Vector3f())
        val localSize = maxOf(
            bounds.max.x - bounds.min.x,
            bounds.max.y - bounds.min.y,
            bounds.max.z - bounds.min.z
        )
        return (localSize * maxOf(scale.x, scale.y, scale.z)).toFloat()
    }

    private fun closestAxisScalar(ray: CursorRay, center: Vector3f, axisDirection: Vector3f): Float? {
        val offset = Vector3f(center).sub(ray.origin)
        val dot = axisDirection.dot(ray.direction)
        val denominator = 1.0f - dot * dot
        if (denominator < 0.02f || !denominator.isFinite()) return null
        val scalar = (dot * ray.direction.dot(offset) - axisDirection.dot(offset)) / denominator
        return scalar.takeIf { it.isFinite() }
    }

    private fun updateOccluders(session: TranslationSession, eye: Location) {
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

    private fun ownerKey(session: TranslationSession): String = "translation:${session.player.uniqueId}"

    private fun restoreOccluders(session: TranslationSession) {
        DisplayModelEditor.occluderManager.clear(ownerKey(session))
    }

    private fun clear(playerId: UUID) {
        val session = sessions.remove(playerId) ?: return
        session.activeUpdateTask?.cancel()
        session.activeUpdateTask = null
        session.rebasePending = false
        session.gridVisualizer.clear()
        restoreOccluders(session)
        session.axes.values.forEach { display ->
            DisplayModelEditor.temporaryDisplayManager.remove(session.player, display)
        }
    }

    private fun stopActive(session: TranslationSession) {
        session.activeUpdateTask?.cancel()
        session.activeUpdateTask = null
        session.rebasePending = false
        session.active = null
        session.gridVisualizer.clear()
    }

    private fun gridAxis(axis: TranslateAxis): Axis = when (axis) {
        TranslateAxis.X_POSITIVE, TranslateAxis.X_NEGATIVE -> Axis.X
        TranslateAxis.Y_POSITIVE, TranslateAxis.Y_NEGATIVE -> Axis.Y
        TranslateAxis.Z_POSITIVE, TranslateAxis.Z_NEGATIVE -> Axis.Z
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

    private fun worldTranslation(session: TranslationSession, translation: Vector3f): Vector3f =
        Vector3f(translation).add(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )

    private fun relativeTranslation(session: TranslationSession, worldPoint: Vector3f): Vector3f =
        Vector3f(worldPoint).sub(
            session.origin.x.toFloat(),
            session.origin.y.toFloat(),
            session.origin.z.toFloat()
        )

    private fun updateGrid(session: TranslationSession, display: Display) {
        val active = session.active
        if (active == null || !DisplayModelEditor.gridManager.isEnabled(session.player)) {
            session.gridVisualizer.clear()
            return
        }
        val frame = active.gridFrame
        val matrix = DisplayRaycast.transformationMatrix(display)
        val gridPoint = frame.worldToGrid(worldTranslation(session, display.transformation.translation))
        val axis = gridAxis(active.axis)
        val snappedCoordinate = GridMath.snapScalar(gridCoordinate(gridPoint, axis), active.gridSize)
        val radius = GridVisualizer.MAX_CROSSES / 2
        val points = (-radius..radius).map { offset ->
            Vector3f(gridPoint).also { point ->
                setGridCoordinate(point, axis, snappedCoordinate + offset * active.gridSize)
            }
        }.sortedBy { point ->
            point.distanceSquared(gridPoint)
        }.take(GridVisualizer.MAX_CROSSES)
        session.gridVisualizer.update(
            GridVisualizer.VisualSpec(
                frame = frame,
                visualOrigin = session.origin,
                activeAxis = axis,
                activeVector = axisDirection(active.axis, matrix, active.mode),
                thickness = axisThickness(matrix, DisplayRaycast.bounds(display))
            ),
            points
        )
    }

    private fun translateActive(player: Player, eye: Location) {
        val session = sessions[player.uniqueId] ?: return
        val active = session.active ?: return
        if (!validSession(session, eye)) {
            clear(player.uniqueId)
            return
        }
        val display = targetDisplay(session) ?: return
        val matrix = DisplayRaycast.transformationMatrix(display)
        val eyeChanged = active.lastEye != eye
        val matrixChanged = !matricesEqual(matrix, active.expectedMatrix)
        if (matrixChanged || (session.rebasePending && eyeChanged)) {
            rebase(session, display, eye)
            return
        }
        session.rebasePending = false
        if (!active.needsUpdate && !eyeChanged) return

        val ray = cursorRay(eye)
        val scalar = if (abs(active.axisVector.dot(active.planeNormal)) > PLANE_AXIS_PARALLEL) {
            fallbackScalar(active, ray)
        } else {
            rayPlaneScalar(ray, active.planePoint, active.planeNormal, active.axisVector)
                ?: run {
                    rebase(session, display, eye)
                    return
                }
        }
        val delta = scalar - active.initialScalar
        if (!delta.isFinite() || abs(delta) > MAX_JUMP) {
            rebase(session, display, eye)
            return
        }
        val rawTranslation = Vector3f(active.initialTranslation).add(Vector3f(active.axisVector).mul(delta))
        val translation = if (DisplayModelEditor.gridManager.isEnabled(player)) {
            val worldPoint = worldTranslation(session, rawTranslation)
            val snappedPoint = GridMath.snapAxis(
                active.gridFrame,
                worldPoint,
                gridAxis(active.axis),
                active.gridSize
            )
            relativeTranslation(session, snappedPoint)
        } else {
            rawTranslation
        }
        val transformation = display.transformation
        if (!sameTranslation(translation, transformation.translation)) {
            active.expectedMatrix = TransformationUpdates.writeTarget(
                display,
                session.origin,
                Transformation(
                    translation,
                    transformation.leftRotation,
                    transformation.scale,
                    transformation.rightRotation
                )
            )
        }
        active.lastEye = eye.clone()
        active.needsUpdate = false
        updateAxes(session)
        updateGrid(session, display)
        updateOccluders(session, eye)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onMove(event: PlayerMoveEvent) {
        if (event.isCancelled) return
        if (event is PlayerTeleportEvent) {
            scheduleActiveUpdate(event.player, rebase = true)
            return
        }
        if (event.from == event.to) return
        scheduleActiveUpdate(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onTeleport(event: PlayerTeleportEvent) {
        if (event.isCancelled) return
        scheduleActiveUpdate(event.player, rebase = true)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onToggleSneak(event: PlayerToggleSneakEvent) {
        if (event.isCancelled) return
        scheduleActiveUpdate(event.player, rebase = true)
    }

    private fun scheduleActiveUpdate(player: Player, rebase: Boolean = false) {
        val session = sessions[player.uniqueId] ?: return
        if (session.active == null) return
        if (rebase) session.rebasePending = true
        if (session.activeUpdateTask != null) return
        session.activeUpdateTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
            session.activeUpdateTask = null
            if (sessions[player.uniqueId] === session && session.active != null) updatePlayer(player)
        }, 1L)
    }

    private fun rebase(session: TranslationSession, display: Display, eye: Location) {
        val active = session.active ?: return
        session.rebasePending = false
        val matrix = DisplayRaycast.transformationMatrix(display)
        val axisVector = axisDirection(active.axis, matrix, active.mode)
        val center = displayCenter(display, matrix)
        val ray = cursorRay(eye)
        val basis = cameraBasis(eye)
        val scalar = startingScalar(ray, center, basis, axisVector) ?: run {
            stopActive(session)
            session.hoveredAxis = null
            updateAxes(session)
            updateOccluders(session, eye)
            return
        }
        val gridFrame = if (active.mode == TranslationMode.LOCAL) {
            GridMath.rawLocalFrame(session.origin, matrix)
        } else {
            active.gridFrame
        }
        session.active = ActiveTranslation(
            active.axis,
            active.mode,
            matrix,
            Vector3f(display.transformation.translation),
            center,
            basis.forward,
            basis.right,
            basis.up,
            axisVector,
            scalar,
            gridFrame,
            active.gridSize,
            Matrix4f(matrix),
            eye.clone()
        )
        updateAxes(session)
        updateGrid(session, display)
        updateOccluders(session, eye)
    }

    private fun matricesEqual(first: Matrix4f, second: Matrix4f): Boolean {
        for (row in 0..3) {
            for (column in 0..3) {
                val difference = abs(first.get(row, column) - second.get(row, column))
                if (!difference.isFinite() || difference > MATRIX_EPSILON) return false
            }
        }
        return true
    }

    private fun sameTranslation(first: Vector3f, second: Vector3f): Boolean =
        first.x == second.x && first.y == second.y && first.z == second.z

    private fun startingScalar(
        ray: CursorRay,
        center: Vector3f,
        basis: CameraBasis,
        axisVector: Vector3f
    ): Float? {
        if (abs(axisVector.dot(basis.forward)) > PLANE_AXIS_PARALLEL) return 0.0f
        return rayPlaneScalar(ray, center, basis.forward, axisVector)
    }

    private fun fallbackScalar(active: ActiveTranslation, ray: CursorRay): Float {
        val axisX = active.axisVector.dot(active.initialRight)
        val axisY = active.axisVector.dot(active.initialUp)
        val screenLengthSquared = axisX * axisX + axisY * axisY
        val deltaForward = Vector3f(ray.direction).sub(active.planeNormal)
        val mouseX = deltaForward.dot(active.initialRight)
        val mouseY = deltaForward.dot(active.initialUp)
        if (screenLengthSquared < MIN_SCREEN_AXIS) {
            val sign = if (active.axisVector.dot(active.planeNormal) >= 0.0f) 1.0f else -1.0f
            return mouseY * sign * FALLBACK_SPEED
        }
        return (mouseX * axisX + mouseY * axisY) / maxOf(screenLengthSquared, 0.25f) * FALLBACK_SPEED
    }

    private fun cameraBasis(location: Location): CameraBasis {
        val direction = location.direction.normalize()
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
        return CameraBasis(forward, right, up)
    }

    private fun rayPlaneScalar(
        ray: CursorRay,
        planePoint: Vector3f,
        planeNormal: Vector3f,
        axisVector: Vector3f
    ): Float? {
        val denominator = ray.direction.dot(planeNormal)
        if (abs(denominator) < RAY_PLANE_EPSILON || !denominator.isFinite()) return null
        val distance = Vector3f(planePoint).sub(ray.origin).dot(planeNormal) / denominator
        if (distance < 0.0f || !distance.isFinite()) return null
        val point = Vector3f(ray.origin).add(Vector3f(ray.direction).mul(distance))
        return Vector3f(point).sub(planePoint).dot(axisVector).takeIf { it.isFinite() }
    }

    @EventHandler
    fun onScroll(event: PlayerItemHeldEvent) {
        val tool = RebarItem.fromStack(
            event.player.inventory.getItem(event.previousSlot),
            TranslateTool::class.java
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
        val previous = RebarItem.fromStack(event.oldItemStack, TranslateTool::class.java) ?: return
        val current = RebarItem.fromStack(event.newItemStack, TranslateTool::class.java)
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
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin != plugin) return
        updateTask?.cancel()
        updateTask = null
        sessions.keys.toList().forEach(::clear)
        DisplayModelEditor.occluderManager.clearAll()
    }

    companion object {
        private const val REACH = 5.0
        private const val LOCATION_EPSILON_SQUARED = 0.000001
        private const val MAX_JUMP = 10.0f
        private const val MATRIX_EPSILON = 0.0001f
        private const val PLANE_AXIS_PARALLEL = 0.95f
        private const val MIN_SCREEN_AXIS = 0.02f
        private const val FALLBACK_SPEED = 4.0f
        private const val RAY_PLANE_EPSILON = 0.05f
        private const val AXIS_HIT_RADIUS = 0.12f
        private const val DEFAULT_BRIGHTNESS = 5
        private const val HOVER_BRIGHTNESS = 10
        private const val ACTIVE_BRIGHTNESS = 15
        private const val OCCLUDER_STEP = 0.1f
        private const val UPDATE_PERIOD_TICKS = 2L
    }
}
