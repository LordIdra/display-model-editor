package io.github.lordidra.displaymodeleditor.model

/** Custom labels are holder-map keys; the reserved display_ prefix denotes an unlabelled internal key. */
public object DisplayHolderNaming {
    public const val INTERNAL_PREFIX: String = "display_"
    public const val MAX_LABEL_CHARS: Int = 64
    private val FALLBACK = Regex("display_([1-9][0-9]*)")
    private val LEGACY_UUID = Regex("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")

    public val KEY_ORDER: Comparator<String> = Comparator { first, second ->
        val firstFallback = fallbackNumber(first)
        val secondFallback = fallbackNumber(second)
        when {
            firstFallback != null && secondFallback != null ->
                compareValues(firstFallback, secondFallback).takeIf { it != 0 } ?: first.compareTo(second)
            firstFallback != null -> 1
            secondFallback != null -> -1
            else -> first.compareTo(second)
        }
    }

    public fun isInternalKey(key: String): Boolean = key.startsWith(INTERNAL_PREFIX)

    public fun isLegacyUnlabelledKey(key: String): Boolean = isInternalKey(key) || LEGACY_UUID.matches(key)

    public fun fallbackNumber(key: String): Int? {
        if (!isInternalKey(key)) return null
        val match = FALLBACK.matchEntire(key) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    public fun isValidLabel(label: String): Boolean =
        label.isNotEmpty() && label.length <= MAX_LABEL_CHARS && label == label.trim() &&
            label.hasValidUnicode() && label.none { it.isISOControl() } &&
            !isLegacyUnlabelledKey(label)

    public fun requireValidLabel(label: String) {
        require(isValidLabel(label)) {
            "Labels must be trimmed, non-blank, at most 64 characters, contain no controls, and not be reserved or legacy keys"
        }
    }

    /** Returns the smallest available positive display_N key without changing any existing key. */
    public fun nextFallbackKey(existingKeys: Collection<String>): String {
        val used = existingKeys.toSet()
        var candidate = 1
        while (candidate > 0 && "$INTERNAL_PREFIX$candidate" in used) candidate++
        check(candidate > 0) { "No display fallback keys remain" }
        return "$INTERNAL_PREFIX$candidate"
    }

    /**
     * Preserves custom and valid display_N keys. Legacy display_* and UUID keys are sorted lexically and
     * assigned the smallest unused display_N keys, making capture deterministic and repeated capture idempotent.
     */
    public fun canonicalKeys(keys: Collection<String>): Map<String, String> {
        require(keys.size == keys.toSet().size) { "Duplicate holder keys" }
        keys.filterNot(::isLegacyUnlabelledKey).forEach(::requireValidLabel)
        val result = mutableMapOf<String, String>()
        val used = mutableSetOf<String>()
        keys.filterNot(::isLegacyUnlabelledKey).forEach { key ->
            result[key] = key
            used += key
        }
        keys.mapNotNull { key -> fallbackNumber(key)?.let { key to it } }
            .sortedBy { it.second }
            .forEach { (key, _) ->
                result[key] = key
                used += key
            }
        keys.filter { isLegacyUnlabelledKey(it) && fallbackNumber(it) == null }
            .sorted()
            .forEach { key ->
                val replacement = nextFallbackKey(used)
                result[key] = replacement
                used += replacement
            }
        return result
    }
}
