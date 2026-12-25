package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.content.guide.RebarGuide
import io.github.pylonmc.rebar.guide.pages.base.SimpleStaticGuidePage
import org.bukkit.Material

object EditorCategory {
    val page = SimpleStaticGuidePage(Keys.key("display_model_editor"))

    fun initialize() {
        RebarGuide.rootPage.addPage(Material.ITEM_FRAME, page)
    }
}
