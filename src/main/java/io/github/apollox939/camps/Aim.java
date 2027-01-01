package io.github.apollox939.camps;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;

/** Where on a block a player's crosshair is. */
final class Aim {
    private Aim() {}

    /**
     * The sides of the block at bx, by, bz whose edge the point hit (on the face that was hit) is within margin of,
     * closest first.
     */
    static List<BlockFace> nearSides(Vector hit, int bx, int by, int bz, BlockFace face, double margin) {
        double[] in = {hit.getX() - bx, hit.getY() - by, hit.getZ() - bz};      // 0..1 across the block
        BlockFace[][] sides = {{BlockFace.WEST, BlockFace.EAST}, {BlockFace.DOWN, BlockFace.UP},
                {BlockFace.NORTH, BlockFace.SOUTH}};
        int normal = face.getModX() != 0 ? 0 : face.getModY() != 0 ? 1 : 2;   // the axis the face looks along
        List<Map.Entry<BlockFace, Double>> near = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) {
            if (axis == normal) continue;
            if (in[axis] < margin) near.add(Map.entry(sides[axis][0], in[axis]));
            else if (1 - in[axis] < margin) near.add(Map.entry(sides[axis][1], 1 - in[axis]));
        }
        near.sort(Comparator.comparingDouble(Map.Entry::getValue));
        return near.stream().map(Map.Entry::getKey).toList();
    }
}
