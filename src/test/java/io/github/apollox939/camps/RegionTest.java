package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class RegionTest {
    static void assertBlock(int x, int y, int z, Vector v) {
        assertEquals(x + " " + y + " " + z, v.getBlockX() + " " + v.getBlockY() + " " + v.getBlockZ());
    }

    @Test
    void aOneByOnePaintingStaysInItsBlock() {
        assertBlock(66, 65, 43, Region.paintingSpot(new Vector(66.5, 65.5, 43.03125), BlockFace.SOUTH, 1, 1));
    }

    @Test
    void aTallPaintingIsPutBackInItsBottomBlock() {
        // Wanderer (1x2) facing north: its middle is on the line between its two blocks.
        assertBlock(67, 65, 41, Region.paintingSpot(new Vector(67.5, 66.0, 41.96875), BlockFace.NORTH, 1, 2));
    }

    @Test
    void aWidePaintingIsPutBackInItsBlock() {
        // 2x1 facing north: its middle is on the line between its two blocks, toward the west.
        assertBlock(10, 65, 20, Region.paintingSpot(new Vector(10.0, 65.5, 20.96875), BlockFace.NORTH, 2, 1));
    }

    @Test
    void aBigPaintingFacingEastIsPutBackInItsBlock() {
        assertBlock(5, 70, -3, Region.paintingSpot(new Vector(5.03125, 71.0, -3.0), BlockFace.EAST, 4, 4));
    }

    @Test
    void aWidePaintingFacingSouthOrWestIsPutBackInItsBlock() {
        // South: the second block is to the east. West: it's to the south.
        assertBlock(10, 65, 20, Region.paintingSpot(new Vector(11.0, 65.5, 20.03125), BlockFace.SOUTH, 2, 1));
        assertBlock(10, 65, 20, Region.paintingSpot(new Vector(10.96875, 65.5, 21.0), BlockFace.WEST, 2, 1));
    }
}
