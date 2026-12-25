package io.github.lordidra.displaymodeleditor.model

import org.bukkit.util.Transformation
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.sqrt

public const val DISPLAY_MODEL_SCHEMA_VERSION: Int = 1
public const val MAX_MODEL_DISPLAYS: Int = 4096
public const val MAX_MODEL_TEXT_CHARS: Int = 65_536
public const val TRANSFORMATION_MATRIX_EPSILON: Float = 0.0001f
public const val QUATERNION_NORM_EPSILON: Double = 0.0001

public data class Vector3Snapshot(val x: Float, val y: Float, val z: Float) {
    public fun toVector3f(): Vector3f = Vector3f(x, y, z)
}

public data class QuaternionSnapshot(val x: Float, val y: Float, val z: Float, val w: Float) {
    public fun toQuaternionf(): Quaternionf = Quaternionf(x, y, z, w)

    /** Unit norm; the first nonzero of x/y/z/w is positive and zero components are positive zero. */
    public fun normalizedCanonical(): QuaternionSnapshot {
        require(isFinite()) { "Rotation values must be finite" }
        val norm = norm()
        require(norm.isFinite() && norm > 0.0) { "Rotation quaternion must be nonzero" }
        var result = QuaternionSnapshot(
            (x.toDouble() / norm).toFloat(),
            (y.toDouble() / norm).toFloat(),
            (z.toDouble() / norm).toFloat(),
            (w.toDouble() / norm).toFloat()
        )
        if (result.firstSignComponent() < 0.0f) {
            result = QuaternionSnapshot(-result.x, -result.y, -result.z, -result.w)
        }
        return QuaternionSnapshot(
            result.x.canonicalZero(),
            result.y.canonicalZero(),
            result.z.canonicalZero(),
            result.w.canonicalZero()
        )
    }

    public fun isNormalizedCanonical(): Boolean {
        if (!isFinite() || abs(norm() - 1.0) > QUATERNION_NORM_EPSILON) return false
        if (!x.hasCanonicalZeroSign() || !y.hasCanonicalZeroSign() ||
            !z.hasCanonicalZeroSign() || !w.hasCanonicalZeroSign()
        ) return false
        return firstSignComponent() > 0.0f
    }

    private fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite() && w.isFinite()

    private fun norm(): Double = sqrt(
        x.toDouble() * x.toDouble() + y.toDouble() * y.toDouble() +
            z.toDouble() * z.toDouble() + w.toDouble() * w.toDouble()
    )

    private fun firstSignComponent(): Float = when {
        x != 0.0f -> x
        y != 0.0f -> y
        z != 0.0f -> z
        w != 0.0f -> w
        else -> 1.0f
    }

    private fun Float.canonicalZero(): Float = if (this == 0.0f) 0.0f else this
    private fun Float.hasCanonicalZeroSign(): Boolean = this != 0.0f || toRawBits() == 0
}

