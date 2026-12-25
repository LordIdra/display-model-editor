package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.content.guide.RebarGuide
import io.github.pylonmc.rebar.guide.pages.base.SimpleStaticGuidePage
import org.bukkit.Material
import org.bukkit.entity.Player

object EditorCategory {
    val page = object : SimpleStaticGuidePage(Keys.key("display_model_editor")) {
        override fun shouldDisplay(player: Player): Boolean =
            player.hasPermission("rebar.guide.view_admin_pages")
    }

    fun initialize() {
        RebarGuide.rootPage.addPage(Material.ITEM_FRAME, page)
    }
}
