package io.github.lordidra.displaymodeleditor.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayModelSourceRendererTest {
    private val identityTransformation = TransformationSnapshot(
        Vector3Snapshot(0.0f, 0.0f, 0.0f),
        QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f),
        Vector3Snapshot(1.0f, 1.0f, 1.0f),
        QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f)
    )

    @Test
    fun `java uses unqualified builders and transform builder`() {
        val source = JavaDisplayModelSourceRenderer().render(snapshot(item()), 1).substringAfter('\n')
        assertTrue(source.contains("ItemDisplayBuilder"))
        assertTrue(source.contains("TransformBuilder"))
        assertTrue(source.contains("Material.BLUE_CONCRETE"))
        assertTrue(source.contains("new Vector3f"))
        assertFalse(source.contains(".itemDisplayTransform("))
        assertTrue(source.contains("    .transformation(\n        TransformBuilder()\n            .lookAlong(facing)\n            .translate"))
        assertTrue(source.contains("addEntity("))
        assertFalse(source.contains("holder.addEntity"))
        assertTrue(source.startsWith("Location origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0);"))
        assertFalse(source.contains("tryRemoveAllEntities"))
        assertFalse(source.contains("heldEntities.clear"))
        assertTrue(source.contains("Location origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0);"))
        assertTrue(source.contains("Vector3f(1f, 2f, 3f)"))
        assertFalse(source.contains("org.bukkit"))
        assertFalse(source.contains(".setItemStack"))
        assertFalse(source.contains(".persistent(true)"))
        assertFalse(source.contains("display_1 ="))
        assertFalse(source.contains("buildFor"))
    }

    @Test
    fun `kotlin uses unqualified builders and transform builder`() {
        val source = KotlinDisplayModelSourceRenderer().render(snapshot(item()), 1).substringAfter('\n')
        assertTrue(source.contains("ItemDisplayBuilder"))
        assertTrue(source.contains("TransformBuilder"))
        assertTrue(source.contains("Material.BLUE_CONCRETE"))
        assertTrue(source.contains("Vector3f"))
        assertFalse(source.contains(".itemDisplayTransform("))
        assertFalse(source.contains("holder.addEntity"))
        assertTrue(source.startsWith("val origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0)"))
        assertFalse(source.contains("tryRemoveAllEntities"))
        assertFalse(source.contains("heldEntities.clear"))
        assertTrue(source.contains("val origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0)"))
        assertTrue(source.contains("Vector3f(1f, 2f, 3f)"))
        assertFalse(source.contains("org.bukkit"))
        assertFalse(source.contains(".setItemStack"))
        assertFalse(source.contains(".persistent(true)"))
        assertFalse(source.contains("display_1 ="))
        assertFalse(source.contains("buildFor"))
    }

    @Test
    fun `none item transform uses the spawned default`() {
        val item = item().copy(itemDisplayTransform = DisplayItemTransform.NONE)
        val source = JavaDisplayModelSourceRenderer().render(
            DisplayModelSnapshot(1, "bob", listOf(item)),
            1
        ).substringAfter('\n')
        assertFalse(source.contains(".itemDisplayTransform("))
    }

    @Test
    fun `nondefault item transform is preserved`() {
        val item = item().copy(itemDisplayTransform = DisplayItemTransform.GUI)
        val source = JavaDisplayModelSourceRenderer().render(
            DisplayModelSnapshot(1, "bob", listOf(item)),
            1
        ).substringAfter('\n')
        assertTrue(source.contains(".itemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI)"))
    }

    @Test
    fun `fixed item displays compensate for the omitted fixed scale`() {
        val item = item().copy(
            transformation = identityTransformation.copy(
                scale = Vector3Snapshot(1.6f, 1.6f, 2.2f)
            ),
            itemDisplayTransform = DisplayItemTransform.FIXED
        )
        val model = DisplayModelSnapshot(1, "bob", listOf(item))
        val java = JavaDisplayModelSourceRenderer().render(model, 1)
        val kotlin = KotlinDisplayModelSourceRenderer().render(model, 1)

        assertTrue(java.contains(".scale(new Vector3f(0.8f, 0.8f, 1.1f))"))
        assertTrue(kotlin.contains(".scale(Vector3f(0.8f, 0.8f, 1.1f))"))
        assertFalse(java.contains(".itemDisplayTransform("))
        assertFalse(kotlin.contains(".itemDisplayTransform("))
    }

    @Test
    fun `block billboard uses the approved raw assignment only`() {
        val block = BlockDisplaySnapshot(
            holderKey = "display_1",
            label = null,
            transformation = identityTransformation,
            billboard = DisplayBillboard.VERTICAL,
            brightness = null,
            glowColor = null,
            material = "BLUE_CONCRETE"
        )
        val model = DisplayModelSnapshot(1, "bob", listOf(block))
        val java = JavaDisplayModelSourceRenderer().render(model, 1).substringAfter('\n')
        val kotlin = KotlinDisplayModelSourceRenderer().render(model, 1).substringAfter('\n')
        assertTrue(java.contains(".setBillboard(Display.Billboard.VERTICAL)"))
        assertTrue(kotlin.contains(".also { it.billboard = Display.Billboard.VERTICAL }"))
        assertFalse(java.contains(".persistent(true)"))
        assertFalse(kotlin.contains(".persistent(true)"))
    }

    @Test
    fun `block displays include pivot compensation even when identity`() {
        val block = BlockDisplaySnapshot(
            holderKey = "display_1",
            label = null,
            transformation = identityTransformation,
            billboard = DisplayBillboard.FIXED,
            brightness = null,
            glowColor = null,
            material = "BLUE_CONCRETE"
        )
        val model = DisplayModelSnapshot(1, "bob", listOf(block))
        val java = JavaDisplayModelSourceRenderer().render(model, 1)
        val kotlin = KotlinDisplayModelSourceRenderer().render(model, 1)

        assertTrue(java.contains(".transformation("))
        assertTrue(java.contains(".translate(new Vector3f(0.5f, 0.5f, 0.5f))"))
        assertTrue(kotlin.contains(".transformation("))
        assertTrue(kotlin.contains(".translate(Vector3f(0.5f, 0.5f, 0.5f))"))
    }

    @Test
    fun `spawned defaults are omitted`() {
        val item = item().copy(
            material = "STONE",
            billboard = DisplayBillboard.FIXED,
            brightness = null,
            glowColor = null,
            transformation = identityTransformation,
            itemDisplayTransform = DisplayItemTransform.NONE
        )
        val source = JavaDisplayModelSourceRenderer().render(
            DisplayModelSnapshot(1, "bob", listOf(item)),
            1
        ).substringAfter('\n')
        assertFalse(source.contains(".material("))
        assertFalse(source.contains(".transformation("))
        assertFalse(source.contains(".brightness("))
        assertFalse(source.contains(".glow("))
        assertFalse(source.contains(".billboard("))
        assertFalse(source.contains(".persistent("))
    }

    private fun item() = ItemDisplaySnapshot(
        holderKey = "display_1",
        label = null,
        transformation = TransformationSnapshot(
            Vector3Snapshot(1.0f, 2.0f, 3.0f),
            QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f),
            Vector3Snapshot(1.0f, 1.0f, 1.0f),
            QuaternionSnapshot(0.0f, 0.0f, 0.0f, 1.0f)
        ),
        billboard = DisplayBillboard.VERTICAL,
        brightness = BrightnessSnapshot(1, 2),
        glowColor = 0xFF0000,
        material = "BLUE_CONCRETE",
        itemDisplayTransform = DisplayItemTransform.FIXED
    )

    private fun snapshot(display: DisplaySnapshot) = DisplayModelSnapshot(1, "bob", listOf(display))
}
