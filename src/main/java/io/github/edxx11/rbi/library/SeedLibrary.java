package io.github.edxx11.rbi.library;

import io.github.edxx11.rbi.util.AtomicFiles;
import io.github.edxx11.rbi.util.Json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The Marshintine Seed Vault: your saved seeds, in one JSON file.
 *
 * <p>The file is replaced in one step (write a temporary file, then move it into place), and the previous
 * version is kept as {@code seed-vault.json.bak}, so a crash or a full disk can't leave half a file. Seeds are
 * written as strings because many JSON tools lose precision on 64-bit numbers.
 */
public final class SeedLibrary {

    static final String FORMAT = "rbi-seed-vault";
    static final int FORMAT_VERSION = 1;

    private final Path file;
    private final Map<Long, SavedSeed> seeds = new LinkedHashMap<>();

    private SeedLibrary(Path file) {
        this.file = file;
    }

    /** Where the library lives: {@code $RBI_HOME/seed-vault.json}, or {@code ~/.rbi/seed-vault.json}. */
    public static Path defaultFile() {
        String home = System.getenv("RBI_HOME");
        Path dir = home != null && !home.isBlank() ? Path.of(home) : Path.of(System.getProperty("user.home"), ".rbi");
        return dir.resolve("seed-vault.json");
    }

    /** Opens a library file; a missing file is an empty library. */
    public static SeedLibrary open(Path file) {
        SeedLibrary lib = new SeedLibrary(file);
        if (Files.exists(file)) {
            try {
                lib.read(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException("Couldn't read " + file + ": " + e.getMessage(), e);
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("The seed vault " + file + " is damaged (" + e.getMessage()
                        + "). It hasn't been changed; fix it or restore " + file.getFileName() + ".bak.", e);
            }
        }
        return lib;
    }

    public Path file() {
        return file;
    }

    private void read(String text) {
        if (!(Json.parse(text) instanceof Map<?, ?> root)) {
            throw new IllegalArgumentException("not a JSON object");
        }
        if (!FORMAT.equals(root.get("format"))) {
            throw new IllegalArgumentException("not an RBI seed vault (missing \"format\": \"" + FORMAT + "\")");
        }
        if (!(root.get("seeds") instanceof List<?> list)) {
            return;
        }
        for (Object o : list) {
            if (o instanceof Map<?, ?> m) {
                SavedSeed s = fromJson(m);
                seeds.put(s.seed(), s);
            }
        }
    }

    static SavedSeed fromJson(Map<?, ?> m) {
        Object raw = m.get("seed");
        long seed;
        try {
            seed = raw instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(raw));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("a saved seed isn't a number: " + raw);
        }
        Instant added;
        try {
            added = Instant.parse(Json.str(m, "added", Instant.EPOCH.toString()));
        } catch (DateTimeParseException e) {
            added = Instant.EPOCH;
        }
        return new SavedSeed(seed, Json.str(m, "input", null), Json.str(m, "name", null), Json.str(m, "notes", ""),
                Json.strings(m, "tags"), Json.str(m, "version", ""), added);
    }

    static Map<String, Object> toJson(SavedSeed s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seed", Long.toString(s.seed()));
        if (s.input() != null) m.put("input", s.input());
        m.put("name", s.name());
        m.put("notes", s.notes());
        m.put("tags", s.tags());
        m.put("version", s.version());
        m.put("added", s.added().toString());
        return m;
    }

    /** Writes the library to its file. */
    public void save() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", FORMAT);
        root.put("formatVersion", FORMAT_VERSION);
        root.put("seeds", seeds.values().stream().map(SeedLibrary::toJson).toList());
        AtomicFiles.writeString(file, Json.write(root), true);
    }

    /**
     * Adds a seed, or updates it if it's already saved (name, notes and version are replaced when given;
     * tags are added to the existing ones).
     *
     * @return true if the seed is new
     */
    public boolean put(SavedSeed s) {
        SavedSeed old = seeds.get(s.seed());
        if (old == null) {
            seeds.put(s.seed(), s);
            return true;
        }
        List<String> tags = new ArrayList<>(old.tags());
        tags.addAll(s.tags());
        String name = s.name().equals(Long.toString(s.seed())) ? old.name() : s.name();
        String notes = s.notes().isEmpty() ? old.notes() : s.notes();
        String version = s.version().isEmpty() ? old.version() : s.version();
        seeds.put(s.seed(), new SavedSeed(s.seed(), old.input() != null ? old.input() : s.input(), name, notes, tags, version, old.added()));
        return false;
    }

    public Optional<SavedSeed> get(long seed) {
        return Optional.ofNullable(seeds.get(seed));
    }

    public boolean remove(long seed) {
        return seeds.remove(seed) != null;
    }

    /** Replaces a saved seed (used by tag and note edits). */
    public void replace(SavedSeed s) {
        if (!seeds.containsKey(s.seed())) {
            throw new IllegalArgumentException("Seed " + s.seed() + " isn't in the library.");
        }
        seeds.put(s.seed(), s);
    }

    /** Every saved seed, newest first. */
    public List<SavedSeed> all() {
        List<SavedSeed> list = new ArrayList<>(seeds.values());
        list.sort(Comparator.comparing(SavedSeed::added).reversed().thenComparing(SavedSeed::name));
        return Collections.unmodifiableList(list);
    }

    /** Seeds whose name, notes, tags, text or number contain {@code query} (ignoring case). */
    public List<SavedSeed> search(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        return all().stream().filter(s -> s.name().toLowerCase(Locale.ROOT).contains(q)
                || s.notes().toLowerCase(Locale.ROOT).contains(q)
                || s.tags().stream().anyMatch(t -> t.contains(q))
                || (s.input() != null && s.input().toLowerCase(Locale.ROOT).contains(q))
                || Long.toString(s.seed()).contains(q)).toList();
    }

    public List<SavedSeed> withTag(String tag) {
        return all().stream().filter(s -> s.hasTag(tag)).toList();
    }

    /**
     * Adds every seed from another library file.
     *
     * @return how many were new
     */
    public int importFrom(Path other) {
        SeedLibrary in = open(other);
        if (!Files.exists(other)) {
            throw new IllegalArgumentException("No file at " + other);
        }
        int added = 0;
        for (SavedSeed s : in.seeds.values()) {
            if (put(s)) added++;
        }
        return added;
    }

    public int size() {
        return seeds.size();
    }
}
