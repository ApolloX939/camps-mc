package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.bukkit.DyeColor;
import org.junit.jupiter.api.Test;

class CampCodesTest {
    @Test
    void codesAreTypedLoosely() {
        assertEquals("ABCD2345", CampCodes.normalize(" abcd-2345 "));
        assertEquals("ABCD-2345", CampCodes.pretty("ABCD2345"));
    }

    @Test
    void onlyEightUnambiguousLetters() {
        assertTrue(CampCodes.wellFormed("ABCD2345"));
        assertFalse(CampCodes.wellFormed("ABCD234"));
        assertFalse(CampCodes.wellFormed("ABCD2340"));     // 0 isn't used
        assertFalse(CampCodes.wellFormed("../../x1"));
    }

    @Test
    void copyLayoutTakesTheLookButNotTheOwner() {
        Camp from = Camp.create(1, UUID.randomUUID(), "Alice");
        from.size = 2;
        from.cube = true;
        from.color = DyeColor.RED;
        from.floorGlass.add("1,0,1");
        from.walls.put("0,3,-10", Camp.Wall.OPENING);
        from.kept.add(3);
        from.members.put(UUID.randomUUID(), "Carol");
        from.look = "minecraft:oak_sapling";
        Camp to = Camp.create(2, UUID.randomUUID(), "Bob");
        to.copyLayout(from);
        assertEquals(2, to.size);
        assertTrue(to.cube);
        assertEquals(DyeColor.RED, to.color);
        assertTrue(to.floorGlass.contains("1,0,1"));
        assertEquals(Camp.Wall.OPENING, to.walls.get("0,3,-10"));
        assertTrue(to.kept.isEmpty());
        assertTrue(to.members.isEmpty());
        assertEquals("Bob", to.ownerName);
        assertEquals("minecraft:oak_sapling", to.look);
    }
}
