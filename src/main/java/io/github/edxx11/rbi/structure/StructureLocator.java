package io.github.edxx11.rbi.structure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Finds structure attempts around a point.
 *
 * @param seed    the world seed
 * @param version the Minecraft version
 */
public record StructureLocator(long seed, McVersion version) {

    /** The largest search radius allowed, in blocks (a 60,000 x 60,000 block square). */
    public static final int MAX_RADIUS = 30_000;

    public StructureLocator {
        if (version == null) {
            throw new IllegalArgumentException("version is required");
        }
    }

    /**
     * Every attempt of one type within {@code radius} blocks of a point, nearest first.
     *
     * @return an empty list if the structure doesn't exist in this version
     */
    public List<StructureAttempt> around(StructureType type, int centerX, int centerZ, int radius) {
        checkRadius(radius);
        if (!type.existsIn(version)) {
            return List.of();
        }
        List<StructureAttempt> found = new ArrayList<>();
        int minChunkX = Math.floorDiv(centerX - radius, 16);
        int maxChunkX = Math.floorDiv(centerX + radius, 16);
        int minChunkZ = Math.floorDiv(centerZ - radius, 16);
        int maxChunkZ = Math.floorDiv(centerZ + radius, 16);

        if (!type.usesRegions()) {
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    if (StructurePlacement.isBuriedTreasureChunk(seed, cx, cz)) {
                        addIfInside(found, type, new ChunkPos(cx, cz), centerX, centerZ, radius);
                    }
                }
            }
        } else {
            int spacing = type.spacing(version);
            for (int rx = StructurePlacement.regionOf(minChunkX, spacing); rx <= StructurePlacement.regionOf(maxChunkX, spacing); rx++) {
                for (int rz = StructurePlacement.regionOf(minChunkZ, spacing); rz <= StructurePlacement.regionOf(maxChunkZ, spacing); rz++) {
                    final int regionX = rx;
                    final int regionZ = rz;
                    StructurePlacement.attemptInRegion(type, version, seed, regionX, regionZ)
                            .ifPresent(chunk -> addIfInside(found, type, chunk, centerX, centerZ, radius));
                }
            }
        }
        found.sort(Comparator.comparingDouble(StructureAttempt::distance));
        return found;
    }

    /** Attempts of several types, nearest first. */
    public List<StructureAttempt> around(List<StructureType> types, int centerX, int centerZ, int radius) {
        List<StructureAttempt> all = new ArrayList<>();
        for (StructureType type : types) {
            all.addAll(around(type, centerX, centerZ, radius));
        }
        all.sort(Comparator.comparingDouble(StructureAttempt::distance).thenComparing(a -> a.type().ordinal()));
        return all;
    }

    /**
     * The nearest attempt, searching outwards in rings up to {@code maxRadius}.
     */
    public Optional<StructureAttempt> nearest(StructureType type, int centerX, int centerZ, int maxRadius) {
        checkRadius(maxRadius);
        if (!type.existsIn(version)) {
            return Optional.empty();
        }
        // a region is at most spacing*16 blocks wide, so start there and widen
        int step = type.usesRegions() ? type.spacing(version) * 16 : 256;
        for (int r = Math.min(step, maxRadius); ; r = Math.min(r * 2, maxRadius)) {
            List<StructureAttempt> hits = around(type, centerX, centerZ, r);
            if (!hits.isEmpty()) {
                return Optional.of(hits.getFirst());
            }
            if (r >= maxRadius) {
                return Optional.empty();
            }
        }
    }

    /** How many attempts of a type are within a radius. */
    public int count(StructureType type, int centerX, int centerZ, int radius) {
        return around(type, centerX, centerZ, radius).size();
    }

    private static void addIfInside(List<StructureAttempt> list, StructureType type, ChunkPos chunk,
                                    int centerX, int centerZ, int radius) {
        double d = chunk.distanceTo(centerX, centerZ);
        if (d <= radius) {
            list.add(new StructureAttempt(type, chunk, d));
        }
    }

    private static void checkRadius(int radius) {
        if (radius < 0 || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("Radius must be between 0 and " + MAX_RADIUS + " blocks, not " + radius + ".");
        }
    }
}
