package io.github.edxx11.rbi.structure;

/** A chunk (16x16 blocks) by its chunk coordinates. */
public record ChunkPos(int x, int z) {

    /** The chunk containing a block. */
    public static ChunkPos ofBlock(int blockX, int blockZ) {
        return new ChunkPos(Math.floorDiv(blockX, 16), Math.floorDiv(blockZ, 16));
    }

    /** West edge of the chunk, in blocks. */
    public int minBlockX() { return x * 16; }

    /** North edge of the chunk, in blocks. */
    public int minBlockZ() { return z * 16; }

    /** Middle of the chunk, in blocks. */
    public int centerBlockX() { return x * 16 + 8; }

    public int centerBlockZ() { return z * 16 + 8; }

    /** Straight-line distance in blocks from a block to this chunk's middle. */
    public double distanceTo(int blockX, int blockZ) {
        double dx = centerBlockX() - blockX;
        double dz = centerBlockZ() - blockZ;
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Override
    public String toString() {
        return "chunk " + x + ", " + z;
    }
}
