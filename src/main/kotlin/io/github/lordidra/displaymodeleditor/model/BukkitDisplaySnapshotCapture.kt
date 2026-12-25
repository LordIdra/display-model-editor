package io.github.lordidra.displaymodeleditor.model

import io.github.lordidra.displaymodeleditor.DisplayFactory
import io.github.lordidra.displaymodeleditor.DisplayModelCreatorBlock
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f

/** Captures the creator's held displays without changing their live state. */
public class BukkitDisplaySnapshotCapture : DisplaySnapshotCapture {
    public override fun capture(holder: DisplayModelCreatorBlock, modelName: String): DisplayModelSnapshot {
        DisplayModelNames.requireValid(modelName)
        val held = holder.heldEntities.toMap()
        check(held.values.toSet().size == held.size) { "Duplicate held entity UUID" }
        val canonicalKeys = DisplayHolderNaming.canonicalKeys(held.keys)
        val origin = DisplayFactory.modelOrigin(holder)
        val resolved = held.map { (key, uuid) ->
            val entity = Bukkit.getEntity(uuid)
                ?: throw IllegalStateException("Held entity $key ($uuid) is not loaded")
            if (!entity.isValid) throw IllegalStateException("Held entity $key ($uuid) is not valid")
            val display = entity as? Display
                ?: throw IllegalStateException("Held entity $key ($uuid) is not a display")
            when (display) {
                is ItemDisplay, is BlockDisplay, is TextDisplay -> Unit
                else -> throw IllegalStateException("Held entity $key ($uuid) has an unsupported display type")
            }
            ResolvedDisplay(canonicalKeys.getValue(key), display)
        }
        val displays = resolved.sortedWith(
            Comparator { first, second -> DisplayHolderNaming.KEY_ORDER.compare(first.holderKey, second.holderKey) }
        ).map { captureDisplay(it, origin) }
        return DisplayModelSnapshot(DISPLAY_MODEL_SCHEMA_VERSION, modelName, displays)
    }

    private fun captureDisplay(resolved: ResolvedDisplay, origin: Location): DisplaySnapshot {
        val display = resolved.display
        val holderKey = resolved.holderKey
        val label = if (DisplayHolderNaming.isInternalKey(holderKey)) null else holderKey
        val transformation = captureTransformation(display, origin)
        val billboard = DisplayBillboard.valueOf(display.billboard.name)
        val brightness = display.brightness?.let {
            BrightnessSnapshot(it.blockLight, it.skyLight)
        }
        val glowColor = display.glowColorOverride?.asRGB()
        return when (display) {
            is ItemDisplay -> ItemDisplaySnapshot(
                holderKey = holderKey,
                label = label,
                transformation = transformation,
                billboard = billboard,
                brightness = brightness,
                glowColor = glowColor,
                material = display.itemStack.type.name,
                itemDisplayTransform = DisplayItemTransform.valueOf(display.itemDisplayTransform.name)
            )
            is BlockDisplay -> BlockDisplaySnapshot(
                holderKey = holderKey,
                label = label,
                transformation = transformation,
                billboard = billboard,
                brightness = brightness,
                glowColor = glowColor,
                material = display.block.material.name
            )
            is TextDisplay -> TextDisplaySnapshot(
                holderKey = holderKey,
                label = label,
                transformation = transformation,
                billboard = billboard,
                brightness = brightness,
                glowColor = glowColor,
                text = PlainTextComponentSerializer.plainText().serialize(display.text()),
                alignment = DisplayTextAlignment.valueOf(display.alignment.name),
                backgroundColor = display.backgroundColor?.asRGB()
            )
            else -> throw IllegalStateException("Unsupported display type for $holderKey")
        }
    }

    private fun captureTransformation(display: Display, origin: Location): TransformationSnapshot {
        val location = display.location
        if (location.world != origin.world) {
            throw IllegalStateException("Display and model origin are in different worlds")
        }
        val transformation = display.transformation
        val offset = Vector3f(
            (location.x - origin.x).toFloat(),
            (location.y - origin.y).toFloat(),
            (location.z - origin.z).toFloat()
        )
        val combined = Transformation(
            Vector3f(
                transformation.translation.x + offset.x,
                transformation.translation.y + offset.y,
                transformation.translation.z + offset.z
            ),
            Quaternionf(transformation.leftRotation),
            Vector3f(transformation.scale),
            Quaternionf(transformation.rightRotation)
        )
        try {
            val result = TransformationSnapshot.fromTransformation(combined)
            val entityMatrix = Matrix4f()
                .translate(transformation.translation)
                .rotate(transformation.leftRotation)
                .scale(transformation.scale)
                .rotate(transformation.rightRotation)
            result.requireMatrixRoundTrip(Matrix4f().translate(offset).mul(entityMatrix))
            return result
        } catch (exception: IllegalArgumentException) {
            throw IllegalStateException("Display transformation cannot be represented as TRS", exception)
        }
    }

    private data class ResolvedDisplay(val holderKey: String, val display: Display)
}
