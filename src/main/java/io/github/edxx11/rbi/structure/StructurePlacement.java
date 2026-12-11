package io.github.edxx11.rbi.structure;

import java.util.Optional;
import java.util.Random;

/**
 * Minecraft Java Edition's structure placement maths ({@code random_spread} structure sets).
 *
 * <p>The world is cut into square regions of {@code spacing} chunks. In each region the game seeds a
 * {@link Random} from the world seed, the region coordinates and the structure's salt, and picks a chunk
 * inside the region, keeping {@code separation} chunks free along the positive X and Z edges. This class
 * reproduces that exactly; {@link java.util.Random} is the same generator the game uses for it.
 *
 * <p>Constants and steps checked against the game's data and the cubiomes library
 * (https://github.com/Cubitect/cubiomes, MIT).
 */
public final class StructurePlacement {

    private static final long REGION_X_MULTIPLIER = 341873128712L;
    private static final long REGION_Z_MULTIPLIER = 132897987541L;
    private static final float BURIED_TREASURE_CHANCE = 0.01f;
    private static final int OUTPOST_ONE_IN = 5;

    private StructurePlacement() {
    }

    /** The Random the game uses for a structure in a region (or a chunk, for buried treasure). */
    static Random regionRandom(long worldSeed, int regionX, int regionZ, int salt) {
        return new Random(regionX * REGION_X_MULTIPLIER + regionZ * REGION_Z_MULTIPLIER + worldSeed + salt);
    }

    /**
     * Where the game tries to place this structure in a region, or empty when it skips the region
     * (pillager outposts are only tried in about 1 region in 5).
     *
     * @throws IllegalArgumentException for buried treasure, which isn't placed by region
     */
    public static Optional<ChunkPos> attemptInRegion(StructureType type, McVersion version, long worldSeed,
                                                     int regionX, int regionZ) {
        if (!type.usesRegions()) {
            throw new IllegalArgumentException(type.displayName() + " is placed per chunk; use isBuriedTreasureChunk");
        }
        int spacing = type.spacing(version);
        int range = spacing - type.separation();
        Random random = regionRandom(worldSeed, regionX, regionZ, type.salt());
        int offsetX = type.spread().offset(random, range);
        int offsetZ = type.spread().offset(random, range);
        ChunkPos chunk = new ChunkPos(regionX * spacing + offsetX, regionZ * spacing + offsetZ);
        if (type == StructureType.PILLAGER_OUTPOST && !outpostRollSucceeds(worldSeed, chunk)) {
            return Optional.empty();
        }
        return Optional.of(chunk);
    }

    /** Which region a chunk belongs to for a structure type. */
    public static int regionOf(int chunkCoordinate, int spacing) {
        return Math.floorDiv(chunkCoordinate, spacing);
    }

    /**
     * Pillager outposts use the "legacy type 1" frequency rule: a 1 in 5 roll seeded from the world seed
     * and the chunk position divided by 16.
     */
    static boolean outpostRollSucceeds(long worldSeed, ChunkPos chunk) {
        int a = chunk.x() >> 4;
        int b = chunk.z() >> 4;
        Random random = new Random((long) (a ^ b << 4) ^ worldSeed);
        random.nextInt();
        return random.nextInt(OUTPOST_ONE_IN) == 0;
    }

    /** Buried treasure: each chunk has a 1% chance ("legacy type 2" rule with salt 10387320). */
    public static boolean isBuriedTreasureChunk(long worldSeed, int chunkX, int chunkZ) {
        Random random = regionRandom(worldSeed, chunkX, chunkZ, StructureType.BURIED_TREASURE.salt());
        return random.nextFloat() < BURIED_TREASURE_CHANCE;
    }
}
