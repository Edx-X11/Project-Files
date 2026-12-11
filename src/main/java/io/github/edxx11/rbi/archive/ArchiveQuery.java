package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * A search of the archive. Every condition given must match. The text matches file paths, notes, tags,
 * types and filing; with {@code content} it also looks inside text files and returns the matching lines.
 *
 * @param text       words to look for (all of them), or null
 * @param world      only this world
 * @param owner      only this Baa's files
 * @param department only this department
 * @param language   only this file type (ignoring case)
 * @param tag        only files with this tag
 * @param content    also search inside text files
 * @param limit      most files to return
 */
public record ArchiveQuery(String text, World world, Baa owner, Department department, String language, String tag,
                           boolean content, int limit) {

    /** Files larger than this aren't searched inside. */
    public static final long MAX_CONTENT_BYTES = 5L * 1024 * 1024;
    private static final int MAX_LINES_PER_FILE = 5;

    public ArchiveQuery {
        if (limit < 1) throw new IllegalArgumentException("limit must be at least 1");
    }

    /** A matching file, with matching lines when the contents were searched. */
    public record Hit(ArchiveEntry entry, List<LineHit> lines) {
        public Hit {
            lines = List.copyOf(lines);
        }
    }

    public record LineHit(int number, String text) {
    }

    List<Hit> run(Collection<ArchiveEntry> entries, Path root) {
        List<String> words = text == null || text.isBlank() ? List.of()
                : List.of(text.toLowerCase(Locale.ROOT).trim().split("\\s+"));
        List<Hit> hits = new ArrayList<>();
        for (ArchiveEntry e : entries) {
            if (hits.size() >= limit) break;
            if (world != null && e.world() != world) continue;
            if (owner != null && e.owner() != owner) continue;
            if (department != null && e.department() != department) continue;
            if (language != null && !e.language().equalsIgnoreCase(language)) continue;
            if (tag != null && !e.tags().contains(tag.toLowerCase(Locale.ROOT))) continue;
            if (words.isEmpty()) {
                hits.add(new Hit(e, List.of()));
                continue;
            }
            boolean meta = words.stream().allMatch(w -> haystack(e).contains(w));
            List<LineHit> lines = content && e.isText() && e.bytes() <= MAX_CONTENT_BYTES ? grep(root.resolve(e.path()), words) : List.of();
            if (meta || !lines.isEmpty()) {
                hits.add(new Hit(e, lines));
            }
        }
        return hits;
    }

    static String haystack(ArchiveEntry e) {
        return String.join(" ", e.path(), e.notes(), String.join(" ", e.tags()), e.language(),
                e.world() == null ? "" : e.world().id() + " " + e.world().branch() + " " + e.world().game(),
                e.owner() == null ? "" : e.owner().id(), e.department().id(), e.department().displayName()).toLowerCase(Locale.ROOT);
    }

    /** Lines containing every word (case-insensitive). Unreadable bytes are replaced rather than failing. */
    static List<LineHit> grep(Path file, List<String> words) {
        List<LineHit> out = new ArrayList<>();
        var decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Files.newInputStream(file), decoder))) {
            String line;
            int n = 0;
            while ((line = r.readLine()) != null && out.size() < MAX_LINES_PER_FILE) {
                n++;
                String lower = line.toLowerCase(Locale.ROOT);
                if (words.stream().allMatch(lower::contains)) {
                    String t = line.strip();
                    out.add(new LineHit(n, t.length() > 160 ? t.substring(0, 157) + "..." : t));
                }
            }
        } catch (IOException e) {
            // the file changed or vanished since the scan: no content hits
        }
        return out;
    }
}
