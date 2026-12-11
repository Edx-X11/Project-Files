package io.github.edxx11.rbi.search;

import io.github.edxx11.rbi.farm.GroupFinder;
import io.github.edxx11.rbi.farm.StructureGroup;
import io.github.edxx11.rbi.slime.SlimeChunks;
import io.github.edxx11.rbi.structure.StructureAttempt;
import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureLocator;
import io.github.edxx11.rbi.structure.StructureType;

import java.util.List;
import java.util.Optional;

/**
 * One condition a seed must meet in a search. {@link #test} returns a short description of what was found
 * (shown in the results) or empty when the seed doesn't match.
 */
public sealed interface Filter permits Filter.StructureNear, Filter.StructureAbsent, Filter.SlimeNear, Filter.GroupNear {

    Optional<String> test(long seed, SearchContext context);

    /** Rough relative cost, so cheap filters run first and expensive ones only on seeds that pass them. */
    double cost();

    /** The filter written the way it's typed on the command line. */
    String describe();

    /** At least {@code count} attempts of a structure within {@code radius} blocks. */
    record StructureNear(StructureType type, int radius, int count) implements Filter {
        public StructureNear {
            positive(radius, "radius");
            if (count < 1) throw new IllegalArgumentException("count must be at least 1");
        }

        @Override
        public Optional<String> test(long seed, SearchContext ctx) {
            List<StructureAttempt> hits = new StructureLocator(seed, ctx.version())
                    .around(type, ctx.centerX(), ctx.centerZ(), radius);
            if (hits.size() < count) {
                return Optional.empty();
            }
            StructureAttempt first = hits.getFirst();
            String where = first.blockX() + ", " + first.blockZ() + " (" + Math.round(first.distance()) + " blocks)";
            return Optional.of(count == 1
                    ? type.displayName() + " at " + where
                    : hits.size() + " " + type.id() + " within " + radius + ", nearest " + where);
        }

        @Override
        public double cost() {
            return type.usesRegions() ? Math.pow(radius / (type.spacing(McVersion.NEWEST) * 16.0) + 1, 2) : radius * radius / 256.0;
        }

        @Override
        public String describe() {
            return type.id() + ":" + radius + (count > 1 ? ":" + count : "");
        }
    }

    /** No attempt of a structure within {@code radius} blocks. */
    record StructureAbsent(StructureType type, int radius) implements Filter {
        public StructureAbsent {
            positive(radius, "radius");
        }

        @Override
        public Optional<String> test(long seed, SearchContext ctx) {
            boolean none = new StructureLocator(seed, ctx.version()).around(type, ctx.centerX(), ctx.centerZ(), radius).isEmpty();
            return none ? Optional.of("no " + type.id() + " within " + radius) : Optional.empty();
        }

        @Override
        public double cost() {
            return new StructureNear(type, radius, 1).cost();
        }

        @Override
        public String describe() {
            return "!" + type.id() + ":" + radius;
        }
    }

    /** At least {@code count} slime chunks within {@code radius} blocks. */
    record SlimeNear(int radius, int count) implements Filter {
        public SlimeNear {
            positive(radius, "radius");
            if (count < 1) throw new IllegalArgumentException("count must be at least 1");
        }

        @Override
        public Optional<String> test(long seed, SearchContext ctx) {
            int n = SlimeChunks.around(seed, ctx.centerX(), ctx.centerZ(), radius).size();
            return n >= count ? Optional.of(n + " slime chunks within " + radius) : Optional.empty();
        }

        @Override
        public double cost() {
            return radius * radius / 256.0;
        }

        @Override
        public String describe() {
            return "slime:" + radius + ":" + count;
        }
    }

    /** A group of {@code size} structures sharing an AFK spot within {@code radius} blocks. */
    record GroupNear(StructureType type, int radius, int size, double afkRadius) implements Filter {
        public GroupNear {
            positive(radius, "radius");
            if (size < 2 || size > 4) throw new IllegalArgumentException("group size must be 2, 3 or 4");
            if (afkRadius <= 0) throw new IllegalArgumentException("AFK radius must be positive");
            if (!type.usesRegions()) throw new IllegalArgumentException(type.displayName() + " can't be grouped");
        }

        @Override
        public Optional<String> test(long seed, SearchContext ctx) {
            List<StructureGroup> groups = new GroupFinder(seed, ctx.version())
                    .find(type, ctx.centerX(), ctx.centerZ(), radius, size, afkRadius);
            if (groups.isEmpty()) {
                return Optional.empty();
            }
            StructureGroup g = groups.getFirst();
            return Optional.of(g.label() + " " + type.id() + " at " + Math.round(g.spot().x()) + ", " + Math.round(g.spot().z())
                    + " (spread " + Math.round(g.spot().radius()) + ")");
        }

        @Override
        public double cost() {
            return new StructureNear(type, radius, 1).cost() * 4 + 50;
        }

        @Override
        public String describe() {
            return "group:" + type.id() + ":" + radius + ":" + size + (afkRadius != GroupFinder.DEFAULT_AFK_RADIUS ? ":" + (int) afkRadius : "");
        }
    }

    private static void positive(int radius, String name) {
        if (radius <= 0 || radius > StructureLocator.MAX_RADIUS) {
            throw new IllegalArgumentException(name + " must be 1-" + StructureLocator.MAX_RADIUS + " blocks");
        }
    }
}
