package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import org.bukkit.Material

object Items {
    val displayModelCreator = ItemStackBuilder.rebar(
        Material.SMOOTH_STONE,
        Keys.key("display_model_creator")
    ).build()
    val createDisplayTool = ItemStackBuilder.rebar(
        Material.BLAZE_ROD,
        Keys.key("create_display")
    ).lore(CreateDisplayTool.lore(DisplayType.ITEM)).build()
    val editMaterialTool = ItemStackBuilder.rebar(
        Material.BRUSH,
        Keys.key("edit_material")
    ).lore(EditMaterialTool.lore()).build()
    val editTextTool = ItemStackBuilder.rebar(
        Material.NAME_TAG,
        Keys.key("edit_text")
    ).lore(EditTextTool.lore()).build()
    val translateTool = ItemStackBuilder.rebar(
        Material.ARROW,
        Keys.key("translate")
    ).lore(TranslateTool.lore()).build()
    val scaleTool = ItemStackBuilder.rebar(
        Material.SLIME_BALL,
        Keys.key("scale")
    ).lore(ScaleTool.lore()).build()
    val rotateTool = ItemStackBuilder.rebar(
        Material.COMPASS,
        Keys.key("rotate")
    ).lore(RotateTool.lore()).build()

    fun initialize() {
        RebarItem.register<RebarItem>(displayModelCreator)
            .withBlock(DisplayModelCreatorBlock::class.java)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        RebarItem.register<CreateDisplayTool>(createDisplayTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        RebarItem.register<EditMaterialTool>(editMaterialTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        RebarItem.register<EditTextTool>(editTextTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        RebarItem.register<TranslateTool>(translateTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        RebarItem.register<ScaleTool>(scaleTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        RebarItem.register<RotateTool>(rotateTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuideUnlessAdmin()
        CreateDisplayTool.initialize()
        DisplayEditTool.initialize()
    }
}
