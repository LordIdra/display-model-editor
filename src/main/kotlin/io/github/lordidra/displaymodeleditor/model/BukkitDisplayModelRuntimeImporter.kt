package io.github.lordidra.displaymodeleditor.model

import io.github.lordidra.displaymodeleditor.DisplayFactory
import io.github.lordidra.displaymodeleditor.DisplayModelCreatorBlock
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.data.BlockData
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import java.util.UUID

/** Imports snapshots using raw Bukkit display entities. */
public class BukkitDisplayModelRuntimeImporter : DisplayModelRuntimeImporter {
    public override fun importModel(holder: DisplayModelCreatorBlock, snapshot: DisplayModelSnapshot) {
        DisplayModelContract.validate(snapshot)
        val oldHeld = holder.heldEntities.toMap()
        val oldEntities = resolveOldEntities(oldHeld)
        val origin = DisplayFactory.modelOrigin(holder)
        val world = origin.world ?: throw IllegalStateException("Model origin world is not loaded")
        val prepared = snapshot.displays.map(::prepare)
        val staged = mutableListOf<Display>()
        try {
            prepared.forEach { plan ->
                val display = spawn(world, origin, plan.snapshot)
                staged += display
                configure(display, plan)
            }
        } catch (failure: Throwable) {
            removeEntities(staged, failure)
            throw failure
        }
        try {
            oldEntities.forEach { it.remove() }
            holder.heldEntities.clear()
            prepared.zip(staged).forEach { (plan, display) ->
                holder.addEntity(plan.snapshot.holderKey, display)
            }
        } catch (failure: Throwable) {
            removeEntities(oldEntities + staged, failure)
            try {
                holder.heldEntities.clear()
            } catch (cleanup: Throwable) {
                addSuppressed(failure, cleanup)
            }
            throw failure
        }
    }

    private fun resolveOldEntities(held: Map<String, UUID>): List<Display> = held.map { (key, uuid) ->
        val entity = Bukkit.getEntity(uuid)
            ?: throw IllegalStateException("Held entity $key ($uuid) is not loaded")
        if (!entity.isValid) throw IllegalStateException("Held entity $key ($uuid) is not valid")
        val display = entity as? Display
            ?: throw IllegalStateException("Held entity $key ($uuid) is not a display")
        when (display) {
            is ItemDisplay, is BlockDisplay, is TextDisplay -> display
            else -> throw IllegalStateException("Held entity $key ($uuid) has an unsupported display type")
        }
    }.distinct()

    private fun prepare(snapshot: DisplaySnapshot): PreparedDisplay {
        val itemStack = if (snapshot is ItemDisplaySnapshot) {
            ItemStack.of(Material.valueOf(snapshot.material))
        } else {
            null
        }
        val blockData = if (snapshot is BlockDisplaySnapshot) {
            Material.valueOf(snapshot.material).createBlockData()
        } else {
            null
        }
        return PreparedDisplay(snapshot, snapshot.transformation.toTransformation(), itemStack, blockData)
    }

    private fun spawn(world: World, origin: Location, snapshot: DisplaySnapshot): Display {
        val location = origin.clone().apply {
            yaw = 0.0f
            pitch = 0.0f
        }
        return when (snapshot) {
            is ItemDisplaySnapshot -> world.spawn(location, ItemDisplay::class.java)
            is BlockDisplaySnapshot -> world.spawn(location, BlockDisplay::class.java)
            is TextDisplaySnapshot -> world.spawn(location, TextDisplay::class.java)
        }
    }

    private fun configure(display: Display, plan: PreparedDisplay) {
        val snapshot = plan.snapshot
        display.isPersistent = true
        display.setTransformation(plan.transformation)
        display.billboard = Display.Billboard.valueOf(snapshot.billboard.name)
        display.brightness = snapshot.brightness?.let {
            Display.Brightness(it.blockLight, it.skyLight)
        }
        display.glowColorOverride = snapshot.glowColor?.let { Color.fromRGB(it) }
        display.isGlowing = snapshot.glowColor != null
        when (snapshot) {
            is ItemDisplaySnapshot -> {
                val item = display as ItemDisplay
                item.setItemStack(requireNotNull(plan.itemStack))
                item.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.valueOf(
                    snapshot.itemDisplayTransform.name
                )
            }
            is BlockDisplaySnapshot -> {
                val block = display as BlockDisplay
                block.block = requireNotNull(plan.blockData)
            }
            is TextDisplaySnapshot -> {
                val text = display as TextDisplay
                text.text(Component.text(snapshot.text))
                text.alignment = TextDisplay.TextAlignment.valueOf(snapshot.alignment.name)
                text.backgroundColor = snapshot.backgroundColor?.let { Color.fromRGB(it) }
            }
        }
    }

    private fun removeEntities(entities: Collection<Display>, failure: Throwable) {
        entities.forEach { entity ->
            try {
                entity.remove()
            } catch (cleanup: Throwable) {
                addSuppressed(failure, cleanup)
            }
        }
    }

    private fun addSuppressed(failure: Throwable, cleanup: Throwable) {
        if (cleanup === failure) return
        try {
            failure.addSuppressed(cleanup)
        } catch (_: Throwable) {
        }
    }

    private data class PreparedDisplay(
        val snapshot: DisplaySnapshot,
        val transformation: Transformation,
        val itemStack: ItemStack?,
        val blockData: BlockData?
    )
}
