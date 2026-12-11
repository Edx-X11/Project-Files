package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import io.github.edxx11.rbi.util.AtomicFiles;
import io.github.edxx11.rbi.util.Json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The RBI Corporate Archive for one folder: an index of every file (hash, size, type) with its filing
 * (world, owner, department, tags, notes) and named snapshots.
 *
 * <p>Everything lives in a {@code .rbi} folder at the root, like {@code .git}: {@code archive.json} is the
 * index and {@code objects/} holds file contents saved by snapshots, stored by their SHA-256 so identical
 * files are kept once.
 */
public final class ArchiveDb {

    public static final String DIR = ".rbi";
    static final String FORMAT = "rbi-archive";
    static final int FORMAT_VERSION = 1;

    private final Path root;
    private final Clock clock;
    private final Map<String, ArchiveEntry> entries = new TreeMap<>();
    private final Map<String, Snapshot> snapshots = new LinkedHashMap<>();
    private Instant lastScan;

    private ArchiveDb(Path root, Clock clock) {
        this.root = root.toAbsolutePath().normalize();
        this.clock = clock;
    }

    // ------------------------------------------------------------------ opening

    /** True if {@code root} already has an archive. */
    public static boolean exists(Path root) {
        return Files.isRegularFile(root.resolve(DIR).resolve("archive.json"));
    }

    /** Opens the archive in {@code root}, or an empty one if there isn't one yet (nothing is written until {@link #save()}). */
    public static ArchiveDb open(Path root) {
        return open(root, Clock.systemUTC());
    }

