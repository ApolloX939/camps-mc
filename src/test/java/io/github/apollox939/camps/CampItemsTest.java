package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CampItemsTest {
    /** Still known, so one left over from before can't be used as the shulker shell it's made of. */
    @Test
    void theCubeUpgradeIsKnownButNotGiven() {
        assertTrue(CampItems.Kind.byId("cube") == CampItems.Kind.CUBE);
        assertFalse(CampItems.Kind.given().contains(CampItems.Kind.CUBE));
        assertTrue(CampItems.Kind.given().contains(CampItems.Kind.SIZE));
    }
}
