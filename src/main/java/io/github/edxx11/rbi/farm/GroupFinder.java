package io.github.edxx11.rbi.farm;

import io.github.edxx11.rbi.structure.ChunkPos;
import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureAttempt;
import io.github.edxx11.rbi.structure.StructurePlacement;
import io.github.edxx11.rbi.structure.StructureType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds groups of structures that share an AFK spot: double, triple and quad swamp huts, monuments or
 * outposts for farms.
 *
 * <p>Only structures in neighbouring regions can be that close, so each 2x2 block of regions is checked.
 * Distances use the middle of each structure's starting chunk, so treat the result as a very good lead and
 * confirm the exact layout in game or on a map before building.
 */
public final class GroupFinder {

    /** Mobs despawn instantly beyond 128 blocks, so farms need every spawning space inside this. */
    public static final double DEFAULT_AFK_RADIUS = 128;

    private final long seed;
    private final McVersion version;

    public GroupFinder(long seed, McVersion version) {
        this.seed = seed;
        this.version = version;
    }

    /**
     * Groups of at least {@code minSize} structures within {@code searchRadius} blocks of a point whose
     * furthest member is at most {@code afkRadius} blocks from a shared spot. Biggest groups first, then
     * nearest.
     */
    public List<StructureGroup> find(StructureType type, int centerX, int centerZ, int searchRadius,
                                     int minSize, double afkRadius) {
        if (!type.usesRegions()) {
            throw new IllegalArgumentException(type.displayName() + " can't be grouped (it isn't placed by region).");
        }
        if (minSize < 2 || minSize > 4) {
            throw new IllegalArgumentException("Group size must be 2, 3 or 4.");
        }
        if (!type.existsIn(version)) {
            return List.of();
        }
        int spacing = type.spacing(version);
        int minRx = StructurePlacement.regionOf(Math.floorDiv(centerX - searchRadius, 16), spacing) - 1;
        int maxRx = StructurePlacement.regionOf(Math.floorDiv(centerX + searchRadius, 16), spacing);
        int minRz = StructurePlacement.regionOf(Math.floorDiv(centerZ - searchRadius, 16), spacing) - 1;
        int maxRz = StructurePlacement.regionOf(Math.floorDiv(centerZ + searchRadius, 16), spacing);

        Map<Long, Optional<ChunkPos>> cache = new LinkedHashMap<>();
        List<StructureGroup> groups = new ArrayList<>();
        Set<Set<ChunkPos>> seen = new HashSet<>();

        for (int rx = minRx; rx <= maxRx; rx++) {
            for (int rz = minRz; rz <= maxRz; rz++) {
                List<ChunkPos> block = new ArrayList<>(4);
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        attempt(cache, type, rx + dx, rz + dz).ifPresent(block::add);
                    }
                }
                if (block.size() < minSize) {
                    continue;
                }
                best(block, minSize, afkRadius).ifPresent(sub -> {
                    Set<ChunkPos> key = new HashSet<>(sub);
                    if (!seen.add(key)) {
                        return;
                    }
                    Circle c = circleOf(sub);
                    double d = Math.hypot(c.x() - centerX, c.z() - centerZ);
                    if (d <= searchRadius) {
                        List<StructureAttempt> members = sub.stream()
                                .map(ch -> new StructureAttempt(type, ch, ch.distanceTo(centerX, centerZ)))
                                .sorted(Comparator.comparingInt((StructureAttempt a) -> a.chunk().x()).thenComparingInt(a -> a.chunk().z()))
                                .toList();
                        groups.add(new StructureGroup(members, c, d));
                    }
                });
            }
        }
        groups.sort(Comparator.comparingInt(StructureGroup::size).reversed()
                .thenComparingDouble(g -> g.spot().radius())
                .thenComparingDouble(StructureGroup::distance));
        return groups;
    }

    private Optional<ChunkPos> attempt(Map<Long, Optional<ChunkPos>> cache, StructureType type, int rx, int rz) {
        long key = ((long) rx << 32) ^ (rz & 0xffffffffL);
        return cache.computeIfAbsent(key, k -> StructurePlacement.attemptInRegion(type, version, seed, rx, rz));
    }

    /** The largest subset (at least minSize) that fits, preferring the tightest circle. */
    private static Optional<List<ChunkPos>> best(List<ChunkPos> chunks, int minSize, double afkRadius) {
        int n = chunks.size();
        List<ChunkPos> best = null;
        double bestRadius = Double.MAX_VALUE;
        for (int mask = 1; mask < (1 << n); mask++) {
            int size = Integer.bitCount(mask);
            if (size < minSize || (best != null && size < best.size())) {
                continue;
            }
            List<ChunkPos> sub = new ArrayList<>(size);
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    sub.add(chunks.get(i));
                }
            }
            double r = circleOf(sub).radius();
            if (r <= afkRadius && (best == null || size > best.size() || r < bestRadius)) {
                best = sub;
                bestRadius = r;
            }
        }
        return Optional.ofNullable(best);
    }

    private static Circle circleOf(List<ChunkPos> chunks) {
        return Circle.enclosing(chunks.stream().map(c -> new double[]{c.centerBlockX(), c.centerBlockZ()}).toList());
    }
}
