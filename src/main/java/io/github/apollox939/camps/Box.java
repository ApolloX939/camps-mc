package io.github.apollox939.camps;

import java.util.ArrayList;
import java.util.List;

/** A box of blocks, both corners included. */
public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public Box {
        if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("empty box");
    }

    /** Half the width of a camp, not counting its middle column: 4 at size 0, 3 more for each Size Upgrade. */
    public static int half(int size) {
        return 4 + 3 * size;
    }

    /**
     * The box of a camp whose node is at x, floorY, z: 9 wide at size 0, 3 more on each side for each Size Upgrade,
     * and as high above its floor as it is wide. Nothing under the floor is part of the camp.
     */
    public static Box camp(int x, int floorY, int z, int size) {
        int h = half(size);
        return new Box(x - h, floorY, z - h, x + h, floorY + 2 * h + 1, z + h);
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean intersects(Box o) {
        return minX <= o.maxX && maxX >= o.minX && minY <= o.maxY && maxY >= o.minY && minZ <= o.maxZ && maxZ >= o.minZ;
    }

    /** n more blocks on every side. */
    public Box grow(int n) {
        return new Box(minX - n, minY - n, minZ - n, maxX + n, maxY + n, maxZ + n);
    }

    /** The bottom layer, where the camp floor is. */
    public boolean isFloor(int x, int y, int z) {
        return y == minY && contains(x, y, z);
    }

    /** The four sides and the ceiling, above the floor: where the air shield and a Cube camp's walls are. */
    public boolean isWall(int x, int y, int z) {
        if (!contains(x, y, z) || y == minY) return false;
        return x == minX || x == maxX || z == minZ || z == maxZ || y == maxY;
    }

    /** Boxes that together cover this box without the inner one (which has to be inside it), each block once. */
    public List<Box> minus(Box inner) {
        List<Box> out = new ArrayList<>();
        add(out, minX, minY, minZ, maxX, inner.minY - 1, maxZ);                    // below
        add(out, minX, inner.maxY + 1, minZ, maxX, maxY, maxZ);                    // above
        add(out, minX, inner.minY, minZ, inner.minX - 1, inner.maxY, maxZ);        // west
        add(out, inner.maxX + 1, inner.minY, minZ, maxX, inner.maxY, maxZ);        // east
        add(out, inner.minX, inner.minY, minZ, inner.maxX, inner.maxY, inner.minZ - 1);   // north
        add(out, inner.minX, inner.minY, inner.maxZ + 1, inner.maxX, inner.maxY, maxZ);   // south
        return out;
    }

    private static void add(List<Box> out, int x1, int y1, int z1, int x2, int y2, int z2) {
        if (x1 <= x2 && y1 <= y2 && z1 <= z2) out.add(new Box(x1, y1, z1, x2, y2, z2));
    }
}
