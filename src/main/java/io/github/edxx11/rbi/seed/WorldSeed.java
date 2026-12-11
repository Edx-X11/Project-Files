package io.github.edxx11.rbi.seed;

import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * A Minecraft Java Edition world seed.
 *
 * <p>Minecraft turns whatever you type into the "Seed for the World Generator" box into a 64-bit
 * number: text that is a valid {@code long} is used as it is, and any other text is turned into a
 * number with {@link String#hashCode()} (so it is always in the 32-bit range). This record keeps
 * both the number and how it was obtained.
 *
 * @param value the 64-bit seed the game uses
 * @param input what was typed (or {@code null} for a generated seed)
 * @param kind  how {@code value} was obtained
 */
public record WorldSeed(long value, String input, Kind kind) {

    /** How a seed was obtained. */
    public enum Kind {
        /** The text was a number and was used directly. */
        NUMBER,
        /** The text was not a number; Minecraft uses {@code text.hashCode()}. */
        TEXT,
        /** Made by the RBI Archive. */
        GENERATED
    }

    /** Structure placement only looks at the lowest 48 bits of the seed. */
    public static final long LOW_48_MASK = (1L << 48) - 1;

    public WorldSeed {
        Objects.requireNonNull(kind, "kind");
    }

    /**
     * Reads a seed the same way Minecraft does.
     *
     * @throws IllegalArgumentException for blank text (Minecraft would pick a random seed; ask for one explicitly
     *                                  with {@link #random(RandomGenerator)} instead)
     */
    public static WorldSeed parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("A seed can't be empty. Give a number or some text.");
        }
        String trimmed = text.trim();
        try {
            return new WorldSeed(Long.parseLong(trimmed), trimmed, Kind.NUMBER);
        } catch (NumberFormatException notANumber) {
            return new WorldSeed(trimmed.hashCode(), trimmed, Kind.TEXT);
        }
    }

    /** A seed from a number. */
    public static WorldSeed of(long value) {
        return new WorldSeed(value, null, Kind.NUMBER);
    }

    /** A random full 64-bit seed (the original tool only made 32-bit ones, which missed most seeds). */
    public static WorldSeed random(RandomGenerator random) {
        return new WorldSeed(random.nextLong(), null, Kind.GENERATED);
    }

    /** The part of the seed that decides structure positions and slime chunks. */
    public long structureSeed() {
        return value & LOW_48_MASK;
    }

    /**
     * Another seed with the same lowest 48 bits ("sister seed"): it has every structure attempt and every
     * slime chunk in the same place, but different biomes and terrain.
     *
     * @param upper16 the top 16 bits to use (0-65535)
     */
    public WorldSeed sister(int upper16) {
        if (upper16 < 0 || upper16 > 0xFFFF) {
            throw new IllegalArgumentException("upper16 must be 0-65535");
        }
        return new WorldSeed(((long) upper16 << 48) | structureSeed(), null, Kind.GENERATED);
    }

    /** Text explaining where the number came from, for people. */
    public String describe() {
        return switch (kind) {
            case NUMBER -> Long.toString(value);
            case TEXT -> value + " (from the text \"" + input + "\")";
            case GENERATED -> value + " (generated)";
        };
    }

    @Override
    public String toString() {
        return Long.toString(value);
    }
}
