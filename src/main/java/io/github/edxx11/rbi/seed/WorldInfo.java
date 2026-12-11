package io.github.edxx11.rbi.seed;

import io.github.edxx11.rbi.util.Nbt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a Minecraft Java world's files say about it: its name, version, data packs and (when the files hold it)
 * its seed.
 *
 * <p>Where the seed lives depends on the version: {@code level.dat} → {@code Data.RandomSeed} before 1.16,
 * {@code level.dat} → {@code Data.WorldGenSettings.seed} from 1.16, and {@code data/minecraft/world_gen_settings.dat}
 * from 26.1 (when Mojang moved world generation settings out of {@code level.dat}).
 *
 * @param levelName   the world's name
 * @param version     the game version it was last saved in, such as {@code 26.3}
 * @param dataVersion Minecraft's internal data version number
 * @param seed        the seed, if the files that were read contain it
 * @param seedFile    which file the seed came from
 * @param server      the server software that last saved it ({@code Paper/...}), if any
 * @param dataPacks   enabled data packs
 * @param spawn       spawn point as {x, y, z}, if known
 * @param notes       anything the person should know, such as which file to look at next
 */
public record WorldInfo(String levelName, String version, int dataVersion, Optional<Long> seed, Optional<Path> seedFile,
                        String server, List<String> dataPacks, int[] spawn, List<String> notes) {

    /** Reads a world folder, a {@code level.dat} or a {@code world_gen_settings.dat}. */
    public static WorldInfo read(Path path) throws IOException {
        Path folder;
        Path levelDat;
        if (Files.isDirectory(path)) {
            folder = path;
            levelDat = path.resolve("level.dat");
        } else if (path.getFileName().toString().startsWith("world_gen_settings")) {
            return fromWorldGenSettings(path);
        } else {
            levelDat = path;
            Path parent = path.toAbsolutePath().getParent();
            folder = parent;
        }
        if (!Files.isRegularFile(levelDat)) {
            throw new IllegalArgumentException("No level.dat in " + path + ". Give a world folder or its level.dat.");
        }
        Map<String, Object> root = readNbt(levelDat);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = Nbt.at(root, "Data").filter(Map.class::isInstance).map(m -> (Map<String, Object>) m).orElse(root);

        String name = str(data.get("LevelName"), "(unnamed)");
        String version = Nbt.at(data, "Version", "Name").map(String::valueOf).orElse("unknown");
        int dataVersion = data.get("DataVersion") instanceof Integer i ? i : -1;
        String server = data.get("Bukkit.Version") instanceof String s ? s
                : data.get("ServerBrands") instanceof List<?> l && !l.isEmpty() ? String.valueOf(l.getFirst()) : "";
        List<String> packs = new ArrayList<>();
        Nbt.at(data, "DataPacks", "Enabled").ifPresent(o -> {
            if (o instanceof List<?> l) l.forEach(x -> packs.add(String.valueOf(x)));
        });
        int[] spawn = spawnOf(data);
        List<String> notes = new ArrayList<>();

        Optional<Long> seed = asLong(Nbt.at(data, "WorldGenSettings", "seed")).or(() -> asLong(Nbt.at(data, "RandomSeed")));
        Optional<Path> seedFile = seed.map(s -> levelDat);
        if (seed.isEmpty() && folder != null) {
            Path wgs = folder.resolve("data").resolve("minecraft").resolve("world_gen_settings.dat");
            if (Files.isRegularFile(wgs)) {
                WorldInfo w = fromWorldGenSettings(wgs);
                seed = w.seed();
                seedFile = w.seedFile();
            }
        }
        if (seed.isEmpty()) {
            notes.add("This level.dat has no seed. Since Minecraft 26.1 the seed is kept in data/minecraft/world_gen_settings.dat "
                    + "inside the world folder: point rbi at the whole world folder, or at that file.");
        }
        if (!packs.isEmpty() && packs.stream().anyMatch(p -> !p.equals("vanilla") && !p.startsWith("feature/"))) {
            notes.add("Data packs are enabled. Packs that add or move structures make the vanilla positions RBI calculates differ in this world.");
        }
        return new WorldInfo(name, version, dataVersion, seed, seedFile, server, List.copyOf(packs), spawn, List.copyOf(notes));
    }

    private static WorldInfo fromWorldGenSettings(Path file) throws IOException {
        Map<String, Object> root = readNbt(file);
        // the seed sits under "data" in saved-data files; search the whole file to cope with small layout changes
        Optional<Long> seed = asLong(Nbt.at(root, "data", "seed")).or(() -> asLong(Nbt.find(root, "seed")));
        List<String> notes = seed.isPresent() ? List.of() : List.of(file.getFileName() + " has no seed field.");
        int dv = root.get("DataVersion") instanceof Integer i ? i : -1;
        return new WorldInfo("(from " + file.getFileName() + ")", "unknown", dv, seed, seed.map(s -> file), "", List.of(), null, notes);
    }

    private static Map<String, Object> readNbt(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return Nbt.read(in).value();
        }
    }

    private static Optional<Long> asLong(Optional<Object> o) {
        return o.filter(Number.class::isInstance).map(n -> ((Number) n).longValue());
    }

    private static String str(Object o, String fallback) {
        return o instanceof String s ? s : fallback;
    }

    private static int[] spawnOf(Map<String, Object> data) {
        Optional<Object> pos = Nbt.at(data, "spawn", "pos");
        if (pos.isPresent() && pos.get() instanceof int[] a && a.length == 3) return a;
        if (data.get("SpawnX") instanceof Integer x && data.get("SpawnY") instanceof Integer y && data.get("SpawnZ") instanceof Integer z) {
            return new int[]{x, y, z};
        }
        return null;
    }
}
