package io.github.lordidra.displaymodeleditor

import io.github.lordidra.displaymodeleditor.model.DisplayModelNames
import io.github.pylonmc.rebar.block.BlockStorage
import io.github.pylonmc.rebar.block.RebarBlock
import io.github.pylonmc.rebar.block.context.BlockBreakContext
import io.github.pylonmc.rebar.block.context.BlockCreateContext
import io.github.pylonmc.rebar.block.interfaces.BlockBreakRebarBlockHandler
import io.github.pylonmc.rebar.block.interfaces.EntityHolderRebarBlock
import io.github.pylonmc.rebar.block.interfaces.GuiRebarBlock
import io.github.pylonmc.rebar.block.interfaces.InteractRebarBlockHandler
import io.github.pylonmc.rebar.i18n.RebarArgument
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import io.github.pylonmc.rebar.util.gui.GuiItems
import io.github.pylonmc.rebar.util.position.position
import io.github.pylonmc.rebar.waila.WailaDisplay
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.ItemProvider

class DisplayModelCreatorBlock : RebarBlock, GuiRebarBlock, InteractRebarBlockHandler, EntityHolderRebarBlock, BlockBreakRebarBlockHandler {
    private var material: Material
    private var modelName: String? = null
    private val materialKey by lazy { Keys.key("material") }
    private val modelNameKey by lazy { Keys.key("model_name") }

    @JvmOverloads
    constructor(block: Block, context: BlockCreateContext, modelName: String? = null) : super(block, context) {
        material = block.type
        setModelName(modelName)
    }

    @JvmOverloads
    constructor(block: Block, pdc: PersistentDataContainer, modelName: String? = null) : super(block, pdc) {
        material = pdc.get(materialKey, PersistentDataType.STRING)?.let(Material::valueOf) ?: block.type
        block.type = material
        setModelName(modelName ?: pdc.get(modelNameKey, PersistentDataType.STRING))
    }

    /** Sets a validated model name, or clears it when null. */
    fun setModelName(modelName: String?) {
        if (modelName != null) DisplayModelNames.requireValid(modelName)
        this.modelName = modelName
    }

    override fun write(pdc: PersistentDataContainer) {
        super.write(pdc)
        pdc.set(materialKey, PersistentDataType.STRING, material.name)
        val name = modelName
        if (name == null) {
            pdc.remove(modelNameKey)
        } else {
            pdc.set(modelNameKey, PersistentDataType.STRING, name)
        }
        pdc.set(EntityHolderRebarBlock.entityKey, heldEntities)
    }

    override fun getWaila(player: Player): WailaDisplay? {
        val name = modelName ?: return super.getWaila(player)
        return WailaDisplay.of(this, player, Component.text(name))
    }

    override fun onPreBlockBreak(context: BlockBreakContext): Boolean = context is BlockBreakContext.Delete

    override fun createGui(): Gui = Gui.builder()
        .setStructure("# # I M D N # # #")
        .addIngredient('#', GuiItems.background())
        .addIngredient('I', InfoGuiButton())
        .addIngredient('M', MaterialGuiButton())
        .addIngredient('D', DeleteGuiButton())
        .addIngredient('N', NameGuiButton())
        .build()

    override fun onInteractedWith(event: PlayerInteractEvent, priority: EventPriority) {
        if (priority != EventPriority.NORMAL || !event.action.isRightClick || event.hand != EquipmentSlot.HAND) return
        if (!event.player.hasPermission(OPEN_PERMISSION)) {
            event.setUseInteractedBlock(Event.Result.DENY)
            event.setUseItemInHand(Event.Result.DENY)
        }
    }

    private fun selectMaterial(player: Player, selected: Material) {
        material = selected
        block.type = selected
        refreshGui()
        player.closeInventory()
        open(player)
    }

    private fun editModelName(player: Player) {
        AnvilInputWindow(
            initialText = modelName.orEmpty(),
            title = "Model name",
            validator = { value -> value.isEmpty() || DisplayModelNames.isValid(value) },
            onCancel = { menuPlayer ->
                menuPlayer.closeInventory()
                open(menuPlayer)
            },
            onConfirm = { menuPlayer, value ->
                setModelName(if (value.isEmpty()) null else value)
                refreshGui()
                menuPlayer.closeInventory()
                open(menuPlayer)
            }
        ).open(player)
    }

    private inner class InfoGuiButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider {
            val entities = heldEntities.values.mapNotNull { Bukkit.getEntity(it) }
            return ItemStackBuilder.of(Material.BOOK)
                .name(Component.translatable("displaymodeleditor.gui.info"))
                .lore(
                    loreLine("item", entities.count { it is ItemDisplay }),
                    loreLine("block", entities.count { it is BlockDisplay }),
                    loreLine("text", entities.count { it is TextDisplay })
                )
        }

        override fun handleClick(clickType: ClickType, player: Player, click: Click) = Unit

        private fun loreLine(type: String, count: Int): Component = Component.translatable(
            "displaymodeleditor.lore.info.$type",
            RebarArgument.of("count", count)
        )
    }

    private inner class MaterialGuiButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(material).name(Component.translatable("displaymodeleditor.gui.change_material"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            MaterialSearchPage { selected -> selectMaterial(player, selected) }.open(player)
        }
    }

    private inner class NameGuiButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.NAME_TAG).name(Component.text("Model name"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            editModelName(player)
        }
    }

    private inner class DeleteGuiButton : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(Material.RED_CONCRETE)
                .name(Component.translatable("displaymodeleditor.gui.delete"))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType != ClickType.LEFT) return
            player.closeInventory()
            BlockStorage.breakBlock(
                this@DisplayModelCreatorBlock.block.position,
                BlockBreakContext.Delete(this@DisplayModelCreatorBlock.block)
            )
        }
    }

    companion object {
        const val OPEN_PERMISSION = "displaymodeleditor.open_creator"
    }
}
