package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.i18n.PlayerTranslationHandler
import io.github.pylonmc.rebar.item.RebarItem
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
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

    private fun clean(player: Player) {
        player.inventory.contents.forEach(::clean)
        clean(player.itemOnCursor)
    }

    private fun clean(stack: ItemStack?) {
        if (stack == null || stack.isEmpty) return
        val item = RebarItem.fromStack(stack) ?: return
        if (item.addon != DisplayModelEditor.instance) return

        PlayerTranslationHandler.resetItem(stack)
        when (item) {
            is CreateDisplayTool -> stack.lore(CreateDisplayTool.lore(item.currentType()))
            is EditMaterialTool -> stack.lore(EditMaterialTool.lore())
            is EditTextTool -> stack.lore(EditTextTool.lore())
            is TranslateTool -> stack.lore(TranslateTool.lore(item.currentMode()))
            is ScaleTool -> stack.lore(ScaleTool.lore(item.currentMode()))
            is RotateTool -> stack.lore(RotateTool.lore(item.currentMode()))
            else -> stack.lore(
                stack.lore().orEmpty().filter { plainText.serialize(it) != "Display Model Editor" }
            )
        }
    }
}
