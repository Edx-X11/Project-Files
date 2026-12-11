package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.util.Json;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * A named, frozen copy of the archive: which file had which contents (by SHA-256) at that moment.
 *
 * @param name      a short name such as {@code before-cleanup}
 * @param createdAt when it was taken
 * @param note      why it was taken
 * @param files     path to content hash
 */
public record Snapshot(String name, Instant createdAt, String note, Map<String, String> files) {

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$");

    public Snapshot {
        files = new TreeMap<>(files);
        note = note == null ? "" : note;
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    @Override
    public Map<String, String> files() {
        return java.util.Collections.unmodifiableMap(files);
    }

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("createdAt", createdAt.toString());
        m.put("note", note);
        m.put("files", new LinkedHashMap<String, Object>(files));
        return m;
    }

    static Snapshot fromJson(Map<?, ?> m) {
        Map<String, String> files = new TreeMap<>();
        if (m.get("files") instanceof Map<?, ?> f) {
            f.forEach((k, v) -> files.put(String.valueOf(k), String.valueOf(v)));
        }
        Instant at = ArchiveDb.time(Json.str(m, "createdAt", null));
        return new Snapshot(Json.str(m, "name", "unnamed"), at == null ? Instant.EPOCH : at, Json.str(m, "note", ""), files);
    }

    /** Files only in the second set, only in the first, and in both with different contents. */
    public record Diff(List<String> added, List<String> removed, List<String> changed) {
        public boolean isEmpty() {
            return added.isEmpty() && removed.isEmpty() && changed.isEmpty();
        }
    }

    public static Diff diff(Map<String, String> before, Map<String, String> after) {
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> changed = new ArrayList<>();
        for (Map.Entry<String, String> e : new TreeMap<>(after).entrySet()) {
            String old = before.get(e.getKey());
            if (old == null) added.add(e.getKey());
            else if (!old.equals(e.getValue())) changed.add(e.getKey());
        }
        for (String k : new TreeMap<>(before).keySet()) {
            if (!after.containsKey(k)) removed.add(k);
        }
        return new Diff(added, removed, changed);
    }
}