/** Matrix order is translation * leftRotation * scale * rightRotation. */
public data class TransformationSnapshot(
    val translation: Vector3Snapshot,
    val leftRotation: QuaternionSnapshot,
    val scale: Vector3Snapshot,
    val rightRotation: QuaternionSnapshot
) {
    /** Creates a Bukkit transformation without matrix decomposition. */
    public fun toTransformation(): Transformation = Transformation(
        translation.toVector3f(),
        leftRotation.toQuaternionf(),
        scale.toVector3f(),
        rightRotation.toQuaternionf()
    )

    public fun toMatrix(): Matrix4f = Matrix4f()
        .translate(translation.toVector3f())
        .rotate(leftRotation.toQuaternionf())
        .scale(scale.toVector3f())
        .rotate(rightRotation.toQuaternionf())

    /** Requires element-wise absolute/relative agreement within TRANSFORMATION_MATRIX_EPSILON. */
    public fun requireMatrixRoundTrip(expected: Matrix4f) {
        val actual = toMatrix()
        for (row in 0..3) {
            for (column in 0..3) {
                val expectedValue = expected.get(row, column)
                val actualValue = actual.get(row, column)
                require(expectedValue.isFinite() && actualValue.isFinite()) { "Non-finite transformation matrix" }
                val tolerance = TRANSFORMATION_MATRIX_EPSILON *
                    maxOf(1.0f, abs(expectedValue), abs(actualValue))
                require(abs(expectedValue - actualValue) <= tolerance) {
                    "Transformation does not round-trip at row $row, column $column"
                }
            }
        }
    }

    public companion object {
        /** Normalizes rotation norm/sign and rejects changes beyond the matrix round-trip tolerance. */
        @JvmStatic
        public fun fromTransformation(transformation: Transformation): TransformationSnapshot {
            val raw = TransformationSnapshot(
                translation = Vector3Snapshot(
                    transformation.translation.x,
                    transformation.translation.y,
                    transformation.translation.z
                ),
                leftRotation = QuaternionSnapshot(
                    transformation.leftRotation.x,
                    transformation.leftRotation.y,
                    transformation.leftRotation.z,
                    transformation.leftRotation.w
                ),
                scale = Vector3Snapshot(
                    transformation.scale.x,
                    transformation.scale.y,
                    transformation.scale.z
                ),
                rightRotation = QuaternionSnapshot(
                    transformation.rightRotation.x,
                    transformation.rightRotation.y,
                    transformation.rightRotation.z,
                    transformation.rightRotation.w
                )
            )
            val normalized = raw.copy(
                leftRotation = raw.leftRotation.normalizedCanonical(),
                rightRotation = raw.rightRotation.normalizedCanonical()
            )
            DisplayModelContract.validateTransformation(normalized)
            normalized.requireMatrixRoundTrip(raw.toMatrix())
            return normalized
        }
    }
}

public data class BrightnessSnapshot(val blockLight: Int, val skyLight: Int)

public enum class DisplayBillboard { FIXED, VERTICAL, HORIZONTAL, CENTER }
public enum class DisplayTextAlignment { LEFT, CENTER, RIGHT }
public enum class DisplayItemTransform {
    NONE,
    THIRDPERSON_LEFTHAND,
    THIRDPERSON_RIGHTHAND,
    FIRSTPERSON_LEFTHAND,
    FIRSTPERSON_RIGHTHAND,
    HEAD,
    GUI,
    GROUND,
    FIXED
}

public enum class DisplayKind { ITEM, BLOCK, TEXT }

public sealed interface DisplaySnapshot {
    public val kind: DisplayKind
    public val holderKey: String
    public val label: String?
    public val transformation: TransformationSnapshot
    public val billboard: DisplayBillboard

    /** Null restores server-default brightness. */
    public val brightness: BrightnessSnapshot?

    /** RGB 0xRRGGBB; null disables glow and clears the color override. */
    public val glowColor: Int?
}

public data class ItemDisplaySnapshot(
    override val holderKey: String,
    override val label: String?,
    override val transformation: TransformationSnapshot,
    override val billboard: DisplayBillboard,
    override val brightness: BrightnessSnapshot?,
    override val glowColor: Int?,
    val material: String,
    val itemDisplayTransform: DisplayItemTransform
) : DisplaySnapshot {
    override val kind: DisplayKind get() = DisplayKind.ITEM
}

public data class BlockDisplaySnapshot(
    override val holderKey: String,
    override val label: String?,
    override val transformation: TransformationSnapshot,
    override val billboard: DisplayBillboard,
    override val brightness: BrightnessSnapshot?,
    override val glowColor: Int?,
    val material: String
) : DisplaySnapshot {
    override val kind: DisplayKind get() = DisplayKind.BLOCK
}

public data class TextDisplaySnapshot(
    override val holderKey: String,
    override val label: String?,
    override val transformation: TransformationSnapshot,
    override val billboard: DisplayBillboard,
    override val brightness: BrightnessSnapshot?,
    override val glowColor: Int?,
    val text: String,
    val alignment: DisplayTextAlignment,

    /** RGB 0xRRGGBB, or null for the default text background. */
    val backgroundColor: Int?
) : DisplaySnapshot {
    override val kind: DisplayKind get() = DisplayKind.TEXT
}

/** Displays are ordered by [DisplayHolderNaming.KEY_ORDER], not holder-map iteration order. */
public data class DisplayModelSnapshot(
    val schemaVersion: Int,
    val name: String,
    val displays: List<DisplaySnapshot>
) {
    init {
        DisplayModelContract.validate(this)
    }
}
