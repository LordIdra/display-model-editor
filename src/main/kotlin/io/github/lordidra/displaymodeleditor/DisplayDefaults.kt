package io.github.lordidra.displaymodeleditor

/** Default display scales, independent of server runtime. */
object DisplayDefaults {
    const val ITEM_SCALE: Float = 0.2f
    const val BLOCK_SCALE: Float = 0.3f
    const val TEXT_SCALE: Float = 0.25f

    @JvmStatic
    fun scale(type: DisplayType): Float = when (type) {
        DisplayType.ITEM -> ITEM_SCALE
        DisplayType.BLOCK -> BLOCK_SCALE
        DisplayType.TEXT -> TEXT_SCALE
    }
}
