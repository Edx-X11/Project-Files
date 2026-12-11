package io.github.edxx11.rbi.seed;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class WorldSeedTest {

    @Test
    void numbersAreUsedAsTheyAre() {
        WorldSeed s = WorldSeed.parse("  -4172144997902289642 ");
        assertEquals(-4172144997902289642L, s.value());
        assertEquals(WorldSeed.Kind.NUMBER, s.kind());
    }

    @Test
    void textUsesStringHashCodeLikeMinecraft() {
        WorldSeed s = WorldSeed.parse("Marshintine");
        assertEquals("Marshintine".hashCode(), s.value());
        assertEquals(WorldSeed.Kind.TEXT, s.kind());
        assertTrue(s.describe().contains("Marshintine"));
        // a number too big for a long is text too
        assertEquals("99999999999999999999".hashCode(), WorldSeed.parse("99999999999999999999").value());
    }

    @Test
    void blankSeedsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> WorldSeed.parse("   "));
        assertThrows(IllegalArgumentException.class, () -> WorldSeed.parse(null));
    }

    @Test
    void randomSeedsUseAll64Bits() {
        SplittableRandom r = new SplittableRandom(1);
        boolean big = false;
        for (int i = 0; i < 50; i++) {
            long v = WorldSeed.random(r).value();
            if (v > Integer.MAX_VALUE || v < Integer.MIN_VALUE) big = true;
        }
        assertTrue(big, "the old tool only made 32-bit seeds");
    }

    @Test
    void sisterSeedsShareTheLow48Bits() {
        WorldSeed s = WorldSeed.of(-123456789012345L);
        WorldSeed sister = s.sister(42);
        assertEquals(s.structureSeed(), sister.structureSeed());
        assertEquals(42, sister.value() >>> 48);
        assertThrows(IllegalArgumentException.class, () -> s.sister(70000));
    }
}
