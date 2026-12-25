package io.github.lordidra.displaymodeleditor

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

class MaterialSearchPage(private val onSelect: (Material) -> Unit) : SearchPage(Keys.key("material_search")) {
    override fun getItemNamePairs(player: Player, search: String): List<Pair<Item, String>> =
        Material.entries
            .filter { it.isBlock && it.isItem && !it.isAir }
            .map { material ->
                val searchName = material.name.lowercase().replace('_', ' ')
                val displayName = searchName.split(' ').joinToString(" ") { word ->
                    word.replaceFirstChar { it.uppercase() }
                }
                MaterialButton(material, displayName) to searchName
            }

    private inner class MaterialButton(
        private val material: Material,
        private val name: String
    ) : AbstractBoundItem() {
        override fun getItemProvider(player: Player): ItemProvider =
            ItemStackBuilder.of(material).name(Component.text(name))

        override fun handleClick(clickType: ClickType, player: Player, click: Click) {
            if (clickType == ClickType.LEFT) onSelect(material)
        }
    }
}
