package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BoxTest {
    @Test
    void campBoxIsAsHighAboveItsFloorAsItIsWide() {
        Box box = Box.camp(100, 64, -20, 0);
        assertEquals(9, box.sizeX());
        assertEquals(9, box.sizeZ());
        assertEquals(64, box.minY());
        assertEquals(64 + 9, box.maxY());
        assertEquals(96, box.minX());
        assertEquals(104, box.maxX());
    }

    @Test
    void eachSizeUpgradeAddsThreeOnEverySide() {
        assertEquals(15, Box.camp(0, 0, 0, 1).sizeX());
        assertEquals(33, Box.camp(0, 0, 0, 4).sizeX());
        assertEquals(33, Box.camp(0, 0, 0, 4).maxY());
    }

    @Test
    void wallsAndCeilingButNotTheFloor() {
        Box box = Box.camp(0, 0, 0, 0);
        assertTrue(box.isWall(-4, 3, 0));
        assertTrue(box.isWall(2, 9, 2));      // ceiling
        assertTrue(box.isWall(4, 9, 4));
        assertFalse(box.isWall(0, 0, 0));     // floor
        assertFalse(box.isWall(-4, 0, 0));    // floor edge belongs to the floor
        assertFalse(box.isWall(1, 5, 1));     // inside
        assertTrue(box.isFloor(-4, 0, 4));
    }

    @Test
    void minusCoversTheRingAndTheNewTopExactlyOnce() {
        Box big = Box.camp(10, 5, 10, 2);
        Box small = Box.camp(10, 5, 10, 1);
        List<Box> parts = big.minus(small);
        long sum = parts.stream().mapToLong(Box::volume).sum();
        assertEquals(big.volume() - small.volume(), sum);
        for (int i = 0; i < parts.size(); i++) {
            assertFalse(parts.get(i).intersects(small), "part " + i + " overlaps the inner box");
            for (int j = i + 1; j < parts.size(); j++) {
                assertFalse(parts.get(i).intersects(parts.get(j)), "parts " + i + " and " + j + " overlap");
            }
        }
    }

    @Test
    void minusOfTheSameBoxIsNothing() {
        Box box = Box.camp(0, 0, 0, 3);
        assertTrue(box.minus(box).isEmpty());
    }

    @Test
    void intersectsAndGrow() {
        Box a = Box.camp(0, 0, 0, 0);
        Box b = Box.camp(12, 0, 0, 0);       // x 8..16, a is -4..4: 3 blocks apart
        assertFalse(a.intersects(b));
        assertTrue(a.grow(4).intersects(b));
        assertFalse(a.grow(3).intersects(b));
    }
}
