package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.interfaces.InteractRebarItemHandler
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import org.joml.Vector3f
import java.util.UUID
import kotlin.math.abs

enum class DisplayType(val boundsCenter: Vector3f, val halfExtents: Vector3f) {
    ITEM(Vector3f(), Vector3f(0.25f)),
    BLOCK(Vector3f(0.5f, 0.5f, 0.5f), Vector3f(0.5f)),
    TEXT(Vector3f(0.0f, 0.5f, 0.0f), Vector3f(0.5f))
}

class CreateDisplayTool(stack: ItemStack) : RebarItem(stack), InteractRebarItemHandler {
    private var displayType: DisplayType
        get() = stack.persistentDataContainer.get(TYPE_KEY, PersistentDataType.STRING)
            ?.let(DisplayType::valueOf) ?: DisplayType.ITEM
        set(value) {
            stack.editPersistentDataContainer {
                it.set(TYPE_KEY, PersistentDataType.STRING, value.name)
            }
        }

    override fun onInteract(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || !event.action.isRightClick || event.hand != EquipmentSlot.HAND) return
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)

        if (event.player.isSneaking) {
            val hit = DisplayRaycast.raycast(event.player) ?: return
            val source = hit.display ?: return
            val holder = findHolder(hit)
            DisplayDuplicator.duplicate(source, holder)
            return
        }

        val hit = DisplayRaycast.raycast(event.player) ?: return
        val holder = findHolder(hit) ?: return
        val display = createDisplay(event.player, hit, holder)
        holder.addEntity("display_${display.uniqueId}", display)
    }

    fun cycleDisplayType(direction: Int, player: Player? = null) {
        val types = DisplayType.entries
        displayType = types[(displayType.ordinal + direction).mod(types.size)]
        PlayerTranslationHandler.resetItem(stack)
        stack.lore(lore(displayType))
        player?.sendHumanizedActionBar(ModeLore.option("${displayType.name}_DISPLAY"))
    }

    private fun placementNormal(player: Player, hit: DisplayRaycast.Hit): Vector {
        val direction = player.eyeLocation.direction
        val normal = hit.normal?.clone() ?: direction.clone().multiply(-1.0)
        if (normal.dot(direction) > 0.0) normal.multiply(-1.0)
        return normal.normalize()
    }

    fun placementAnchor(player: Player, hit: DisplayRaycast.Hit): Location {
        val normal = placementNormal(player, hit)
        return hit.position.toLocation(player.world).add(
            normal.x * SURFACE_BIAS,
            normal.y * SURFACE_BIAS,
            normal.z * SURFACE_BIAS
        )
    }

    fun placementLocation(player: Player, hit: DisplayRaycast.Hit): Location {
        val normal = placementNormal(player, hit)
        val extents = displayType.halfExtents
        val scale = DisplayDefaults.scale(displayType)
        val supportRadius = (extents.x * abs(normal.x) + extents.y * abs(normal.y) + extents.z * abs(normal.z)) *
            scale
        val center = displayType.boundsCenter
        val visibleCenter = placementAnchor(player, hit)
            .add(normal.x * supportRadius, normal.y * supportRadius, normal.z * supportRadius)
        return snapPlacementLocation(player, visibleCenter)
            .subtract(
                center.x * scale.toDouble(),
                center.y * scale.toDouble(),
                center.z * scale.toDouble()
            )
    }

    private fun snapPlacementLocation(player: Player, location: Location): Location {
        val settings = DisplayModelEditor.gridManager.settings(player)
        if (!settings.enabled || !settings.size.isFinite() || settings.size <= 0.0f) return location

        val frame = GridMath.globalFrame(player.world)
        if (frame.world != player.world) return location

        val worldPoint = Vector3f(location.x.toFloat(), location.y.toFloat(), location.z.toFloat())
        if (!worldPoint.isFinite()) return location
        val snapped = GridMath.snapTranslation(frame, worldPoint, settings.size)
        return Location(
            player.world,
            snapped.x.toDouble(),
            snapped.y.toDouble(),
            snapped.z.toDouble()
        )
    }

    private fun createDisplay(player: Player, hit: DisplayRaycast.Hit, holder: DisplayModelCreatorBlock): Display =
        DisplayFactory.create(
            displayType,
            placementLocation(player, hit),
            DisplayFactory.modelOrigin(holder),
            persistent = true,
            player = player
        )

    fun currentType(): DisplayType = displayType

    fun createPreview(player: Player, targetLocation: Location, originLocation: Location): Display {
        val display = DisplayFactory.create(
            displayType,
            targetLocation,
            originLocation,
            persistent = false,
            player = player
        )
        display.brightness = Display.Brightness(15, 15)
        return display
    }

    fun findHolder(hit: DisplayRaycast.Hit): DisplayModelCreatorBlock? = when {
        hit.block != null -> DisplayOwnership.creator(hit.block)
        hit.display != null -> hit.display.persistentDataContainer.get(EntityHolderRebarBlock.blockKey)
            ?.let { DisplayOwnership.creator(it) }
        else -> null
    }

    companion object : Listener {
        private const val SURFACE_BIAS = 0.01
        private val TYPE_KEY by lazy { Keys.key("display_type") }
        private val indicators = mutableMapOf<UUID, Indicator>()
        private var task: BukkitTask? = null

        private data class Indicator(val display: Display, val type: DisplayType)

        fun initialize() {
            val plugin = DisplayModelEditor.instance
            plugin.server.pluginManager.registerEvents(this, plugin)
            task = plugin.server.scheduler.runTaskTimer(plugin, Runnable { updateIndicators() }, 0L, 2L)
        }

        fun lore(selected: DisplayType): List<Component> = ModeLore.ofComponents(
            "displaymodeleditor.lore.create.description",
            listOf(
                "displaymodeleditor.lore.create.place",
                "displaymodeleditor.lore.create.cycle"
            ),
            DisplayType.entries.map { ModeLore.option(it) },
            ModeLore.option(selected)
        )

        private fun updateIndicators() {
            for (player in DisplayModelEditor.instance.server.onlinePlayers) {
                val tool = RebarItem.fromStack(
                    player.inventory.itemInMainHand,
                    CreateDisplayTool::class.java
                )
                if (tool == null) {
                    removeIndicator(player)
                    continue
                }
                if (player.isSneaking) {
                    removeIndicator(player)
                    continue
                }
                val hit = DisplayRaycast.raycast(player)
                val holder = if (hit != null) tool.findHolder(hit) else null
                if (hit == null || holder == null) {
                    removeIndicator(player)
                    continue
                }

                val targetLocation = tool.placementLocation(player, hit)
                val originLocation = DisplayFactory.modelOrigin(holder)
                val current = indicators[player.uniqueId]
                if (current == null || !current.display.isValid || current.type != tool.currentType()) {
                    removeIndicator(player)
                    val indicator = tool.createPreview(player, targetLocation, originLocation)
                    DisplayModelEditor.temporaryDisplayManager.track(player, indicator)
                    indicators[player.uniqueId] = Indicator(indicator, tool.currentType())
                } else {
                    if (current.display.location != originLocation) current.display.teleport(originLocation)
                    val matrix = DisplayFactory.transformation(current.type, player, targetLocation, originLocation)
                    val currentMatrix = DisplayRaycast.transformationMatrix(current.display)
                    if (!TransformationUpdates.matricesEqual(currentMatrix, matrix)) {
                        current.display.setTransformationMatrix(matrix)
                    }
                }
            }
        }

        private fun removeIndicator(player: Player) {
            val indicator = indicators.remove(player.uniqueId) ?: return
            DisplayModelEditor.temporaryDisplayManager.remove(player, indicator.display)
        }

        @EventHandler
        fun onScroll(event: PlayerItemHeldEvent) {
            removeIndicator(event.player)
        }

        @EventHandler
        fun onPlayerQuit(event: PlayerQuitEvent) {
            removeIndicator(event.player)
        }

        @EventHandler
        fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
            removeIndicator(event.player)
        }

        @EventHandler
        fun onPluginDisable(event: PluginDisableEvent) {
            if (event.plugin != DisplayModelEditor.instance) return
            task?.cancel()
            task = null
            indicators.clear()
        }
    }
}
