package io.github.lordidra.displaymodeleditor.model

/** Renders snapshots as Kotlin entity-holder constructor fragments. */
public class KotlinDisplayModelSourceRenderer : DisplayModelSourceRenderer {
    public override val language: DisplayModelSourceLanguage = DisplayModelSourceLanguage.KOTLIN

    public override fun render(snapshot: DisplayModelSnapshot, version: Int): String {
        DisplayModelContract.validate(snapshot)
        require(version > 0) { "Model version must be positive" }
        val source = buildString {
            append(DisplaySourceSupport.originAssignment(language))
            snapshot.displays.forEach { display ->
                append("addEntity(").append(DisplayModelSourceStrings.kotlin(display.holderKey)).append(", ")
                when (display) {
                    is ItemDisplaySnapshot -> append("ItemDisplayBuilder()\n")
                    is BlockDisplaySnapshot -> append("BlockDisplayBuilder()\n")
                    is TextDisplaySnapshot -> append("TextDisplayBuilder()\n")
                }
                when (display) {
                    is ItemDisplaySnapshot -> {
                        if (display.material != "STONE") {
                            append(".material(").append(DisplaySourceSupport.material(display.material)).append(")\n")
                        }
                        if (display.itemDisplayTransform != DisplayItemTransform.NONE &&
                            display.itemDisplayTransform != DisplayItemTransform.FIXED
                        ) {
                            append(".itemDisplayTransform(ItemDisplay.ItemDisplayTransform.")
                                .append(display.itemDisplayTransform.name).append(")\n")
                        }
                    }
                    is BlockDisplaySnapshot -> {
                        if (display.material != "STONE") {
                            append(".material(").append(DisplaySourceSupport.material(display.material)).append(")\n")
                        }
                    }
                    is TextDisplaySnapshot -> {
                        if (display.text.isNotEmpty()) {
                            append(".text(Component.text(")
                                .append(DisplayModelSourceStrings.kotlin(display.text)).append("))\n")
                        }
                        if (display.alignment != DisplayTextAlignment.CENTER) {
                            append(".alignment(TextDisplay.TextAlignment.")
                                .append(display.alignment.name).append(")\n")
                        }
                        display.backgroundColor?.let {
                            append(".backgroundColor(").append(DisplaySourceSupport.color(it)).append(")\n")
                        }
                    }
                }
                val transformation = DisplaySourceSupport.transformation(display, language)
                if (transformation.isNotEmpty()) {
                    append(".transformation(\n        ")
                    append(transformation.trimEnd().replace("\n", "\n        "))
                    append("\n    )\n")
                }
                display.brightness?.let {
                    append(".brightness(").append(DisplaySourceSupport.brightness(it)).append(")\n")
                }
                display.glowColor?.let {
                    append(".glow(").append(DisplaySourceSupport.color(it)).append(")\n")
                }
                if (display.billboard != DisplayBillboard.FIXED && display !is BlockDisplaySnapshot) {
                    append(".billboard(Display.Billboard.").append(display.billboard.name).append(")\n")
                }
                append(".build(origin)")
                if (display is BlockDisplaySnapshot && display.billboard != DisplayBillboard.FIXED) {
                    append(".also { it.billboard = Display.Billboard.")
                        .append(display.billboard.name).append(" }")
                }
                append(")\n")
            }
        }
        return DisplayModelSourceCodec.embed(DisplaySourceSupport.indentChain(source), snapshot)
    }
}
