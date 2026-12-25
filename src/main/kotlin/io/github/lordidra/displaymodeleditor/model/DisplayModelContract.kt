package io.github.lordidra.displaymodeleditor.model

public object DisplayModelContract {
    private val MATERIAL = Regex("[A-Z][A-Z0-9_]{0,127}")

    /** Throws IllegalArgumentException unless the complete snapshot obeys schema version 1. */
    public fun validate(snapshot: DisplayModelSnapshot) {
        require(snapshot.schemaVersion == DISPLAY_MODEL_SCHEMA_VERSION) {
            "Unsupported display model schema ${snapshot.schemaVersion}"
        }
        DisplayModelNames.requireValid(snapshot.name)
        require(snapshot.displays.size <= MAX_MODEL_DISPLAYS) { "Too many displays" }
        require(snapshot.displays.map { it.holderKey }.toSet().size == snapshot.displays.size) {
            "Duplicate holder keys or labels"
        }
        snapshot.displays.zipWithNext().forEach { (first, second) ->
            require(DisplayHolderNaming.KEY_ORDER.compare(first.holderKey, second.holderKey) < 0) {
                "Displays are not in canonical holder-key order"
            }
        }
        snapshot.displays.forEach(::validateDisplay)
    }

    private fun validateDisplay(display: DisplaySnapshot) {
        if (display.label == null) {
            require(DisplayHolderNaming.fallbackNumber(display.holderKey) != null) {
                "Unlabelled displays must have a canonical display_N key"
            }
        } else {
            val label = requireNotNull(display.label)
            DisplayHolderNaming.requireValidLabel(label)
            require(display.holderKey == label) { "A custom label must equal its holder key" }
        }
        validateTransformation(display.transformation)
        display.brightness?.let {
            require(it.blockLight in 0..15 && it.skyLight in 0..15) { "Brightness must be in 0..15" }
        }
        display.glowColor?.let(::validateColor)
        when (display) {
            is ItemDisplaySnapshot -> require(MATERIAL.matches(display.material)) { "Invalid item material" }
            is BlockDisplaySnapshot -> require(MATERIAL.matches(display.material)) { "Invalid block material" }
            is TextDisplaySnapshot -> {
                require(display.text.length <= MAX_MODEL_TEXT_CHARS) { "Text is too long" }
                display.text.requireValidUnicode()
                display.backgroundColor?.let(::validateColor)
            }
        }
    }

    public fun validateTransformation(transformation: TransformationSnapshot) {
        validateVector(transformation.translation)
        validateVector(transformation.scale)
        require(
            transformation.scale.x != 0.0f && transformation.scale.y != 0.0f && transformation.scale.z != 0.0f
        ) { "Scale components must be nonzero" }
        validateQuaternion(transformation.leftRotation)
        validateQuaternion(transformation.rightRotation)
    }

    private fun validateVector(vector: Vector3Snapshot) {
        require(vector.x.isFinite() && vector.y.isFinite() && vector.z.isFinite()) {
            "Transformation values must be finite"
        }
    }

    private fun validateQuaternion(quaternion: QuaternionSnapshot) {
        require(quaternion.isNormalizedCanonical()) { "Rotation quaternion must be normalized and sign-canonical" }
    }

    private fun validateColor(color: Int) {
        require(color in 0..0xFFFFFF) { "Colors must be RGB 0xRRGGBB" }
    }
}
