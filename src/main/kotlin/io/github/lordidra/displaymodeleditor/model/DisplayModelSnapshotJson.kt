package io.github.lordidra.displaymodeleditor.model

import java.nio.charset.StandardCharsets

/** Compact, deterministic JSON; decoders reject unknown or duplicate fields and normalize legacy unlabelled keys. */
public object DisplayModelSnapshotJson {
    public const val MAX_JSON_BYTES: Int = 262_144

    public fun encode(snapshot: DisplayModelSnapshot): String {
        DisplayModelContract.validate(snapshot)
        val json = buildString {
            append("{\"schemaVersion\":").append(snapshot.schemaVersion)
            append(",\"name\":").appendJsonString(snapshot.name)
            append(",\"displays\":[")
            snapshot.displays.forEachIndexed { index, display ->
                if (index > 0) append(',')
                appendDisplay(display)
                checkJsonSize()
            }
            append("]}")
            checkJsonSize()
        }
        require(json.toByteArray(StandardCharsets.UTF_8).size <= MAX_JSON_BYTES) { "Snapshot JSON is too large" }
        return json
    }

    public fun decode(json: String): DisplayModelSnapshot {
        require(json.length <= MAX_JSON_BYTES) { "Snapshot JSON is too large" }
        require(json.toByteArray(StandardCharsets.UTF_8).size <= MAX_JSON_BYTES) { "Snapshot JSON is too large" }
        val root = JsonParser(json).parse().asObject("root")
        root.requireFields("schemaVersion", "name", "displays")
        val displays = root.getValue("displays").asArray("displays").mapIndexed { index, value ->
            decodeDisplay(value.asObject("displays[$index]"), index)
        }.let(::normalizeDisplays)
        return DisplayModelSnapshot(
            schemaVersion = root.getValue("schemaVersion").asInt("schemaVersion"),
            name = root.getValue("name").asString("name"),
            displays = displays
        )
    }

    private fun StringBuilder.appendDisplay(display: DisplaySnapshot) {
        append("{\"type\":").appendJsonString(display.kind.name)
        append(",\"holderKey\":").appendJsonString(display.holderKey)
        append(",\"label\":").appendNullableJsonString(display.label)
        append(",\"transformation\":").appendTransformation(display.transformation)
        append(",\"billboard\":").appendJsonString(display.billboard.name)
        append(",\"brightness\":")
        display.brightness?.let {
            append("{\"blockLight\":").append(it.blockLight)
            append(",\"skyLight\":").append(it.skyLight).append('}')
        } ?: append("null")
        append(",\"glowColor\":").append(display.glowColor?.toString() ?: "null")
        when (display) {
            is ItemDisplaySnapshot -> {
                append(",\"material\":").appendJsonString(display.material)
                append(",\"itemDisplayTransform\":").appendJsonString(display.itemDisplayTransform.name)
            }
            is BlockDisplaySnapshot -> append(",\"material\":").appendJsonString(display.material)
            is TextDisplaySnapshot -> {
                append(",\"text\":").appendJsonString(display.text)
                append(",\"alignment\":").appendJsonString(display.alignment.name)
                append(",\"backgroundColor\":").append(display.backgroundColor?.toString() ?: "null")
            }
        }
        append('}')
    }

    private fun StringBuilder.appendTransformation(transformation: TransformationSnapshot) {
        append("{\"translation\":").appendVector(transformation.translation)
        append(",\"leftRotation\":").appendQuaternion(transformation.leftRotation)
        append(",\"scale\":").appendVector(transformation.scale)
        append(",\"rightRotation\":").appendQuaternion(transformation.rightRotation)
        append('}')
    }

    private fun StringBuilder.appendVector(vector: Vector3Snapshot) {
        append("{\"x\":").append(vector.x.toString())
        append(",\"y\":").append(vector.y.toString())
        append(",\"z\":").append(vector.z.toString()).append('}')
    }

    private fun StringBuilder.appendQuaternion(quaternion: QuaternionSnapshot) {
        append("{\"x\":").append(quaternion.x.toString())
        append(",\"y\":").append(quaternion.y.toString())
        append(",\"z\":").append(quaternion.z.toString())
        append(",\"w\":").append(quaternion.w.toString()).append('}')
    }

