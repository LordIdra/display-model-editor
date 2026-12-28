package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import io.github.pylonmc.rebar.item.RebarItem
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.kyori.adventure.translation.GlobalTranslator
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryCreativeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin

object FooterCleanup : Listener {
    private val plainText = PlainTextComponentSerializer.plainText()

    fun initialize(plugin: JavaPlugin) {
        plugin.server.pluginManager.registerEvents(this, plugin)
        plugin.server.onlinePlayers.forEach(::clean)
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        clean(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onCreativeAction(event: InventoryCreativeEvent) {
        val player = event.whoClicked as? Player ?: return
        val cursor = event.cursor
        if (clean(cursor, player)) event.cursor = cursor
        val current = event.currentItem
        if (current != null && clean(current, player)) event.currentItem = current
    }

    private fun clean(player: Player) {
        for (slot in 0 until player.inventory.size) {
            val stack = player.inventory.getItem(slot) ?: continue
            if (clean(stack, player)) player.inventory.setItem(slot, stack)
        }
        val cursor = player.itemOnCursor
        if (clean(cursor, player)) player.setItemOnCursor(cursor)
    }

    private fun clean(stack: ItemStack?, player: Player): Boolean {
        if (stack == null || stack.isEmpty) return false
        val item = RebarItem.fromStack(stack) ?: return false
        if (item.addon != DisplayModelEditor.instance) return false

        PlayerTranslationHandler.resetItem(stack)
        val lore = when (item) {
            is CreateDisplayTool -> CreateDisplayTool.lore(item.currentType())
            is EditMaterialTool -> EditMaterialTool.lore()
            is EditTextTool -> EditTextTool.lore()
            is TranslateTool -> TranslateTool.lore(item.currentMode())
            is ScaleTool -> ScaleTool.lore(item.currentMode())
            is RotateTool -> RotateTool.lore(item.currentMode())
            is GridTool -> GridTool.lore()
            is LabelTool -> LabelTool.lore()
            is BrightnessTool -> BrightnessTool.lore()
            is GlowColorTool -> GlowColorTool.lore()
            is BillboardTool -> BillboardTool.lore()
            is DeleteTool -> DeleteTool.lore()
            else -> {
                val footerTexts = (
                    listOf(player.locale(), DisplayModelEditor.instance.defaultLanguage)
                        .map { locale ->
                            plainText.serialize(
                                GlobalTranslator.render(DisplayModelEditor.instance.footerName, locale)
                            )
                        } + plainText.serialize(DisplayModelEditor.instance.footerName)
                    ).toSet()
                stack.lore().orEmpty().filterNot { plainText.serialize(it).trim() in footerTexts }
            }
        }
        ItemStackBuilder.of(stack).clearLore().lore(lore)
        return true
    }
}
