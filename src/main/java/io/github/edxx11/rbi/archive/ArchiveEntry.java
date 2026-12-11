package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * One file in the RBI archive: what it is (from the scan) and how it's filed (world, owner, department,
 * tags and notes).
 *
 * @param path        path relative to the archive root, with {@code /} separators
 * @param sha256      content hash
 * @param bytes       size
 * @param lines       line count, or -1 for binary files
 * @param language    file type
 * @param world       which RBI branch it belongs to (null when not filed yet)
 * @param owner       which Baa owns it (null when nobody has claimed it)
 * @param department  which department keeps it
 * @param tags        free-form lowercase labels
 * @param notes       anything worth remembering
 * @param handFiled   true once someone filed it by hand, so re-scans stop guessing its world and department
 * @param firstSeen   when it first appeared in a scan
 * @param lastChanged when its contents last changed
 */
public record ArchiveEntry(String path, String sha256, long bytes, long lines, String language, World world, Baa owner,
                           Department department, List<String> tags, String notes, boolean handFiled,
                           Instant firstSeen, Instant lastChanged) {

    public ArchiveEntry {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(department, "department");
        tags = cleanTags(tags);
        notes = notes == null ? "" : notes.strip();
        language = language == null ? "Unknown" : language;
        Objects.requireNonNull(firstSeen, "firstSeen");
        Objects.requireNonNull(lastChanged, "lastChanged");
    }

    public static List<String> cleanTags(List<String> tags) {
        if (tags == null) return List.of();
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String t : tags) {
            if (t == null) continue;
            String c = t.strip().toLowerCase(Locale.ROOT).replace(' ', '-');
            if (!c.isEmpty()) set.add(c);
        }
        return List.copyOf(set);
    }

    public boolean isText() {
        return lines >= 0;
    }

    public String fileName() {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    public String folder() {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    /** A copy with new scan results (contents changed); filing is kept. */
    public ArchiveEntry withContent(CatalogEntry scanned, Instant now) {
        boolean changed = !scanned.sha256().equals(sha256);
        return new ArchiveEntry(path, scanned.sha256(), scanned.bytes(), scanned.lines(), scanned.language(), world, owner,
                department, tags, notes, handFiled, firstSeen, changed ? now : lastChanged);
    }

    /** A copy at a new path (the file was moved or renamed); everything else is kept. */
    public ArchiveEntry movedTo(String newPath) {
        return new ArchiveEntry(newPath, sha256, bytes, lines, language, world, owner, department, tags, notes, handFiled,
                firstSeen, lastChanged);
    }

    /** A copy with new filing. Any argument left null keeps the current value. */
    public ArchiveEntry filed(World newWorld, Baa newOwner, Department newDept, List<String> addTags,
                              List<String> removeTags, String newNotes) {
        LinkedHashSet<String> t = new LinkedHashSet<>(tags);
        if (addTags != null) t.addAll(cleanTags(addTags));
        if (removeTags != null) cleanTags(removeTags).forEach(t::remove);
        return new ArchiveEntry(path, sha256, bytes, lines, language,
                newWorld != null ? newWorld : world, newOwner != null ? newOwner : owner,
                newDept != null ? newDept : department, List.copyOf(t), newNotes != null ? newNotes : notes,
                handFiled || newWorld != null || newDept != null, firstSeen, lastChanged);
    }

    /** A copy with world and department re-guessed (only used while it hasn't been filed by hand). */
    public ArchiveEntry autoFiled(Classifier.Filing f) {
        return new ArchiveEntry(path, sha256, bytes, lines, language, f.world(), owner, f.department(), tags, notes,
                false, firstSeen, lastChanged);
    }
}
