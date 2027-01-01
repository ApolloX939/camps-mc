package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class CampBlocksTest {
    @Test
    void baseIsConcreteAndGlassIsStainedGlass() {
        assertEquals(Material.LIME_CONCRETE, CampBlocks.material(false, DyeColor.LIME));
        assertEquals(Material.LIGHT_BLUE_STAINED_GLASS, CampBlocks.material(true, DyeColor.LIGHT_BLUE));
    }

    @Test
    void recognizesCampMaterials() {
        assertTrue(CampBlocks.isShell(Material.BLACK_CONCRETE));
        assertTrue(CampBlocks.isShell(Material.WHITE_STAINED_GLASS));
        assertFalse(CampBlocks.isShell(Material.WHITE_CONCRETE_POWDER));
        assertFalse(CampBlocks.isShell(Material.WHITE_STAINED_GLASS_PANE));
        assertFalse(CampBlocks.isShell(Material.GLASS));
        assertEquals(DyeColor.LIGHT_GRAY, CampBlocks.color(Material.LIGHT_GRAY_STAINED_GLASS));
        assertEquals(DyeColor.MAGENTA, CampBlocks.color(Material.MAGENTA_CONCRETE));
        assertNull(CampBlocks.color(Material.STONE));
        assertFalse(CampBlocks.isGlass(Material.RED_CONCRETE));
        assertTrue(CampBlocks.isGlass(Material.RED_STAINED_GLASS));
    }

    @Test
    void dyesAreTheirColor() {
        assertEquals(DyeColor.CYAN, CampBlocks.dye(Material.CYAN_DYE));
        assertNull(CampBlocks.dye(Material.STICK));
    }
}
