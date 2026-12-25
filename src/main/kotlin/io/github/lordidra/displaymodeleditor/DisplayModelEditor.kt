package io.github.lordidra.displaymodeleditor

import io.github.pylonmc.rebar.addon.RebarAddon
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.permissions.Permission
import org.bukkit.permissions.PermissionDefault
import org.bukkit.plugin.java.JavaPlugin
import java.util.Locale

@Suppress("unused")
class DisplayModelEditor : JavaPlugin(), RebarAddon {

    override fun onEnable() {
        registerWithRebar()
        instance = this
        server.pluginManager.addPermission(Permission(DisplayModelCreatorBlock.OPEN_PERMISSION, PermissionDefault.OP))
        temporaryDisplayManager = TemporaryDisplayManager(this)
        selectionManager = DisplaySelectionManager(this)
        occluderManager = OccluderManager()
        gridManager = GridManager(this)
        translationManager = TranslationManager(this)
        scalingManager = ScalingManager(this)
        rotationManager = RotationManager(this)
        EditorCategory.initialize()
        Items.initialize()
        FooterCleanup.initialize(this)
    }

    override val javaPlugin: JavaPlugin = this
    override val material = Material.ITEM_FRAME
    override val defaultLanguage: Locale = Locale.ENGLISH
    override val footerName = displayName
        .decoration(TextDecoration.ITALIC, false)
        .color(NamedTextColor.BLUE)

    companion object {
        lateinit var instance: DisplayModelEditor
            private set
        lateinit var temporaryDisplayManager: TemporaryDisplayManager
            private set
        lateinit var selectionManager: DisplaySelectionManager
            private set
        lateinit var occluderManager: OccluderManager
            private set
        lateinit var gridManager: GridManager
            private set
        lateinit var translationManager: TranslationManager
            private set
        lateinit var scalingManager: ScalingManager
            private set
        lateinit var rotationManager: RotationManager
            private set
    }
}
