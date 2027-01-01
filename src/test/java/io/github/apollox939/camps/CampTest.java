package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.bukkit.DyeColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CampTest {
    static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID FRIEND = UUID.fromString("00000000-0000-0000-0000-000000000002");

    Camp sample() {
        Camp c = Camp.create(7, OWNER, "Alice");
        c.members.put(FRIEND, "Bob");
        c.color = DyeColor.LIME;
        c.size = 2;
        c.open = true;
        c.showShield = true;
        c.place("Survival", 10, 64, -5, new Camp.Spot("Survival", 1.5, 70, 2.5, 90f, 10f));
        c.floorGlass.add(Camp.key(1, 0, 2));
        c.ownColors.put(Camp.key(1, 0, 2), DyeColor.RED);
        c.kept.add(3);
        c.under.put(Camp.key(3, -1, 3), "minecraft:grass_block[snowy=false]");
        c.look = "minecraft:diamond";
        return c;
    }

    @Test
    void newCampsHaveTheirOwnersName() {
        Camp c = Camp.create(1, OWNER, "Alice");
        assertEquals("Alice's Camp", c.name);
        assertEquals(0, c.size);
        assertFalse(c.isPlaced());
    }

    @Test
    void savesAndLoadsEverything() {
        YamlConfiguration yml = new YamlConfiguration();
        sample().save(yml);
        Camp c = Camp.load(7, YamlConfiguration.loadConfiguration(new java.io.StringReader(yml.saveToString())));
        assertEquals(OWNER, c.owner);
        assertEquals("Alice", c.ownerName);
        assertEquals("Bob", c.members.get(FRIEND));
        assertEquals(DyeColor.LIME, c.color);
        assertEquals(2, c.size);
        assertTrue(c.open && c.showShield);
        assertTrue(c.isPlaced());
        assertEquals("Survival", c.world);
        assertEquals(10, c.x);
        assertEquals(64, c.y);
        assertEquals(-5, c.z);
        assertEquals(90f, c.back.yaw());
        assertTrue(c.floorGlass.contains(Camp.key(1, 0, 2)));
        assertEquals(DyeColor.RED, c.ownColors.get(Camp.key(1, 0, 2)));
        assertTrue(c.kept.contains(3));
        assertEquals("minecraft:grass_block[snowy=false]", c.under.get(Camp.key(3, -1, 3)));
        assertEquals("minecraft:diamond", c.look);
    }

    /** A camp saved while there was a Cube Upgrade: its walls stay in the world, as anyone's blocks. */
    @Test
    void anOldCubeCampLosesTheUpgradeAndItsHoldOnTheWalls() {
        YamlConfiguration old = new YamlConfiguration();
        Camp was = Camp.create(1, OWNER, "Alice");
        was.size = 1;
        was.floorGlass.add(Camp.key(1, 0, 2));
        was.ownColors.put(Camp.key(1, 0, 2), DyeColor.RED);
        was.save(old);
        old.set("cube", true);
        old.set("shell", java.util.List.of("-7,3,0", "-7,4,0"));
        old.set("walls.-7,3,0", "OPENING");
        old.set("walls.-7,4,0", "GLASS");
        old.set("own-colors.-7,4,0", "BLUE");
        old.set("cube-art.0,9,0", "GLASS BLUE");
        Camp c = Camp.load(1, YamlConfiguration.loadConfiguration(new java.io.StringReader(old.saveToString())));
        assertEquals(1, c.size);
        assertTrue(c.floorGlass.contains(Camp.key(1, 0, 2)));
        assertEquals(java.util.Map.of(Camp.key(1, 0, 2), DyeColor.RED), c.ownColors);   // only the floor's
        YamlConfiguration now = new YamlConfiguration();
        c.save(now);
        for (String gone : new String[] {"cube", "shell", "walls", "cube-art"}) assertFalse(now.contains(gone), gone);
    }

    @Test
    void aNewCampLooksLikeACamp() {
        assertNull(Camp.create(1, OWNER, "Alice").look);
        YamlConfiguration yml = new YamlConfiguration();
        Camp.create(1, OWNER, "Alice").save(yml);
        assertNull(Camp.load(1, yml).look);
    }

    @Test
    void packingForgetsWhereItWas() {
        Camp c = sample();
        c.packed();
        assertFalse(c.isPlaced());
        assertNull(c.world);
        assertNull(c.back);
    }

    @Test
    void accessRules() {
        Camp c = Camp.create(1, OWNER, "Alice");
        c.members.put(FRIEND, "Bob");
        UUID stranger = UUID.randomUUID();
        assertTrue(c.canBuild(OWNER));
        assertTrue(c.canBuild(FRIEND));
        assertFalse(c.canBuild(stranger));
        c.open = true;
        assertTrue(c.canBuild(stranger));
    }

    @Test
    void transferSwapsTheOwnerAndKeepsEveryone() {
        Camp c = sample();
        UUID carol = UUID.randomUUID();
        assertNull(c.transferTo(carol, "Carol"));
        assertTrue(c.isOwner(carol));
        assertEquals("Carol", c.ownerName);
        assertEquals(java.util.Map.of(FRIEND, "Bob", OWNER, "Alice"), c.members);   // the old owner is a member now
        assertEquals("Carol's Camp", c.name);                 // it had the name it was made with
        assertNull(c.back);                                   // packing it doesn't send Carol to where Alice was
        assertTrue(c.isPlaced());
    }

    @Test
    void transferToAMemberMovesThemOutOfTheMembers() {
        Camp c = sample();
        c.name = "Base";
        assertNull(c.transferTo(FRIEND, "Bob"));
        assertEquals(java.util.Map.of(OWNER, "Alice"), c.members);
        assertEquals("Base", c.name);
    }

    @Test
    void noTransferWithoutRoomForTheOldOwnerOrToThemselves() {
        Camp c = sample();
        while (c.members.size() < Camp.MAX_MEMBERS) c.members.put(UUID.randomUUID(), "x");
        assertTrue(c.transferTo(UUID.randomUUID(), "Carol").contains("full"));
        assertTrue(c.isOwner(OWNER));
        assertNull(c.transferTo(FRIEND, "Bob"));              // a member leaves a spot
        assertEquals(Camp.MAX_MEMBERS, c.members.size());
        assertTrue(sample().transferTo(OWNER, "Alice") != null);
    }

    /** A leftover item of it (they can be had again with /camp_recover) is no use to anyone but the new owner. */
    @Test
    void onlyTheOwnerSetsUpATransferredCamp() {
        Camp c = sample();
        assertTrue(c.canPlace(FRIEND) && c.canPlace(UUID.randomUUID()));
        c.transferTo(FRIEND, "Bob");
        YamlConfiguration yml = new YamlConfiguration();
        c.save(yml);
        Camp later = Camp.load(7, yml);
        assertTrue(later.canPlace(FRIEND));
        assertFalse(later.canPlace(OWNER));
        assertFalse(later.canPlace(UUID.randomUUID()));
    }

    @Test
    void keysRoundTrip() {
        int[] p = Camp.unkey(Camp.key(-3, 12, 40));
        assertEquals(-3, p[0]);
        assertEquals(12, p[1]);
        assertEquals(40, p[2]);
    }
}
