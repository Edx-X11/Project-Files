package io.github.edxx11.rbi.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SeedLibraryTest {

    @TempDir
    Path dir;

    private SavedSeed seed(long s, String name, String... tags) {
        return new SavedSeed(s, null, name, "", List.of(tags), "1.21", Instant.parse("2026-12-11T10:00:00Z"));
    }

    @Test
    void savesAndLoadsWithoutLosingPrecision() {
        Path f = dir.resolve("vault.json");
        SeedLibrary lib = SeedLibrary.open(f);
        assertTrue(lib.put(seed(-4172144997902289642L, "Spawn village", "Survival", "village")));
        lib.save();
        SeedLibrary again = SeedLibrary.open(f);
        SavedSeed s = again.get(-4172144997902289642L).orElseThrow();
        assertEquals("Spawn village", s.name());
        assertEquals(List.of("survival", "village"), s.tags());
        assertTrue(again.withTag("VILLAGE").contains(s));
    }

    @Test
    void puttingAgainMergesTags() {
        SeedLibrary lib = SeedLibrary.open(dir.resolve("v.json"));
        lib.put(seed(1, "One", "a"));
        assertFalse(lib.put(seed(1, null, "b")));
        assertEquals(List.of("a", "b"), lib.get(1).orElseThrow().tags());
        assertEquals("One", lib.get(1).orElseThrow().name());
    }

    @Test
    void searchLooksEverywhere() {
        SeedLibrary lib = SeedLibrary.open(dir.resolve("v.json"));
        lib.put(seed(111, "Quad huts", "farm"));
        lib.put(new SavedSeed(222, "Marshintine", null, "great mesa", List.of(), "", Instant.now()));
        assertEquals(1, lib.search("quad").size());
        assertEquals(1, lib.search("MESA").size());
        assertEquals(1, lib.search("222").size());
        assertEquals(1, lib.search("marshin").size());
        assertTrue(lib.remove(111));
        assertFalse(lib.remove(111));
    }

    @Test
    void aDamagedFileIsReportedAndLeftAlone() throws Exception {
        Path f = dir.resolve("v.json");
        Files.writeString(f, "{ not json");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> SeedLibrary.open(f));
        assertTrue(e.getMessage().contains("damaged"));
        assertEquals("{ not json", Files.readString(f));
    }

    @Test
    void savingKeepsABackup() {
        Path f = dir.resolve("v.json");
        SeedLibrary lib = SeedLibrary.open(f);
        lib.put(seed(1, "a"));
        lib.save();
        lib.put(seed(2, "b"));
        lib.save();
        assertTrue(Files.exists(dir.resolve("v.json.bak")));
        assertEquals(1, SeedLibrary.open(dir.resolve("v.json.bak")).size());
    }

    @Test
    void importMerges() {
        SeedLibrary other = SeedLibrary.open(dir.resolve("other.json"));
        other.put(seed(5, "five"));
        other.put(seed(6, "six"));
        other.save();
        SeedLibrary lib = SeedLibrary.open(dir.resolve("mine.json"));
        lib.put(seed(5, "mine"));
        assertEquals(1, lib.importFrom(dir.resolve("other.json")));
        assertEquals(2, lib.size());
        assertThrows(IllegalArgumentException.class, () -> lib.importFrom(dir.resolve("missing.json")));
    }
}