    private fun StringBuilder.appendNullableJsonString(value: String?) {
        if (value == null) append("null") else appendJsonString(value)
    }

    private fun StringBuilder.appendJsonString(value: String) {
        value.requireValidUnicode()
        append('"')
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (character < ' ') {
                    append("\\u").append(character.code.toString(16).padStart(4, '0'))
                } else {
                    append(character)
                }
            }
            checkJsonSize()
        }
        append('"')
        checkJsonSize()
    }

    private fun StringBuilder.checkJsonSize() {
        require(length <= MAX_JSON_BYTES) { "Snapshot JSON is too large" }
    }

    private fun decodeDisplay(input: Map<String, Any?>, index: Int): DisplaySnapshot {
        val obj = input.withLegacyLabel(index)
        val path = "displays[$index]"
        val type = obj.getValue("type").asString("$path.type")
        val common = setOf("type", "holderKey", "label", "transformation", "billboard", "brightness", "glowColor")
        when (type) {
            DisplayKind.ITEM.name -> {
                obj.requireFields(*(common + setOf("material", "itemDisplayTransform")).toTypedArray())
                val value = obj.common(path)
                return ItemDisplaySnapshot(
                    holderKey = value.holderKey,
                    label = value.label,
                    transformation = value.transformation,
                    billboard = value.billboard,
                    brightness = value.brightness,
                    glowColor = value.glowColor,
                    material = obj.getValue("material").asString("$path.material"),
                    itemDisplayTransform = obj.getValue("itemDisplayTransform")
                        .asEnum<DisplayItemTransform>("$path.itemDisplayTransform")
                )
            }
            DisplayKind.BLOCK.name -> {
                obj.requireFields(*(common + "material").toTypedArray())
                val value = obj.common(path)
                return BlockDisplaySnapshot(
                    holderKey = value.holderKey,
                    label = value.label,
                    transformation = value.transformation,
                    billboard = value.billboard,
                    brightness = value.brightness,
                    glowColor = value.glowColor,
                    material = obj.getValue("material").asString("$path.material")
                )
            }
            DisplayKind.TEXT.name -> {
                obj.requireFields(*(common + setOf("text", "alignment", "backgroundColor")).toTypedArray())
                val value = obj.common(path)
                return TextDisplaySnapshot(
                    holderKey = value.holderKey,
                    label = value.label,
                    transformation = value.transformation,
                    billboard = value.billboard,
                    brightness = value.brightness,
                    glowColor = value.glowColor,
                    text = obj.getValue("text").asString("$path.text"),
                    alignment = obj.getValue("alignment").asEnum<DisplayTextAlignment>("$path.alignment"),
                    backgroundColor = obj.getValue("backgroundColor")?.asInt("$path.backgroundColor")
                )
            }
            else -> throw IllegalArgumentException("Unknown display type at $path.type")
        }
    }

    private fun normalizeDisplays(displays: List<DisplaySnapshot>): List<DisplaySnapshot> {
        val canonicalKeys = DisplayHolderNaming.canonicalKeys(displays.map { it.holderKey })
        val normalized = displays.map { display ->
            val holderKey = canonicalKeys.getValue(display.holderKey)
            val unlabelled = display.label == null ||
                (display.label == display.holderKey && DisplayHolderNaming.isLegacyUnlabelledKey(display.holderKey))
            if (!unlabelled) {
                display
            } else {
                require(DisplayHolderNaming.fallbackNumber(holderKey) != null) {
                    "Unlabelled displays must have a canonical display_N key"
                }
                display.withIdentity(holderKey, null)
            }
        }
        return normalized.sortedWith(
            Comparator { first, second -> DisplayHolderNaming.KEY_ORDER.compare(first.holderKey, second.holderKey) }
        )
    }

    private fun DisplaySnapshot.withIdentity(holderKey: String, label: String?): DisplaySnapshot = when (this) {
        is ItemDisplaySnapshot -> copy(holderKey = holderKey, label = label)
        is BlockDisplaySnapshot -> copy(holderKey = holderKey, label = label)
        is TextDisplaySnapshot -> copy(holderKey = holderKey, label = label)
    }

    private fun Map<String, Any?>.withLegacyLabel(index: Int): Map<String, Any?> {
        if (containsKey("label")) return this
        val holderKey = getValue("holderKey").asString("displays[$index].holderKey")
        require(DisplayHolderNaming.isLegacyUnlabelledKey(holderKey)) {
            "Missing label at displays[$index].label"
        }
        return this + ("label" to null)
    }

    private fun Map<String, Any?>.common(path: String): CommonDisplay {
        val transformation = getValue("transformation").asObject("$path.transformation")
        transformation.requireFields("translation", "leftRotation", "scale", "rightRotation")
        return CommonDisplay(
            holderKey = getValue("holderKey").asString("$path.holderKey"),
            label = getValue("label")?.asString("$path.label"),
            transformation = TransformationSnapshot(
                translation = transformation.getValue("translation").asVector("$path.transformation.translation"),
                leftRotation = transformation.getValue("leftRotation")
                    .asQuaternion("$path.transformation.leftRotation"),
                scale = transformation.getValue("scale").asVector("$path.transformation.scale"),
                rightRotation = transformation.getValue("rightRotation")
                    .asQuaternion("$path.transformation.rightRotation")
            ),
            billboard = getValue("billboard").asEnum<DisplayBillboard>("$path.billboard"),
            brightness = getValue("brightness")?.let {
                val brightness = it.asObject("$path.brightness")
                brightness.requireFields("blockLight", "skyLight")
                BrightnessSnapshot(
                    blockLight = brightness.getValue("blockLight").asInt("$path.brightness.blockLight"),
                    skyLight = brightness.getValue("skyLight").asInt("$path.brightness.skyLight")
                )
            },
            glowColor = getValue("glowColor")?.asInt("$path.glowColor")
        )
    }

    private fun Any?.asVector(path: String): Vector3Snapshot {
        val obj = asObject(path)
        obj.requireFields("x", "y", "z")
        return Vector3Snapshot(
            obj.getValue("x").asFloat("$path.x"),
            obj.getValue("y").asFloat("$path.y"),
            obj.getValue("z").asFloat("$path.z")
        )
    }

    private fun Any?.asQuaternion(path: String): QuaternionSnapshot {
        val obj = asObject(path)
        obj.requireFields("x", "y", "z", "w")
        return QuaternionSnapshot(
            obj.getValue("x").asFloat("$path.x"),
            obj.getValue("y").asFloat("$path.y"),
            obj.getValue("z").asFloat("$path.z"),
            obj.getValue("w").asFloat("$path.w")
        )
    }

    private fun Any?.asObject(path: String): Map<String, Any?> {
        val obj = this as? Map<*, *> ?: throw IllegalArgumentException("Expected object at $path")
        @Suppress("UNCHECKED_CAST")
        return obj as Map<String, Any?>
    }

    private fun Any?.asArray(path: String): List<Any?> =
        this as? List<*> ?: throw IllegalArgumentException("Expected array at $path")

    private fun Any?.asString(path: String): String =
        this as? String ?: throw IllegalArgumentException("Expected string at $path")

    private fun Any?.asInt(path: String): Int {
        val number = this as? JsonNumber ?: throw IllegalArgumentException("Expected integer at $path")
        return number.raw.toIntOrNull() ?: throw IllegalArgumentException("Expected integer at $path")
    }

    private fun Any?.asFloat(path: String): Float {
        val number = this as? JsonNumber ?: throw IllegalArgumentException("Expected number at $path")
        val value = number.raw.toFloatOrNull() ?: throw IllegalArgumentException("Expected number at $path")
        require(value.isFinite()) { "Non-finite number at $path" }
        return value
    }

    private inline fun <reified T : Enum<T>> Any?.asEnum(path: String): T {
        val name = asString(path)
        return enumValues<T>().firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("Unknown enum $name at $path")
    }

    private fun Map<String, Any?>.requireFields(vararg fields: String) {
        require(keys == fields.toSet()) { "Expected exactly these fields: ${fields.toSet()}" }
    }

    private data class CommonDisplay(
        val holderKey: String,
        val label: String?,
        val transformation: TransformationSnapshot,
        val billboard: DisplayBillboard,
        val brightness: BrightnessSnapshot?,
        val glowColor: Int?
    )

    private data class JsonNumber(val raw: String)

    private class JsonParser(private val input: String) {
        private var offset: Int = 0

        fun parse(): Any? {
            val result = readValue(0)
            skipWhitespace()
            require(offset == input.length) { "Trailing JSON content at character $offset" }
            return result
        }

        private fun readValue(depth: Int): Any? {
            require(depth <= 32) { "JSON nesting is too deep" }
            skipWhitespace()
            require(offset < input.length) { "Expected JSON value at character $offset" }
            return when (input[offset]) {
                '{' -> readObject(depth + 1)
                '[' -> readArray(depth + 1)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> readNumber()
            }
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            offset++
            skipWhitespace()
            val result = linkedMapOf<String, Any?>()
            if (consume('}')) return result
            while (true) {
                skipWhitespace()
                require(offset < input.length && input[offset] == '"') { "Expected object key at $offset" }
                val key = readString()
                require(key !in result) { "Duplicate JSON key $key" }
                skipWhitespace()
                require(consume(':')) { "Expected ':' at $offset" }
                result[key] = readValue(depth)
                skipWhitespace()
                if (consume('}')) return result
                require(consume(',')) { "Expected ',' at $offset" }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            offset++
            skipWhitespace()
            val result = mutableListOf<Any?>()
            if (consume(']')) return result
            while (true) {
                result += readValue(depth)
                skipWhitespace()
                if (consume(']')) return result
                require(consume(',')) { "Expected ',' at $offset" }
            }
        }

        private fun readString(): String {
            require(consume('"')) { "Expected string at $offset" }
            val result = StringBuilder()
            while (offset < input.length) {
                val character = input[offset++]
                when {
                    character == '"' -> {
                        val value = result.toString()
                        value.requireValidUnicode()
                        return value
                    }
                    character == '\\' -> {
                        require(offset < input.length) { "Unterminated JSON escape" }
                        when (val escaped = input[offset++]) {
                            '"', '\\', '/' -> result.append(escaped)
                            'b' -> result.append('\b')
                            'f' -> result.append('\u000C')
                            'n' -> result.append('\n')
                            'r' -> result.append('\r')
                            't' -> result.append('\t')
                            'u' -> {
                                require(offset + 4 <= input.length) { "Incomplete Unicode escape" }
                                val hex = input.substring(offset, offset + 4)
                                require(hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                                    "Invalid Unicode escape"
                                }
                                val code = hex.toInt(16)
                                result.append(code.toChar())
                                offset += 4
                            }
                            else -> throw IllegalArgumentException("Invalid JSON escape \\$escaped")
                        }
                    }
                    character < ' ' -> throw IllegalArgumentException("Unescaped control in JSON string")
                    else -> result.append(character)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun readNumber(): JsonNumber {
            val start = offset
            consume('-')
            if (consume('0')) {
                require(offset >= input.length || input[offset] !in '0'..'9') { "Leading zero in JSON number" }
            } else {
                requireDigits()
            }
            if (consume('.')) requireDigits()
            if (offset < input.length && (input[offset] == 'e' || input[offset] == 'E')) {
                offset++
                if (offset < input.length && (input[offset] == '+' || input[offset] == '-')) offset++
                requireDigits()
            }
            require(offset > start) { "Expected JSON value at $start" }
            return JsonNumber(input.substring(start, offset))
        }

        private fun requireDigits() {
            val start = offset
            while (offset < input.length && input[offset] in '0'..'9') offset++
            require(offset > start) { "Expected digit at $offset" }
        }

        private fun <T> readLiteral(literal: String, value: T): T {
            require(input.startsWith(literal, offset)) { "Invalid JSON literal at $offset" }
            offset += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (offset < input.length && input[offset] in " \t\r\n") offset++
        }

        private fun consume(character: Char): Boolean {
            if (offset >= input.length || input[offset] != character) return false
            offset++
            return true
        }
    }
}
