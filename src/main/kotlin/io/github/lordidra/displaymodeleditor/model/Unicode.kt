package io.github.lordidra.displaymodeleditor.model

internal fun String.hasValidUnicode(): Boolean {
    var index = 0
    while (index < length) {
        val character = this[index]
        when {
            character.isHighSurrogate() -> {
                if (index + 1 >= length || !this[index + 1].isLowSurrogate()) return false
                index += 2
            }
            character.isLowSurrogate() -> return false
            else -> index++
        }
    }
    return true
}

internal fun String.requireValidUnicode() {
    require(hasValidUnicode()) { "Unpaired Unicode surrogate" }
}