    public static ArchiveDb open(Path root, Clock clock) {
        if (!Files.isDirectory(root)) {
            throw new IllegalArgumentException(root + " isn't a folder.");
        }
        ArchiveDb db = new ArchiveDb(root, clock);
        Path file = db.indexFile();
        if (Files.exists(file)) {
            try {
                db.read(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException("Couldn't read " + file + ": " + e.getMessage(), e);
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("The archive index " + file + " is damaged (" + e.getMessage()
                        + "). Nothing was changed; restore archive.json.bak or delete the .rbi folder to start again.", e);
            }
        }
        return db;
    }

    /** Looks for an archive in {@code start} or any folder above it, like git does. */
    public static Optional<Path> findRoot(Path start) {
        for (Path p = start.toAbsolutePath().normalize(); p != null; p = p.getParent()) {
            if (exists(p)) return Optional.of(p);
        }
        return Optional.empty();
    }

    public Path root() { return root; }

    Path indexFile() { return root.resolve(DIR).resolve("archive.json"); }

    Path objectsDir() { return root.resolve(DIR).resolve("objects"); }

    public Optional<Instant> lastScan() { return Optional.ofNullable(lastScan); }

    // ------------------------------------------------------------------ JSON

    private void read(String text) {
        if (!(Json.parse(text) instanceof Map<?, ?> m) || !FORMAT.equals(m.get("format"))) {
            throw new IllegalArgumentException("not an RBI archive index");
        }
        lastScan = time(Json.str(m, "lastScan", null));
        if (m.get("entries") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> e) {
                    ArchiveEntry a = entryFromJson(e);
                    entries.put(a.path(), a);
                }
            }
        }
        if (m.get("snapshots") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> s) {
                    Snapshot snap = Snapshot.fromJson(s);
                    snapshots.put(snap.name(), snap);
                }
            }
        }
    }

    static ArchiveEntry entryFromJson(Map<?, ?> e) {
        long bytes = e.get("bytes") instanceof Number n ? n.longValue() : 0;
        long lines = e.get("lines") instanceof Number n ? n.longValue() : -1;
        Instant first = time(Json.str(e, "firstSeen", null));
        Instant changed = time(Json.str(e, "lastChanged", null));
        return new ArchiveEntry(Json.str(e, "path", ""), Json.str(e, "sha256", ""), bytes, lines,
                Json.str(e, "language", "Unknown"),
                World.find(Json.str(e, "world", null)).orElse(null),
                Baa.find(Json.str(e, "owner", null)).orElse(null),
                Department.find(Json.str(e, "department", null)).orElse(Department.RND),
                Json.strings(e, "tags"), Json.str(e, "notes", ""), Boolean.TRUE.equals(e.get("handFiled")),
                first == null ? Instant.EPOCH : first, changed == null ? Instant.EPOCH : changed);
    }

    static Map<String, Object> entryToJson(ArchiveEntry a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", a.path());
        m.put("sha256", a.sha256());
        m.put("bytes", a.bytes());
        m.put("lines", a.isText() ? a.lines() : -1);
        m.put("language", a.language());
        m.put("world", a.world() == null ? null : a.world().id());
        m.put("owner", a.owner() == null ? null : a.owner().id());
        m.put("department", a.department().id());
        m.put("tags", a.tags());
        m.put("notes", a.notes());
        m.put("handFiled", a.handFiled());
        m.put("firstSeen", a.firstSeen().toString());
        m.put("lastChanged", a.lastChanged().toString());
        return m;
    }

    static Instant time(String s) {
        if (s == null) return null;
        try {
            return Instant.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Writes {@code .rbi/archive.json} (the previous version is kept as {@code archive.json.bak}). */
    public void save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("formatVersion", FORMAT_VERSION);
        m.put("company", "RBIndustries: manufacturer of anything and everything");
        m.put("lastScan", lastScan == null ? null : lastScan.toString());
        m.put("entries", entries.values().stream().map(ArchiveDb::entryToJson).toList());
        m.put("snapshots", snapshots.values().stream().map(Snapshot::toJson).toList());
        AtomicFiles.writeString(indexFile(), Json.write(m), true);
        ensureGitignore();
    }

    /** Snapshot copies can be large, so keep them out of git by default; the index itself is fine to commit. */
    private void ensureGitignore() {
        Path gi = root.resolve(DIR).resolve(".gitignore");
        if (!Files.exists(gi)) {
            AtomicFiles.writeString(gi, "# RBI archive: snapshot contents stay local. Delete this line to commit them.\nobjects/\n*.bak\n*.tmp\n", false);
        }
    }

    // ------------------------------------------------------------------ scanning

    /** What changed since the last scan. */
    public record ScanReport(List<String> added, List<String> changed, List<String> removed,
                             Map<String, String> moved, int unchanged) {
        public boolean isEmpty() {
            return added.isEmpty() && changed.isEmpty() && removed.isEmpty() && moved.isEmpty();
        }
    }

    /**
     * Re-reads every file. New files are filed automatically; files that moved keep their filing; removed
     * files leave the index (their snapshot copies stay).
     *
     * @param dryRun only report what would change
     */
    public ScanReport scan(boolean dryRun) {
        Instant now = clock.instant();
        FileCatalog.Catalog cat = FileCatalog.scan(root);
        Map<String, CatalogEntry> seen = new LinkedHashMap<>();
        cat.entries().forEach(c -> seen.put(c.path(), c));

        List<String> added = new ArrayList<>();
        List<String> changed = new ArrayList<>();
        Map<String, String> moved = new TreeMap<>();
        int unchanged = 0;

        // files that disappeared, by hash, to recognise moves
        Map<String, List<ArchiveEntry>> goneByHash = new HashMap<>();
        for (ArchiveEntry old : entries.values()) {
            if (!seen.containsKey(old.path())) {
                goneByHash.computeIfAbsent(old.sha256(), k -> new ArrayList<>()).add(old);
            }
        }

        Map<String, ArchiveEntry> next = new TreeMap<>();
        for (CatalogEntry c : seen.values()) {
            ArchiveEntry old = entries.get(c.path());
            if (old != null) {
                ArchiveEntry upd = old.withContent(c, now);
                if (!upd.handFiled()) upd = upd.autoFiled(Classifier.guess(c.path(), c.language()));
                if (!old.sha256().equals(c.sha256())) changed.add(c.path()); else unchanged++;
                next.put(c.path(), upd);
                continue;
            }
            List<ArchiveEntry> candidates = goneByHash.get(c.sha256());
            if (candidates != null && !candidates.isEmpty() && c.bytes() > 0) {
                ArchiveEntry from = candidates.removeFirst();
                moved.put(from.path(), c.path());
                ArchiveEntry upd = from.movedTo(c.path());
                if (!upd.handFiled()) upd = upd.autoFiled(Classifier.guess(c.path(), c.language()));
                next.put(c.path(), upd);
                continue;
            }
            Classifier.Filing f = Classifier.guess(c.path(), c.language());
            next.put(c.path(), new ArchiveEntry(c.path(), c.sha256(), c.bytes(), c.lines(), c.language(), f.world(), null,
                    f.department(), List.of(), "", false, now, now));
            added.add(c.path());
        }
        List<String> removed = new ArrayList<>();
        goneByHash.values().forEach(l -> l.forEach(e -> removed.add(e.path())));
        removed.sort(String::compareTo);

        if (!dryRun) {
            entries.clear();
            entries.putAll(next);
            lastScan = now;
        }
        return new ScanReport(added, changed, removed, moved, unchanged);
    }

    // ------------------------------------------------------------------ reading and filing

    public Collection<ArchiveEntry> entries() {
        return List.copyOf(entries.values());
    }

    public Optional<ArchiveEntry> get(String path) {
        return Optional.ofNullable(entries.get(normalise(path)));
    }

    public int size() {
        return entries.size();
    }

    /** Entries whose path matches a glob ({@code archive/c/**}, {@code *.java}) or equals the text. */
    public List<ArchiveEntry> match(String pattern) {
        String p = normalise(pattern);
        if (entries.containsKey(p)) {
            return List.of(entries.get(p));
        }
        String glob = p.endsWith("/") ? p + "**" : p;
        if (!glob.contains("*") && !glob.contains("?") && !glob.contains("{")) {
            glob = glob + "/**"; // a folder name means everything inside it
        }
        PathMatcher m = FileSystems.getDefault().getPathMatcher("glob:" + glob);
        return entries.values().stream().filter(e -> m.matches(Path.of(e.path()))).toList();
    }

    /** Files every entry matching {@code pattern}. Null arguments are left as they are. */
    public List<ArchiveEntry> file(String pattern, World world, Baa owner, Department dept, List<String> addTags,
                                   List<String> removeTags, String notes) {
        List<ArchiveEntry> hits = match(pattern);
        if (hits.isEmpty()) {
            throw new IllegalArgumentException("No archived file matches \"" + pattern + "\". Run a scan first, or check the path.");
        }
        List<ArchiveEntry> out = new ArrayList<>();
        for (ArchiveEntry e : hits) {
            ArchiveEntry f = e.filed(world, owner, dept, addTags, removeTags, notes);
            entries.put(f.path(), f);
            out.add(f);
        }
        return out;
    }

    /** Groups of two or more identical files (same SHA-256), largest waste first. */
    public List<List<ArchiveEntry>> duplicates() {
        Map<String, List<ArchiveEntry>> by = new LinkedHashMap<>();
        for (ArchiveEntry e : entries.values()) {
            if (e.bytes() > 0) by.computeIfAbsent(e.sha256(), k -> new ArrayList<>()).add(e);
        }
        return by.values().stream().filter(l -> l.size() > 1)
                .sorted(Comparator.comparingLong((List<ArchiveEntry> l) -> l.getFirst().bytes() * (l.size() - 1)).reversed())
                .toList();
    }

    /** Looks for files by filing and text. See {@link ArchiveQuery}. */
    public List<ArchiveQuery.Hit> search(ArchiveQuery q) {
        return q.run(entries.values(), root);
    }

    // ------------------------------------------------------------------ snapshots

    public List<Snapshot> snapshots() {
        return List.copyOf(snapshots.values());
    }

    public Optional<Snapshot> snapshot(String name) {
        return Optional.ofNullable(snapshots.get(name));
    }

    /**
     * Saves a copy of every archived file under a name. Unchanged files cost nothing extra: contents are
     * stored once by hash.
     *
     * @return the snapshot and how many new objects were stored
     */
    public SnapshotStore.Result takeSnapshot(String name, String note) {
        if (!Snapshot.validName(name)) {
            throw new IllegalArgumentException("Snapshot names use letters, numbers, dots, dashes and underscores (max 64).");
        }
        if (snapshots.containsKey(name)) {
            throw new IllegalArgumentException("There's already a snapshot called \"" + name + "\".");
        }
        if (entries.isEmpty()) {
            throw new IllegalStateException("The archive is empty: scan first.");
        }
        SnapshotStore.Result r = new SnapshotStore(root, objectsDir()).take(name, note, entries.keySet(), clock.instant());
        snapshots.put(name, r.snapshot());
        return r;
    }

    /** Writes a snapshot's files into {@code target} (which must not exist, or be empty, unless {@code overwrite}). */
    public int restore(String name, Path target, boolean overwrite) {
        Snapshot s = snapshot(name).orElseThrow(() -> new IllegalArgumentException("No snapshot called \"" + name + "\"."));
        return new SnapshotStore(root, objectsDir()).restore(s, target, overwrite);
    }

    public boolean deleteSnapshot(String name) {
        return snapshots.remove(name) != null;
    }

    /** What differs between a snapshot and another snapshot, or the current index when {@code other} is null. */
    public Snapshot.Diff diff(String name, String other) {
        Snapshot a = snapshot(name).orElseThrow(() -> new IllegalArgumentException("No snapshot called \"" + name + "\"."));
        Map<String, String> b;
        if (other == null) {
            b = new TreeMap<>();
            entries.values().forEach(e -> b.put(e.path(), e.sha256()));
        } else {
            b = snapshot(other).orElseThrow(() -> new IllegalArgumentException("No snapshot called \"" + other + "\".")).files();
        }
        return Snapshot.diff(a.files(), b);
    }

    static String normalise(String path) {
        String p = path.replace('\\', '/').strip();
        while (p.startsWith("./")) p = p.substring(2);
        return p;
    }
}
