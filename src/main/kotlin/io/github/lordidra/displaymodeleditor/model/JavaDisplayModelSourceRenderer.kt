package io.github.lordidra.displaymodeleditor.model

/** Renders snapshots as Java entity-holder constructor fragments. */
public class JavaDisplayModelSourceRenderer : DisplayModelSourceRenderer {
    public override val language: DisplayModelSourceLanguage = DisplayModelSourceLanguage.JAVA

    public override fun render(snapshot: DisplayModelSnapshot, version: Int): String {
        DisplayModelContract.validate(snapshot)
        require(version > 0) { "Model version must be positive" }
        val source = buildString {
            snapshot.displays.forEachIndexed { index, display ->
                val variable = "display_${index + 1}"
                val entity = when (display) {
                    is ItemDisplaySnapshot -> "org.bukkit.entity.ItemDisplay"
                    is BlockDisplaySnapshot -> "org.bukkit.entity.BlockDisplay"
                    is TextDisplaySnapshot -> "org.bukkit.entity.TextDisplay"
                }
                val builder = when (display) {
                    is ItemDisplaySnapshot -> "io.github.pylonmc.rebar.entity.display.ItemDisplayBuilder"
                    is BlockDisplaySnapshot -> "io.github.pylonmc.rebar.entity.display.BlockDisplayBuilder"
                    is TextDisplaySnapshot -> "io.github.pylonmc.rebar.entity.display.TextDisplayBuilder"
                }
                append(entity).append(' ').append(variable).append(" = new ").append(builder).append("()\n")
                append("    .persistent(true)\n")
                append("    .build(origin);\n")
                when (display) {
                    is ItemDisplaySnapshot -> {
                        append(variable).append(".setItemStack(org.bukkit.inventory.ItemStack.of(org.bukkit.Material.valueOf(")
                            .append(DisplayModelSourceStrings.java(display.material)).append(")));\n")
                        append(variable).append(".setItemDisplayTransform(")
                            .append("org.bukkit.entity.ItemDisplay.ItemDisplayTransform.")
                            .append(display.itemDisplayTransform.name).append(");\n")
                    }
                    is BlockDisplaySnapshot -> {
                        append(variable).append(".setBlock(org.bukkit.Material.valueOf(")
                            .append(DisplayModelSourceStrings.java(display.material))
                            .append(").createBlockData());\n")
                    }
                    is TextDisplaySnapshot -> {
                        append(variable).append(".text(net.kyori.adventure.text.Component.text(")
                            .append(DisplayModelSourceStrings.java(display.text)).append("));\n")
                        append(variable).append(".setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.")
                            .append(display.alignment.name).append(");\n")
                        append(variable).append(".setBackgroundColor(")
                            .append(color(display.backgroundColor)).append(");\n")
                    }
                }
                appendTransformation(variable, display.transformation)
                append(variable).append(".setBillboard(org.bukkit.entity.Display.Billboard.")
                    .append(display.billboard.name).append(");\n")
                val brightness = display.brightness
                if (brightness == null) {
                    append(variable).append(".setBrightness(null);\n")
                } else {
                    append(variable).append(".setBrightness(new org.bukkit.entity.Display.Brightness(")
                        .append(brightness.blockLight).append(", ").append(brightness.skyLight).append("));\n")
                }
                append(variable).append(".setGlowColorOverride(").append(color(display.glowColor)).append(");\n")
                append(variable).append(".setGlowing(").append(display.glowColor != null).append(");\n")
                append("holder.addEntity(").append(DisplayModelSourceStrings.java(display.holderKey))
                    .append(", ").append(variable).append(");\n")
            }
        }
        return DisplayModelSourceCodec.embed(source, snapshot)
    }

    private fun StringBuilder.appendTransformation(variable: String, transformation: TransformationSnapshot) {
        val translation = transformation.translation
        val leftRotation = transformation.leftRotation
        val scale = transformation.scale
        val rightRotation = transformation.rightRotation
        append(variable).append(".setTransformation(new org.bukkit.util.Transformation(\n")
        append("    new org.joml.Vector3f(").append(float(translation.x)).append(", ").append(float(translation.y))
            .append(", ").append(float(translation.z)).append("),\n")
        append("    new org.joml.Quaternionf(").append(quaternion(leftRotation)).append("),\n")
        append("    new org.joml.Vector3f(").append(float(scale.x)).append(", ").append(float(scale.y))
            .append(", ").append(float(scale.z)).append("),\n")
        append("    new org.joml.Quaternionf(").append(quaternion(rightRotation)).append(")));\n")
    }

    private fun quaternion(value: QuaternionSnapshot): String =
        float(value.x) + ", " + float(value.y) + ", " + float(value.z) + ", " + float(value.w)

    private fun color(value: Int?): String = value?.let { "org.bukkit.Color.fromRGB($it)" } ?: "null"

    private fun float(value: Float): String = value.toString() + "f"
}
