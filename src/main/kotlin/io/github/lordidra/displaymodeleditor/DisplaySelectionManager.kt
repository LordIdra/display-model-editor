package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.papermc.paper.event.player.PlayerPickItemEvent
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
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
import kotlin.math.ln

class DisplaySelectionManager(private val plugin: JavaPlugin) : Listener {
    private val selections = mutableMapOf<UUID, UUID>()
    private val outlines = mutableMapOf<UUID, Outline>()
    private val tunneledDisplays = mutableMapOf<UUID, MutableMap<UUID, OriginalState>>()
    private val hoverStates = mutableMapOf<UUID, HoverState>()
    private var updateTask: BukkitTask? = null

    init {
        plugin.server.pluginManager.registerEvents(this, plugin)
        updateTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { updateOutlines() },
            0L,
            UPDATE_PERIOD_TICKS
        )
    }

    fun select(player: Player, display: Display) {
        restoreTunneled(player.uniqueId)
        if (DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) return
        if (selections[player.uniqueId] == display.uniqueId) {
            updateOutline(player, display)
            return
        }
        clear(player)
        selections[player.uniqueId] = display.uniqueId
        updateOutline(player, display)
    }

    fun selectedDisplay(player: Player): Display? {
        val uuid = selections[player.uniqueId] ?: return null
        val display = Bukkit.getEntity(uuid) as? Display
        if (display == null || DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) {
            clear(player)
            return null
        }
        return display
    }

    fun clear(player: Player) {
        restoreTunneled(player.uniqueId)
        selections.remove(player.uniqueId)
        clearOutline(player.uniqueId)
    }

    fun <T> withTunnelingRestored(block: () -> T): T {
        val previous = tunneledDisplays.mapValues { it.value.toMap() }
        return try {
            restoreAllTunneled()
            block()
        } finally {
            previous.forEach { (playerId, displays) ->
                val active = mutableMapOf<UUID, OriginalState>()
                displays.forEach { (displayId, original) ->
                    val display = Bukkit.getEntity(displayId) as? Display
                    if (display != null && display.isValid) {
                        original.applyTemporary(display)
                        display.addScoreboardTag(DisplayRaycast.TUNNELING_TAG)
                        active[displayId] = original
                    }
                }
                if (active.isNotEmpty()) tunneledDisplays[playerId] = active
            }
        }
    }

    private fun restoreAllTunneled() {
        tunneledDisplays.keys.toList().forEach(::restoreTunneled)
    }

    private fun updateOutlines() {
        val trackedIds = selections.keys + outlines.keys + tunneledDisplays.keys + hoverStates.keys +
            persistentActionBarPlayerIds()
        for (playerId in trackedIds) {
            val player = Bukkit.getPlayer(playerId)
            if (player == null) {
                restoreTunneled(playerId)
                selections.remove(playerId)
                clearOutline(playerId)
                hoverStates.remove(playerId)
                clearExplicitActionBarMessage(playerId)
                clearPersistentActionBarMessage(playerId)
                continue
            }
            if (playerId !in selections) continue
            val display = selectedDisplay(player) ?: continue
            if (display.world != player.world) clear(player)
        }

        for (player in plugin.server.onlinePlayers) {
            val createTool = RebarItem.fromStack(
                player.inventory.itemInMainHand,
                CreateDisplayTool::class.java
            )
            val cloneTarget = if (createTool != null && player.isSneaking) {
                DisplayRaycast.raycast(player)?.display
            } else {
                null
            }
            if (cloneTarget != null) {
                updateHoverLabel(player, null, cloneTarget)
                updateOutline(player, cloneTarget, createHighlight = true)
                continue
            }
            val tool = editTool(player)
            val display = if (tool == null) null else DisplayRaycast.raycast(player)?.display
            updateHoverLabel(player, tool, display)
            if (tool == null) {
                clearOutline(player.uniqueId)
                continue
            }
            if (display == null) {
                clearOutline(player.uniqueId)
                continue
            }
            updateOutline(player, display, tool)
        }
    }

    private fun editTool(player: Player): DisplayEditTool? = RebarItem.fromStack(
        player.inventory.itemInMainHand,
        DisplayEditTool::class.java
    )

    private fun updateHoverLabel(player: Player, tool: DisplayEditTool?, display: Display?) {
        val previous = hoverStates[player.uniqueId]
        val explicitMessage = player.hasExplicitActionBarMessage()
        val persistentMessage = if (explicitMessage) null else player.persistentActionBarComponent()
        val actionBarOwned = explicitMessage || persistentMessage != null
        val validDisplay = display?.takeIf {
            it.world == player.world && DisplayRaycast.TEMPORARY_TAG !in it.scoreboardTags
        }
        val state = if (tool != null && validDisplay != null) {
            HoverState(
                targetId = validDisplay.uniqueId,
                toolKey = tool.key.toString(),
                worldId = player.world.uid,
                label = validDisplay.customLabel()
            )
        } else {
            null
        }
        if (previous != null && previous.label != null && !actionBarOwned &&
            (state == null || previous.targetId != state.targetId ||
                previous.toolKey != state.toolKey || previous.worldId != state.worldId ||
                previous.label != state.label)
        ) {
            player.sendActionBar(Component.empty())
        }
        val label = state?.label
        if (persistentMessage != null) {
            player.sendActionBar(persistentMessage)
        } else if (state != null && label != null) {
            if (!explicitMessage) player.sendActionBar(Component.text(label))
        }
        if (state != null) {
            hoverStates[player.uniqueId] = state
        } else {
            hoverStates.remove(player.uniqueId)
        }
    }

    internal fun refreshHoverLabel(player: Player) {
        val tool = editTool(player)
        val display = if (tool == null) null else DisplayRaycast.raycast(player)?.display
        updateHoverLabel(player, tool, display)
    }

    private fun clearHover(player: Player) {
        val state = hoverStates.remove(player.uniqueId) ?: return
        val explicitMessage = player.hasExplicitActionBarMessage()
        if (state.label != null && !explicitMessage && !player.hasPersistentActionBarMessage()) {
            player.sendActionBar(Component.empty())
        }
    }

    private fun updateOutline(
        player: Player,
        display: Display,
        tool: DisplayEditTool? = editTool(player),
        createHighlight: Boolean = false
    ) {
        if ((tool == null && !createHighlight) || display.world != player.world || DisplayRaycast.TEMPORARY_TAG in display.scoreboardTags) {
            clearOutline(player.uniqueId)
            return
        }
        val matrix = DisplayRaycast.transformationMatrix(display)
        val determinant = matrix.determinant()
        if (determinant == 0.0f || !determinant.isFinite()) {
            clearOutline(player.uniqueId)
            return
        }

        val bounds = DisplayRaycast.bounds(display)
        val edges = outlineEdges(bounds)
        val corners = outlineCorners(bounds)
        val thickness = outlineThickness(matrix, bounds) * 0.5f
        val displayRotation = TransformMath.rotationFromMatrix(matrix)
        val compatible = if (createHighlight) true else tool!!.canEdit(display)
        val toolKey = if (createHighlight) "create_display" else tool!!.key.toString()
        val current = outlines[player.uniqueId]
        if (current == null ||
            current.targetId != display.uniqueId ||
            current.toolKey != toolKey ||
            current.compatible != compatible ||
            current.displays.size != edges.size + corners.size ||
            current.displays.any { !it.isValid }
        ) {
            clearOutline(player.uniqueId)
            val edgeMaterial = if (compatible) Material.PINK_CONCRETE else Material.RED_CONCRETE
            val displays = edges.map { spawnOutlineDisplay(player, display, edgeMaterial) } +
                corners.map {
                    spawnOutlineDisplay(
                        player,
                        display,
                        if (compatible) Material.PURPLE_CONCRETE else Material.RED_CONCRETE
                    )
                }
            outlines[player.uniqueId] = Outline(player, display.uniqueId, toolKey, compatible, displays)
        }

        val outline = outlines[player.uniqueId] ?: return
        outline.displays.forEachIndexed { index, itemDisplay ->
            if (index < edges.size) {
                updateEdge(itemDisplay, display, matrix, edges[index], thickness)
            } else {
                updateCorner(
                    itemDisplay,
                    display,
                    matrix,
                    displayRotation,
                    corners[index - edges.size],
                    thickness * 1.6f
                )
            }
        }
    }

    private fun spawnOutlineDisplay(player: Player, display: Display, material: Material): ItemDisplay {
        val itemDisplay = DisplayModelEditor.temporaryDisplayManager.spawn(
            player,
            display.location,
            ItemStack(material)
        )
        itemDisplay.brightness = Display.Brightness(MAX_BRIGHTNESS, MAX_BRIGHTNESS)
        return itemDisplay
    }

    private fun updateEdge(
        itemDisplay: ItemDisplay,
        display: Display,
        matrix: Matrix4f,
        edge: Edge,
        thickness: Float
    ) {
        val center = Vector3f(edge.start).add(edge.end).mul(0.5f).mulPosition(matrix)
        val localDirection = Vector3f(edge.end).sub(edge.start)
        val direction = Vector3f(localDirection).mulDirection(matrix)
        val length = direction.length()
        if (length == 0.0f || !length.isFinite()) return

        val alignment = TransformMath.rotationFromMatrixAndLocalDirection(matrix, localDirection)
            ?: Quaternionf().rotationTo(Vector3f(0.0f, 1.0f, 0.0f), direction.normalize())
        TransformationUpdates.writeDisplay(
            itemDisplay,
            display.location,
            Transformation(
                center,
                AxisAngle4f(alignment),
                Vector3f(thickness, length, thickness),
                AxisAngle4f()
            )
        )
    }

    private fun updateCorner(
        itemDisplay: ItemDisplay,
        display: Display,
        matrix: Matrix4f,
        displayRotation: Quaternionf,
        corner: Vector3f,
        size: Float
    ) {
        val center = Vector3f(corner).mulPosition(matrix)
        TransformationUpdates.writeDisplay(
            itemDisplay,
            display.location,
            Transformation(
                center,
                AxisAngle4f(displayRotation),
                Vector3f(size, size, size),
                AxisAngle4f()
            )
        )
    }

    private fun outlineThickness(matrix: Matrix4f, bounds: BoundingBox): Float {
        val scale = matrix.getScale(Vector3f())
        val localSize = maxOf(
            bounds.max.x - bounds.min.x,
            bounds.max.y - bounds.min.y,
            bounds.max.z - bounds.min.z
        )
        val displaySize = localSize * maxOf(scale.x, scale.y, scale.z)
        return (0.02 * ln(1.0 + displaySize * 10.0)).coerceIn(0.01, 0.08).toFloat()
    }

    private fun outlineEdges(bounds: BoundingBox): List<Edge> {
        val min = bounds.min.toVector3f()
        val max = bounds.max.toVector3f()
        return listOf(
            Edge(Vector3f(min.x, min.y, min.z), Vector3f(max.x, min.y, min.z)),
            Edge(Vector3f(max.x, min.y, min.z), Vector3f(max.x, min.y, max.z)),
            Edge(Vector3f(max.x, min.y, max.z), Vector3f(min.x, min.y, max.z)),
            Edge(Vector3f(min.x, min.y, max.z), Vector3f(min.x, min.y, min.z)),
            Edge(Vector3f(min.x, max.y, min.z), Vector3f(max.x, max.y, min.z)),
            Edge(Vector3f(max.x, max.y, min.z), Vector3f(max.x, max.y, max.z)),
            Edge(Vector3f(max.x, max.y, max.z), Vector3f(min.x, max.y, max.z)),
            Edge(Vector3f(min.x, max.y, max.z), Vector3f(min.x, max.y, min.z)),
            Edge(Vector3f(min.x, min.y, min.z), Vector3f(min.x, max.y, min.z)),
            Edge(Vector3f(max.x, min.y, min.z), Vector3f(max.x, max.y, min.z)),
            Edge(Vector3f(max.x, min.y, max.z), Vector3f(max.x, max.y, max.z)),
            Edge(Vector3f(min.x, min.y, max.z), Vector3f(min.x, max.y, max.z))
        )
    }

    private fun outlineCorners(bounds: BoundingBox): List<Vector3f> {
        val min = bounds.min.toVector3f()
        val max = bounds.max.toVector3f()
        return listOf(
            Vector3f(min.x, min.y, min.z),
            Vector3f(min.x, min.y, max.z),
            Vector3f(min.x, max.y, min.z),
            Vector3f(min.x, max.y, max.z),
            Vector3f(max.x, min.y, min.z),
            Vector3f(max.x, min.y, max.z),
            Vector3f(max.x, max.y, min.z),
            Vector3f(max.x, max.y, max.z)
        )
    }

    private fun clearOutline(playerId: UUID) {
        val outline = outlines.remove(playerId) ?: return
        outline.displays.forEach {
            DisplayModelEditor.temporaryDisplayManager.remove(outline.player, it)
        }
    }

    @EventHandler
    fun onPickItem(event: PlayerPickItemEvent) {
        val player = event.player
        if (RebarItem.fromStack(player.inventory.itemInMainHand, DisplayEditTool::class.java) == null) return
        event.isCancelled = true
        val display = DisplayRaycast.raycast(player, includeTunneled = true)?.display ?: return
        tunnel(player, display)
    }

    fun restoreTunneledDisplay(player: Player, display: Display) {
        val playerId = player.uniqueId
        val originals = tunneledDisplays[playerId] ?: return
        val original = originals.remove(display.uniqueId) ?: return
        when (original) {
            is OriginalState.Item -> (display as? ItemDisplay)?.setItemStack(original.itemStack)
            is OriginalState.Block -> (display as? BlockDisplay)?.setBlock(original.blockData)
            is OriginalState.Text -> (display as? TextDisplay)?.text(original.text)
        }
        display.removeScoreboardTag(DisplayRaycast.TUNNELING_TAG)
        if (originals.isEmpty()) tunneledDisplays.remove(playerId)
    }

    fun tunnel(player: Player, display: Display): Boolean {
        if (DisplayRaycast.TUNNELING_TAG in display.scoreboardTags) {
            restoreTunneledDisplay(player, display)
            return true
        }
        val original = when (display) {
            is ItemDisplay -> OriginalState.Item(display.itemStack.clone()).also {
                display.setItemStack(ItemStack(stainedGlass(display.itemStack.type)))
            }
            is BlockDisplay -> OriginalState.Block(display.block.clone()).also {
                display.setBlock(stainedGlass(display.block.material).createBlockData())
            }
            is TextDisplay -> OriginalState.Text(display.text()).also {
                display.text(Component.empty())
            }
            else -> return false
        }
        tunneledDisplays.computeIfAbsent(player.uniqueId) { mutableMapOf() }[display.uniqueId] = original
        display.addScoreboardTag(DisplayRaycast.TUNNELING_TAG)
        return true
    }

    private fun restoreTunneled(playerId: UUID) {
        val displays = tunneledDisplays.remove(playerId) ?: return
        displays.forEach { (displayId, original) ->
            val display = Bukkit.getEntity(displayId) as? Display ?: return@forEach
            when (original) {
                is OriginalState.Item -> (display as? ItemDisplay)?.setItemStack(original.itemStack)
                is OriginalState.Block -> (display as? BlockDisplay)?.setBlock(original.blockData)
                is OriginalState.Text -> (display as? TextDisplay)?.text(original.text)
            }
            display.removeScoreboardTag(DisplayRaycast.TUNNELING_TAG)
        }
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        event.player.clearPersistentActionBar()
        clearHover(event.player)
        clear(event.player)
        clearExplicitActionBarMessage(event.player.uniqueId)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        event.player.clearPersistentActionBar()
        clearHover(event.player)
        clear(event.player)
    }

    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
        if (event.plugin != plugin) return
        updateTask?.cancel()
        updateTask = null
        tunneledDisplays.keys.toList().forEach { restoreTunneled(it) }
        hoverStates.keys.toList().forEach { playerId ->
            val player = Bukkit.getPlayer(playerId)
            if (player == null) hoverStates.remove(playerId) else clearHover(player)
        }
        hoverStates.clear()
        selections.clear()
        outlines.keys.toList().forEach { clearOutline(it) }
        clearExplicitActionBarMessages()
        clearPersistentActionBarMessages()
    }

    private data class HoverState(
        val targetId: UUID,
        val toolKey: String,
        val worldId: UUID,
        val label: String?
    )

    private data class Outline(
        val player: Player,
        val targetId: UUID,
        val toolKey: String,
        val compatible: Boolean,
        val displays: List<ItemDisplay>
    )

    private data class Edge(val start: Vector3f, val end: Vector3f)

    private sealed interface OriginalState {
        data class Item(val itemStack: ItemStack) : OriginalState
        data class Block(val blockData: BlockData) : OriginalState
        data class Text(val text: Component) : OriginalState
    }

    private fun OriginalState.applyTemporary(display: Display) {
        when (this) {
            is OriginalState.Item -> (display as ItemDisplay).setItemStack(
                ItemStack(stainedGlass(itemStack.type))
            )
            is OriginalState.Block -> (display as BlockDisplay).setBlock(
                stainedGlass(blockData.material).createBlockData()
            )
            is OriginalState.Text -> (display as TextDisplay).text(Component.empty())
        }
    }

    companion object {
        private const val MAX_BRIGHTNESS = 15
        private const val UPDATE_PERIOD_TICKS = 2L
    }
}
