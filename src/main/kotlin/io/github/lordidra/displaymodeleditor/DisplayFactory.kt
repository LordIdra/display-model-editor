package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.entity.display.BlockDisplayBuilder
import io.github.pylonmc.rebar.entity.display.ItemDisplayBuilder
import io.github.pylonmc.rebar.entity.display.TextDisplayBuilder
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.joml.Matrix4f
import kotlin.math.atan2

object DisplayFactory {
    const val DISPLAY_SCALE = 0.25f

    fun create(
        type: DisplayType,
        targetLocation: Location,
        originLocation: Location,
        persistent: Boolean,
        player: Player
    ): Display {
        val transformation = transformation(type, player, targetLocation, originLocation)
        return when (type) {
            DisplayType.ITEM -> ItemDisplayBuilder()
                .material(Material.YELLOW_CONCRETE)
                .itemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED)
                .transformation(transformation)
                .persistent(persistent)
                .build(originLocation)
            DisplayType.BLOCK -> BlockDisplayBuilder()
                .material(Material.BLUE_CONCRETE)
                .transformation(transformation)
                .persistent(persistent)
                .build(originLocation)
            DisplayType.TEXT -> TextDisplayBuilder()
                .text("bruh")
                .alignment(TextDisplay.TextAlignment.CENTER)
                .billboard(Display.Billboard.FIXED)
                .transformation(transformation)
                .persistent(persistent)
                .build(originLocation)
        }
    }

    fun modelOrigin(holder: DisplayModelCreatorBlock): Location =
        holder.block.location.toCenterLocation().add(0.0, 1.0, 0.0)

    fun transformation(
        type: DisplayType,
        player: Player,
        targetLocation: Location,
        originLocation: Location
    ): Matrix4f {
        val matrix = Matrix4f()
            .translate(
                (targetLocation.x - originLocation.x).toFloat(),
                (targetLocation.y - originLocation.y).toFloat(),
                (targetLocation.z - originLocation.z).toFloat()
            )
            .scale(DISPLAY_SCALE)
        if (type == DisplayType.TEXT) {
            val dx = player.eyeLocation.x - targetLocation.x
            val dz = player.eyeLocation.z - targetLocation.z
            matrix.rotateY(atan2(-dx, dz).toFloat())
        }
        return matrix
    }
}
