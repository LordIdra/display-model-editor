package io.github.lordidra.displaymodeleditor

import org.bukkit.Axis
import org.bukkit.Location
import org.bukkit.World
import org.joml.Matrix4f
import org.joml.Vector3f

object GridMath {

    /** A world origin and basis captured by value for one drag. */
    class GridFrame internal constructor(
        val world: World,
        origin: Vector3f,
        xAxis: Vector3f,
        yAxis: Vector3f,
        zAxis: Vector3f,
        orthonormal: Boolean = true
    ) {
        private val originValue = Vector3f(origin)
        private val xValue: Vector3f
        private val yValue: Vector3f
        private val zValue: Vector3f
        private val inverseBasis: Matrix4f?

        init {
            require(originValue.isFinite()) { "Grid origin must be finite" }
            xValue = if (orthonormal) normalized(Vector3f(xAxis)) else Vector3f(xAxis)
            yValue = if (orthonormal) normalized(Vector3f(yAxis)) else Vector3f(yAxis)
            zValue = if (orthonormal) normalized(Vector3f(zAxis)) else Vector3f(zAxis)
            require(xValue.isFinite() && yValue.isFinite() && zValue.isFinite()) {
                "Grid basis axes must be finite"
            }
            require(xValue.lengthSquared() > AXIS_EPSILON &&
                yValue.lengthSquared() > AXIS_EPSILON &&
                zValue.lengthSquared() > AXIS_EPSILON
            ) { "Grid basis axes must be non-zero" }
            if (orthonormal) {
                require(absDot(xValue, yValue) < BASIS_EPSILON &&
                    absDot(xValue, zValue) < BASIS_EPSILON &&
                    absDot(yValue, zValue) < BASIS_EPSILON
                ) { "Grid basis must be orthonormal" }
                inverseBasis = null
            } else {
                inverseBasis = invertedBasis(xValue, yValue, zValue)
            }
        }

        val origin: Vector3f get() = Vector3f(originValue)
        val xAxis: Vector3f get() = Vector3f(xValue)
        val yAxis: Vector3f get() = Vector3f(yValue)
        val zAxis: Vector3f get() = Vector3f(zValue)

        fun originLocation(): Location = Location(
            world,
            originValue.x.toDouble(),
            originValue.y.toDouble(),
            originValue.z.toDouble()
        )

        fun axis(axis: Axis): Vector3f = when (axis) {
            Axis.X -> xAxis
            Axis.Y -> yAxis
            Axis.Z -> zAxis
        }

        fun worldToGrid(worldPoint: Vector3f): Vector3f {
            val offset = Vector3f(worldPoint).sub(originValue)
            val inverse = inverseBasis
            return if (inverse == null) {
                Vector3f(offset.dot(xValue), offset.dot(yValue), offset.dot(zValue))
            } else {
                Vector3f(offset).mulDirection(inverse)
            }
        }

        fun gridToWorld(gridPoint: Vector3f): Vector3f = Vector3f(originValue)
            .add(Vector3f(xValue).mul(gridPoint.x))
            .add(Vector3f(yValue).mul(gridPoint.y))
            .add(Vector3f(zValue).mul(gridPoint.z))
    }

    /** Global grids use the world's numeric origin and identity axes. */
    @JvmStatic
    fun globalFrame(world: World): GridFrame = GridFrame(
        world,
        Vector3f(),
        Vector3f(1.0f, 0.0f, 0.0f),
        Vector3f(0.0f, 1.0f, 0.0f),
        Vector3f(0.0f, 0.0f, 1.0f)
    )

