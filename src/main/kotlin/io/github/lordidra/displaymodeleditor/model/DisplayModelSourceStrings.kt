package io.github.lordidra.displaymodeleditor.model

/** Double-quoted literals for generated source; non-ASCII UTF-16 units use four-digit Unicode escapes. */
public object DisplayModelSourceStrings {
    @JvmStatic
    public fun java(value: String): String = buildString {
        append('"')
        value.requireValidUnicode()
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\u000C' -> append("\\f")
                '\r' -> append("\\r")
                else -> when {
                    character < ' ' || character == '\u007F' ->
                        append('\\').append(character.code.toString(8).padStart(3, '0'))
                    character.code > 0x7F -> appendUnicode(character)
                    else -> append(character)
                }
            }
        }
        append('"')
    }

    @JvmStatic
    public fun kotlin(value: String): String = buildString {
        append('"')
        value.requireValidUnicode()
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '$' -> append('\\').append('$')
                '\b' -> append("\\b")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> when {
                    character < ' ' || character == '\u007F' || character.code > 0x7F -> appendUnicode(character)
                    else -> append(character)
                }
            }
        }
        append('"')
    }

    private fun StringBuilder.appendUnicode(character: Char) {
        append("\\u").append(character.code.toString(16).uppercase().padStart(4, '0'))
    }
}
