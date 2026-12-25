package io.github.lordidra.displaymodeleditor.model

/** Renders snapshots as Kotlin entity-holder constructor fragments. */
public class KotlinDisplayModelSourceRenderer : DisplayModelSourceRenderer {
    public override val language: DisplayModelSourceLanguage = DisplayModelSourceLanguage.KOTLIN

    public override fun render(snapshot: DisplayModelSnapshot, version: Int): String {
        DisplayModelContract.validate(snapshot)
        require(version > 0) { "Model version must be positive" }
        val source = buildString {
            snapshot.displays.forEachIndexed { index, display ->
                val variable = "display_${index + 1}"
                val builder = when (display) {
                    is ItemDisplaySnapshot -> "io.github.pylonmc.rebar.entity.display.ItemDisplayBuilder"
                    is BlockDisplaySnapshot -> "io.github.pylonmc.rebar.entity.display.BlockDisplayBuilder"
                    is TextDisplaySnapshot -> "io.github.pylonmc.rebar.entity.display.TextDisplayBuilder"
                }
                append("val ").append(variable).append(" = ").append(builder).append("()\n")
                append("    .persistent(true)\n")
                append("    .build(origin)\n")
                when (display) {
                    is ItemDisplaySnapshot -> {
                        append(variable).append(".itemStack = org.bukkit.inventory.ItemStack.of(")
                            .append("org.bukkit.Material.valueOf(")
                            .append(DisplayModelSourceStrings.kotlin(display.material)).append("))\n")
                        append(variable).append(".itemDisplayTransform = ")
                            .append("org.bukkit.entity.ItemDisplay.ItemDisplayTransform.")
                            .append(display.itemDisplayTransform.name).append('\n')
                    }
                    is BlockDisplaySnapshot -> {
                        append(variable).append(".block = org.bukkit.Material.valueOf(")
                            .append(DisplayModelSourceStrings.kotlin(display.material))
                            .append(").createBlockData()\n")
                    }
                    is TextDisplaySnapshot -> {
                        append(variable).append(".text(net.kyori.adventure.text.Component.text(")
                            .append(DisplayModelSourceStrings.kotlin(display.text)).append("))\n")
                        append(variable).append(".alignment = org.bukkit.entity.TextDisplay.TextAlignment.")
                            .append(display.alignment.name).append('\n')
                        append(variable).append(".backgroundColor = ").append(color(display.backgroundColor)).append('\n')
                    }
                }
                appendTransformation(variable, display.transformation)
                append(variable).append(".billboard = org.bukkit.entity.Display.Billboard.")
                    .append(display.billboard.name).append('\n')
                val brightness = display.brightness
                if (brightness == null) {
                    append(variable).append(".brightness = null\n")
                } else {
                    append(variable).append(".brightness = org.bukkit.entity.Display.Brightness(")
                        .append(brightness.blockLight).append(", ").append(brightness.skyLight).append(")\n")
                }
                append(variable).append(".glowColorOverride = ").append(color(display.glowColor)).append('\n')
                append(variable).append(".isGlowing = ").append(display.glowColor != null).append('\n')
                append("holder.addEntity(").append(DisplayModelSourceStrings.kotlin(display.holderKey))
                    .append(", ").append(variable).append(")\n")
            }
        }
        return DisplayModelSourceCodec.embed(source, snapshot)
    }

    private fun StringBuilder.appendTransformation(variable: String, transformation: TransformationSnapshot) {
        val translation = transformation.translation
        val leftRotation = transformation.leftRotation
        val scale = transformation.scale
        val rightRotation = transformation.rightRotation
        append(variable).append(".transformation = org.bukkit.util.Transformation(\n")
        append("    org.joml.Vector3f(").append(float(translation.x)).append(", ").append(float(translation.y))
            .append(", ").append(float(translation.z)).append("),\n")
        append("    org.joml.Quaternionf(").append(quaternion(leftRotation)).append("),\n")
        append("    org.joml.Vector3f(").append(float(scale.x)).append(", ").append(float(scale.y))
            .append(", ").append(float(scale.z)).append("),\n")
        append("    org.joml.Quaternionf(").append(quaternion(rightRotation)).append(")\n")
        append(")\n")
    }

    private fun quaternion(value: QuaternionSnapshot): String =
        float(value.x) + ", " + float(value.y) + ", " + float(value.z) + ", " + float(value.w)

    private fun color(value: Int?): String = value?.let { "org.bukkit.Color.fromRGB($it)" } ?: "null"

    private fun float(value: Float): String = value.toString() + "f"
}
