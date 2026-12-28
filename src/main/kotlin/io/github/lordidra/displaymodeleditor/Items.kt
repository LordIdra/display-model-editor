package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.papermc.paper.datacomponent.DataComponentTypes
import net.kyori.adventure.text.Component
import org.bukkit.Material

object Items {
    private fun tool(key: String, model: Material, lore: List<Component>) = ItemStackBuilder.rebar(
        Material.CLAY_BALL,
        Keys.key(key)
    ).set(DataComponentTypes.ITEM_MODEL, model.key()).clearLore().lore(lore).build()

    val displayModelCreator = ItemStackBuilder.rebar(
        Material.SMOOTH_STONE,
        Keys.key("display_model_creator")
    ).clearLore().build()
    val createDisplayTool = tool("create_display", Material.BLAZE_ROD, CreateDisplayTool.lore(DisplayType.ITEM))
    val editMaterialTool = tool("edit_material", Material.BRUSH, EditMaterialTool.lore())
    val editTextTool = tool("edit_text", Material.OAK_SIGN, EditTextTool.lore())
    val translateTool = tool("translate", Material.ARROW, TranslateTool.lore())
    val scaleTool = tool("scale", Material.AMETHYST_SHARD, ScaleTool.lore())
    val rotateTool = tool("rotate", Material.MAGMA_CREAM, RotateTool.lore())
    val gridTool = tool(GridTool.ITEM_KEY, Material.COPPER_GRATE, GridTool.lore())
    val labelTool = tool(LabelTool.ITEM_KEY, Material.PAPER, LabelTool.lore())
    val brightnessTool = tool(BrightnessTool.ITEM_KEY, Material.GLOWSTONE_DUST, BrightnessTool.lore())
    val glowColorTool = tool("glow_color", Material.YELLOW_DYE, GlowColorTool.lore())
    val billboardTool = tool("billboard", Material.SPYGLASS, BillboardTool.lore())
    val deleteTool = tool(DeleteTool.ITEM_KEY, Material.REDSTONE, DeleteTool.lore())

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