    /** Captures the origin and an orthonormalized copy of the supplied drag-start basis. */
    @JvmStatic
    fun localFrame(origin: Location, basis: Matrix4f): GridFrame {
        val world = requireNotNull(origin.world) { "Grid origin must have a world" }
        val x = normalized(Vector3f(1.0f, 0.0f, 0.0f).mulDirection(basis))
        val y = Vector3f(0.0f, 1.0f, 0.0f).mulDirection(basis)
        y.add(Vector3f(x).mul(-y.dot(x)))
        normalized(y)
        val z = Vector3f(0.0f, 0.0f, 1.0f).mulDirection(basis)
        val zx = z.dot(x)
        val zy = z.dot(y)
        z.add(Vector3f(x).mul(-zx)).add(Vector3f(y).mul(-zy))
        normalized(z)
        return GridFrame(
            world,
            Vector3f(origin.x.toFloat(), origin.y.toFloat(), origin.z.toFloat()),
            x,
            y,
            z
        )
    }

    /** Captures non-orthogonal matrix columns without changing their directions or scale. */
    @JvmStatic
    fun rawLocalFrame(origin: Location, basis: Matrix4f): GridFrame {
        val world = requireNotNull(origin.world) { "Grid origin must have a world" }
        return GridFrame(
            world,
            Vector3f(origin.x.toFloat(), origin.y.toFloat(), origin.z.toFloat()),
            Vector3f(1.0f, 0.0f, 0.0f).mulDirection(basis),
            Vector3f(0.0f, 1.0f, 0.0f).mulDirection(basis),
            Vector3f(0.0f, 0.0f, 1.0f).mulDirection(basis),
            orthonormal = false
        )
    }

    @JvmStatic
    fun snapScalar(value: Float, size: Float): Float {
        require(value.isFinite()) { "Grid value must be finite" }
        require(size.isFinite() && size > 0.0f) { "Grid size must be positive and finite" }
        return TransformMath.snapScalar(value, size)
    }

    /** Snaps one frame-space component of a world point and returns a world point. */
    @JvmStatic
    fun snapAxis(frame: GridFrame, worldPoint: Vector3f, axis: Axis, size: Float): Vector3f =
        snapTranslation(frame, worldPoint, size, axis)

    /** Snaps all translation coordinates, or only [axis] when supplied; input and output are world-space. */
    @JvmStatic
    fun snapTranslation(
        frame: GridFrame,
        worldPoint: Vector3f,
        size: Float,
        axis: Axis? = null
    ): Vector3f {
        require(worldPoint.isFinite()) { "Grid point must be finite" }
        val gridPoint = frame.worldToGrid(worldPoint)
        when (axis) {
            null -> {
                gridPoint.x = snapScalar(gridPoint.x, size)
                gridPoint.y = snapScalar(gridPoint.y, size)
                gridPoint.z = snapScalar(gridPoint.z, size)
            }
            Axis.X -> gridPoint.x = snapScalar(gridPoint.x, size)
            Axis.Y -> gridPoint.y = snapScalar(gridPoint.y, size)
            Axis.Z -> gridPoint.z = snapScalar(gridPoint.z, size)
        }
        return frame.gridToWorld(gridPoint)
    }

    /** Snaps valid nonzero scales to a nonzero same-sign grid value; invalid input is returned unchanged. */
    @JvmStatic
    fun snapScale(component: Float, size: Float): Float {
        return TransformMath.snapScale(component, size)
    }

    private fun invertedBasis(x: Vector3f, y: Vector3f, z: Vector3f): Matrix4f {
        val basis = Matrix4f()
            .set(0, 0, x.x).set(0, 1, x.y).set(0, 2, x.z)
            .set(1, 0, y.x).set(1, 1, y.y).set(1, 2, y.z)
            .set(2, 0, z.x).set(2, 1, z.y).set(2, 2, z.z)
        val inverse = basis.invert()
        for (column in 0..3) {
            for (row in 0..3) {
                require(inverse.get(column, row).isFinite()) { "Grid basis must be invertible" }
            }
        }
        return inverse
    }

    private fun normalized(vector: Vector3f): Vector3f {
        require(vector.isFinite() && vector.lengthSquared() > AXIS_EPSILON) {
            "Grid basis axes must be finite and non-zero"
        }
        return vector.normalize()
    }

    private fun absDot(first: Vector3f, second: Vector3f): Float = kotlin.math.abs(first.dot(second))

    private const val BASIS_EPSILON = 0.0001f
    private const val AXIS_EPSILON = 0.0000001f
}
