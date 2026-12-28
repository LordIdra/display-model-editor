package io.github.lordidra.displaymodeleditor.model

import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.Locale

/** Shared, unqualified source fragments for Java and Kotlin display builders. */
internal object DisplaySourceSupport {
    fun originAssignment(language: DisplayModelSourceLanguage): String = when (language) {
        DisplayModelSourceLanguage.JAVA -> "Location origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0);\n"
        DisplayModelSourceLanguage.KOTLIN -> "val origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0)\n"
    }

    /** Bakes FIXED item scale and Rebar’s block pivot adjustment into generated transformations. */
    fun transformation(display: DisplaySnapshot, language: DisplayModelSourceLanguage): String {
        val scaleMultiplier = if (display is ItemDisplaySnapshot &&
            display.itemDisplayTransform == DisplayItemTransform.FIXED
        ) 0.5f else 1.0f
        return transformation(
            display.transformation,
            language,
            scaleMultiplier,
            blockPivotCompensation = display is BlockDisplaySnapshot
        )
    }

    fun transformation(
        transformation: TransformationSnapshot,
        language: DisplayModelSourceLanguage,
        scaleMultiplier: Float = 1.0f,
        blockPivotCompensation: Boolean = false
    ): String {
        val java = language == DisplayModelSourceLanguage.JAVA
        val operations = mutableListOf<String>()
        if (!isZero(transformation.translation)) {
            operations += ".translate(${vector(transformation.translation, java)})"
        }
        val left = euler(transformation.leftRotation)
        if (!isZero(left)) operations += ".rotate(${vector(left, java)})"
        val scale = transformation.scale.let {
            Vector3Snapshot(it.x * scaleMultiplier, it.y * scaleMultiplier, it.z * scaleMultiplier)
        }
        if (!isOne(scale)) {
            operations += ".scale(${vector(scale, java)})"
        }
        val right = euler(transformation.rightRotation)
        if (!isZero(right)) operations += ".rotate(${vector(right, java)})"
        if (blockPivotCompensation) {
            operations += ".translate(${vector(Vector3Snapshot(0.5f, 0.5f, 0.5f), java)})"
        }
        if (operations.isEmpty()) return ""

        return buildString {
            append("TransformBuilder()\n")
            append("    .lookAlong(facing)\n")
            operations.forEach { operation ->
                append("    ").append(operation).append('\n')
            }
        }
    }

    fun vector(value: Vector3Snapshot, java: Boolean): String = buildString {
        if (java) append("new ")
        append("Vector3f(")
        append(float(value.x)).append(", ").append(float(value.y)).append(", ").append(float(value.z))
        append(')')
    }

    fun vector(value: Vector3f, java: Boolean): String = buildString {
        if (java) append("new ")
        append("Vector3f(")
        append(float(value.x)).append(", ").append(float(value.y)).append(", ").append(float(value.z))
        append(')')
    }

    fun quaternion(value: QuaternionSnapshot, java: Boolean): String = buildString {
        if (java) append("new ")
        append("Quaternionf(")
        append(float(value.x)).append(", ").append(float(value.y)).append(", ")
        append(float(value.z)).append(", ").append(float(value.w))
        append(')')
    }

    fun color(value: Int?): String = value?.let { "Color.fromRGB($it)" } ?: "null"

    fun material(value: String): String = "Material.$value"

    fun brightness(value: BrightnessSnapshot): String =
        "Display.Brightness(${value.blockLight}, ${value.skyLight})"

    fun float(value: Float): String {
        if (!value.isFinite()) return value.toString() + "f"
        val formatted = String.format(Locale.ROOT, "%.5f", value)
        val trimmed = formatted.trimEnd('0').trimEnd('.')
        return (if (trimmed == "-0") "0" else trimmed) + "f"
    }

    fun indentChain(source: String): String = source.lineSequence().joinToString("\n") { line ->
        if (line.startsWith(".")) "    $line" else line
    }

    private fun euler(value: QuaternionSnapshot): Vector3f =
        Quaternionf(value.x, value.y, value.z, value.w).getEulerAnglesXYZ(Vector3f())

    private fun isZero(value: Vector3Snapshot): Boolean =
        float(value.x) == "0f" && float(value.y) == "0f" && float(value.z) == "0f"

    private fun isZero(value: Vector3f): Boolean =
        float(value.x) == "0f" && float(value.y) == "0f" && float(value.z) == "0f"

    private fun isOne(value: Vector3Snapshot): Boolean =
        float(value.x) == "1f" && float(value.y) == "1f" && float(value.z) == "1f"
}
