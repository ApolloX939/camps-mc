package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class AimTest {
    static String sides(Vector hit, BlockFace face) {
        return Aim.nearSides(hit, 10, 64, 20, face, 0.25).stream().map(BlockFace::name)
                .collect(Collectors.joining(" "));
    }

    @Test
    void theMiddleOfAFaceIsNearNoSide() {
        assertEquals("", sides(new Vector(10.5, 64.5, 20.0), BlockFace.NORTH));
    }

    @Test
    void nearTheLeftOrRightEdgeOfANorthFace() {
        assertEquals("WEST", sides(new Vector(10.1, 64.5, 20.0), BlockFace.NORTH));
        assertEquals("EAST", sides(new Vector(10.9, 64.5, 20.0), BlockFace.NORTH));
    }

    @Test
    void nearTheTopOrBottomEdge() {
        assertEquals("UP", sides(new Vector(10.5, 64.8, 21.0), BlockFace.SOUTH));
        assertEquals("DOWN", sides(new Vector(11.0, 64.2, 20.5), BlockFace.EAST));
    }

    @Test
    void theClosestEdgeComesFirstInACorner() {
        assertEquals("UP WEST", sides(new Vector(10.2, 64.95, 20.0), BlockFace.NORTH));
        assertEquals("WEST UP", sides(new Vector(10.02, 64.9, 20.0), BlockFace.NORTH));
    }

    @Test
    void aTopFaceIsNearItsNorthSouthEastAndWestEdges() {
        assertEquals("SOUTH", sides(new Vector(10.5, 65.0, 20.9), BlockFace.UP));
        assertEquals("NORTH", sides(new Vector(10.5, 65.0, 20.1), BlockFace.UP));
    }

    @Test
    void justOutsideTheMarginIsNearNoSide() {
        assertEquals(List.of(), Aim.nearSides(new Vector(10.3, 64.5, 20.0), 10, 64, 20, BlockFace.NORTH, 0.25));
    }
}
