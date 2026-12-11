package io.github.edxx11.rbi.util;

import io.github.edxx11.rbi.seed.WorldInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NbtTest {

    @TempDir
    Path dir;

    static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static void write(Path file, Map<String, Object> root) throws IOException {
        Files.createDirectories(file.getParent());
        try (OutputStream out = Files.newOutputStream(file)) {
            Nbt.write(out, "", root);
        }
    }

    @Test
    void roundTripsEveryTagType() throws IOException {
        Map<String, Object> root = map("b", (byte) 1, "s", (short) 2, "i", 3, "l", 4L, "f", 5f, "d", 6.0, "str", "baa",
                "bytes", new byte[]{1, 2}, "ints", new int[]{7, 8}, "longs", new long[]{9L}, "list", List.of("a", "b"),
                "c", map("deep", map("x", 1)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Nbt.write(bytes, "root", root);
        Nbt.Root r = Nbt.read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals("root", r.name());
        assertEquals(4L, r.value().get("l"));
        assertEquals("baa", r.value().get("str"));
        assertArrayEquals(new int[]{7, 8}, (int[]) r.value().get("ints"));
        assertEquals(1, Nbt.at(r.value(), "c", "deep", "x").orElseThrow());
        assertEquals(1, Nbt.find(r.value(), "x").orElseThrow());
        assertTrue(Nbt.at(r.value(), "c", "missing").isEmpty());
    }

    @Test
    void refusesDamagedFiles() {
        assertThrows(IOException.class, () -> Nbt.read(new ByteArrayInputStream(new byte[]{10, 0, 0, 3, 0})));
        // a list claiming two billion items
        byte[] lie = {10, 0, 0, 9, 0, 1, 'x', 1, 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff};
        assertThrows(IOException.class, () -> Nbt.read(new ByteArrayInputStream(lie)));
        assertThrows(IOException.class, () -> Nbt.read(new ByteArrayInputStream(new byte[]{3, 0, 0})));
    }

    @Test
    void readsTheSeedFromA120LevelDat() throws IOException {
        write(dir.resolve("old/level.dat"), map("Data", map("LevelName", "Marshintine", "DataVersion", 3953,
                "Version", map("Name", "1.21"), "WorldGenSettings", map("seed", -4172144997902289642L),
                "DataPacks", map("Enabled", List.of("vanilla")))));
        WorldInfo w = WorldInfo.read(dir.resolve("old"));
        assertEquals("Marshintine", w.levelName());
        assertEquals("1.21", w.version());
        assertEquals(-4172144997902289642L, w.seed().orElseThrow());
        assertTrue(w.notes().isEmpty());
    }

    @Test
    void findsTheSeedInWorldGenSettingsFor26x() throws IOException {
        Path world = dir.resolve("baaworld");
        write(world.resolve("level.dat"), map("Data", map("LevelName", "baaworld", "DataVersion", 5023,
                "Version", map("Name", "26.3"), "spawn", map("pos", new int[]{0, 191, 0}),
                "DataPacks", map("Enabled", List.of("vanilla", "file/some-pack.zip")))));
        // level.dat alone: no seed, and a note saying where it went
        WorldInfo alone = WorldInfo.read(world.resolve("level.dat"));
        assertTrue(alone.seed().isEmpty());
        assertTrue(alone.notes().stream().anyMatch(n -> n.contains("world_gen_settings.dat")));
        assertArrayEquals(new int[]{0, 191, 0}, alone.spawn());

        write(world.resolve("data/minecraft/world_gen_settings.dat"), map("DataVersion", 5023, "data", map("seed", 123456789L)));
        WorldInfo full = WorldInfo.read(world);
        assertEquals(123456789L, full.seed().orElseThrow());
        assertTrue(full.notes().stream().anyMatch(n -> n.contains("Data packs")), "non-vanilla packs are pointed out");
        assertEquals(123456789L, WorldInfo.read(world.resolve("data/minecraft/world_gen_settings.dat")).seed().orElseThrow());
    }

    @Test
    void readsPre116RandomSeed() throws IOException {
        write(dir.resolve("ancient/level.dat"), map("Data", map("LevelName", "Old", "RandomSeed", 42L)));
        assertEquals(42L, WorldInfo.read(dir.resolve("ancient")).seed().orElseThrow());
    }
}
