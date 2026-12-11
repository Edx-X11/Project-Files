package io.github.edxx11.rbi.search;

import io.github.edxx11.rbi.seed.WorldSeed;

import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.LongStream;

/** Where a search gets its seeds from. */
public sealed interface SeedSource permits SeedSource.Random, SeedSource.Range, SeedSource.Listed {

    /** The seeds, in order. Safe to run in parallel. */
    LongStream seeds();

    /** How many seeds will be checked. */
    long size();

    String describe();

    /**
     * {@code count} random 64-bit seeds. The same {@code rngSeed} always gives the same seeds, so a search
     * can be repeated or shared.
     */
    record Random(long count, long rngSeed) implements SeedSource {
        public Random {
            if (count < 1) throw new IllegalArgumentException("count must be at least 1");
        }

        @Override
        public LongStream seeds() {
            return LongStream.range(0, count).map(i -> nth(rngSeed, i));
        }

        /** The i-th seed: independent of the others, so it can be computed on any thread. */
        static long nth(long rngSeed, long i) {
            return new SplittableRandom(rngSeed + i * 0x9E3779B97F4A7C15L).nextLong();
        }

        @Override
        public long size() {
            return count;
        }

        @Override
        public String describe() {
            return count + " random seeds (search id " + rngSeed + ")";
        }
    }

    /** Every seed from {@code from} to {@code to}, both included. */
    record Range(long from, long to) implements SeedSource {
        public Range {
            if (to < from) throw new IllegalArgumentException("--to must not be smaller than --from");
            if (to - from < 0 || to - from >= 10_000_000_000L) {
                throw new IllegalArgumentException("A range can hold at most 10 billion seeds");
            }
        }

        @Override
        public LongStream seeds() {
            return LongStream.rangeClosed(from, to);
        }

        @Override
        public long size() {
            return to - from + 1;
        }

        @Override
        public String describe() {
            return "seeds " + from + " to " + to;
        }
    }

    /** A fixed list, for example from a file. */
    record Listed(List<WorldSeed> list) implements SeedSource {
        public Listed {
            list = List.copyOf(list);
        }

        @Override
        public LongStream seeds() {
            return list.stream().mapToLong(WorldSeed::value);
        }

        @Override
        public long size() {
            return list.size();
        }

        @Override
        public String describe() {
            return list.size() + " listed seeds";
        }
    }
}
