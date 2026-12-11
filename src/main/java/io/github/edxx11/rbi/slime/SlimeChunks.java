package io.github.edxx11.rbi.slime;

import io.github.edxx11.rbi.structure.ChunkPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Slime chunks: about 1 chunk in 10 where slimes can spawn below Y 40 in any biome (apart from mushroom
 * fields and the deep dark). The formula is the game's own and depends only on the world seed.
 */
public final class SlimeChunks {

    private SlimeChunks() {
    }

    public static boolean isSlimeChunk(long seed, int chunkX, int chunkZ) {
        // The int multiplications overflow on purpose, exactly as in the game; only z*z is widened to long
        // before its multiplier. The XOR applies to the whole sum.
        Random random = new Random(seed
                + chunkX * chunkX * 0x4c1906
                + chunkX * 0x5ac0db
                + (long) (chunkZ * chunkZ) * 0x4307a7L
                + chunkZ * 0x5f24f
                ^ 0x3ad8025fL);
        return random.nextInt(10) == 0;
    }

    /** Slime chunks whose middle is within {@code radius} blocks of a block, nearest first. */
    public static List<ChunkPos> around(long seed, int centerX, int centerZ, int radius) {
        if (radius < 0 || radius > 20_000) {
            throw new IllegalArgumentException("Radius must be between 0 and 20000 blocks.");
        }
        List<ChunkPos> found = new ArrayList<>();
        for (int cx = Math.floorDiv(centerX - radius, 16); cx <= Math.floorDiv(centerX + radius, 16); cx++) {
            for (int cz = Math.floorDiv(centerZ - radius, 16); cz <= Math.floorDiv(centerZ + radius, 16); cz++) {
                ChunkPos c = new ChunkPos(cx, cz);
                if (c.distanceTo(centerX, centerZ) <= radius && isSlimeChunk(seed, cx, cz)) {
                    found.add(c);
                }
            }
        }
        found.sort((a, b) -> Double.compare(a.distanceTo(centerX, centerZ), b.distanceTo(centerX, centerZ)));
        return found;
    }

    /**
     * The best spot for a slime farm near a point: the square of {@code size} x {@code size} chunks with
     * the most slime chunks, searched within {@code radius} blocks.
     */
    public static Cluster densestSquare(long seed, int centerX, int centerZ, int radius, int size) {
        if (size < 1 || size > 16) {
            throw new IllegalArgumentException("Square size must be 1-16 chunks.");
        }
        int min = Math.floorDiv(centerX - radius, 16);
        int max = Math.floorDiv(centerX + radius, 16);
        int minZ = Math.floorDiv(centerZ - radius, 16);
        int maxZ = Math.floorDiv(centerZ + radius, 16);
        int w = max - min + 1;
        int h = maxZ - minZ + 1;
        // prefix sums over the grid make each square count O(1)
        int[][] sum = new int[w + 1][h + 1];
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < h; j++) {
                int v = isSlimeChunk(seed, min + i, minZ + j) ? 1 : 0;
                sum[i + 1][j + 1] = v + sum[i][j + 1] + sum[i + 1][j] - sum[i][j];
            }
        }
        Cluster best = new Cluster(new ChunkPos(min, minZ), size, 0);
        for (int i = 0; i + size <= w; i++) {
            for (int j = 0; j + size <= h; j++) {
                int n = sum[i + size][j + size] - sum[i][j + size] - sum[i + size][j] + sum[i][j];
                if (n > best.count()) {
                    best = new Cluster(new ChunkPos(min + i, minZ + j), size, n);
                }
            }
        }
        return best;
    }

    /** A square of chunks starting at {@code corner} (north-west) holding {@code count} slime chunks. */
    public record Cluster(ChunkPos corner, int size, int count) {
        public int centerBlockX() { return corner.minBlockX() + size * 8; }

        public int centerBlockZ() { return corner.minBlockZ() + size * 8; }
    }
}
