package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.content.guide.RebarGuide
import io.github.pylonmc.rebar.guide.pages.base.SearchPage
import io.github.pylonmc.rebar.item.builder.ItemStackBuilder
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import xyz.xenondevs.invui.Click
import xyz.xenondevs.invui.item.AbstractBoundItem
import xyz.xenondevs.invui.item.Item
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.window.AnvilWindow

class MaterialSearchPage(private val onSelect: (Material) -> Unit) : SearchPage(Keys.key("material_search")) {
    override fun open(player: Player): AnvilWindow? {
        val window = super.open(player) ?: return null
        window.addCloseHandler {
            RebarGuide.history[player.uniqueId]?.remove(this)
        }
        return window
    }

    override fun getItemNamePairs(player: Player, search: String): List<Pair<Item, String>> =
        Material.entries
            .filter { it.isBlock && it.isItem && !it.isAir }
            .map { material ->
                val searchName = material.name.lowercase().replace('_', ' ')
                MaterialButton(material, Component.translatable(material.translationKey())) to searchName
            }

    private inner class MaterialButton(
        private val material: Material,
        private val name: Component
    ) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(material).name(name)

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType == ClickType.LEFT) onSelect(material)
        }
    }
}
