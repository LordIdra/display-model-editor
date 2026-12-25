package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import org.bukkit.Material

object Items {
    val displayModelCreator = ItemStackBuilder.rebar(
        Material.SMOOTH_STONE,
        Keys.key("display_model_creator")
    ).clearLore().build()
    val createDisplayTool = ItemStackBuilder.rebar(
        Material.BLAZE_ROD,
        Keys.key("create_display")
    ).clearLore().lore(CreateDisplayTool.lore(DisplayType.ITEM)).build()
    val editMaterialTool = ItemStackBuilder.rebar(
        Material.BRUSH,
        Keys.key("edit_material")
    ).clearLore().lore(EditMaterialTool.lore()).build()
    val editTextTool = ItemStackBuilder.rebar(
        Material.NAME_TAG,
        Keys.key("edit_text")
    ).clearLore().lore(EditTextTool.lore()).build()
    val translateTool = ItemStackBuilder.rebar(
        Material.ARROW,
        Keys.key("translate")
    ).clearLore().lore(TranslateTool.lore()).build()
    val scaleTool = ItemStackBuilder.rebar(
        Material.SLIME_BALL,
        Keys.key("scale")
    ).clearLore().lore(ScaleTool.lore()).build()
    val rotateTool = ItemStackBuilder.rebar(
        Material.COMPASS,
        Keys.key("rotate")
    ).clearLore().lore(RotateTool.lore()).build()
    val gridTool = ItemStackBuilder.rebar(
        GridTool.ITEM_MATERIAL,
        Keys.key(GridTool.ITEM_KEY)
    ).clearLore().lore(GridTool.lore()).build()
    val labelTool = ItemStackBuilder.rebar(
        LabelTool.ITEM_MATERIAL,
        Keys.key(LabelTool.ITEM_KEY)
    ).clearLore().lore(LabelTool.lore()).build()
    val brightnessTool = ItemStackBuilder.rebar(
        BrightnessTool.ITEM_MATERIAL,
        Keys.key(BrightnessTool.ITEM_KEY)
    ).clearLore().lore(BrightnessTool.lore()).build()
    val glowColorTool = ItemStackBuilder.rebar(
        Material.FIREWORK_STAR,
        Keys.key("glow_color")
    ).clearLore().lore(GlowColorTool.lore()).build()
    val billboardTool = ItemStackBuilder.rebar(
        Material.BOOK,
        Keys.key("billboard")
    ).clearLore().lore(BillboardTool.lore()).build()
    val deleteTool = ItemStackBuilder.rebar(
        DeleteTool.ITEM_MATERIAL,
        Keys.key(DeleteTool.ITEM_KEY)
    ).clearLore().lore(DeleteTool.lore()).build()

    fun initialize() {
        RebarItem.register<RebarItem>(displayModelCreator)
            .withBlock(DisplayModelCreatorBlock::class.java)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<CreateDisplayTool>(createDisplayTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<EditMaterialTool>(editMaterialTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<EditTextTool>(editTextTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<TranslateTool>(translateTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<ScaleTool>(scaleTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<RotateTool>(rotateTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<GridTool>(gridTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<LabelTool>(labelTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<BrightnessTool>(brightnessTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<GlowColorTool>(glowColorTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<BillboardTool>(billboardTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        RebarItem.register<DeleteTool>(deleteTool)
            .withGuidePage(EditorCategory.page)
            .hideFromGuide()
            .hideFromGuideUnlessAdmin()
        CreateDisplayTool.initialize()
        DisplayEditTool.initialize()
    }
}
