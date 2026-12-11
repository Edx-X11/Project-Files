package io.github.edxx11.rbi.archive;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Indexes a folder: every file's type, size, line count and SHA-256 hash, with totals per language and a
 * list of files that are exact copies of each other. This is how the {@code archive/} folder's
 * {@code INDEX.md} is made.
 */
public final class FileCatalog {

    /** Folders that are never catalogued. */
    public static final Set<String> SKIPPED_FOLDERS = Set.of(".git", "target", "node_modules", ".idea", ".gradle",
            ".vscode", "build", "out", "__pycache__", ".settings", ".rbi");

    private FileCatalog() {
    }

    /** The result of a scan. */
    public record Catalog(Path root, List<CatalogEntry> entries) {
        public Catalog {
            entries = List.copyOf(entries);
        }

        public long totalBytes() {
            return entries.stream().mapToLong(CatalogEntry::bytes).sum();
        }

        public long totalLines() {
            return entries.stream().filter(CatalogEntry::isText).mapToLong(CatalogEntry::lines).sum();
        }

        /** Per language: files, lines, bytes; most files first. */
        public List<LanguageTotal> byLanguage() {
            Map<String, List<CatalogEntry>> groups = entries.stream().collect(Collectors.groupingBy(CatalogEntry::language));
            return groups.entrySet().stream()
                    .map(e -> new LanguageTotal(e.getKey(), e.getValue().size(),
                            e.getValue().stream().filter(CatalogEntry::isText).mapToLong(CatalogEntry::lines).sum(),
                            e.getValue().stream().mapToLong(CatalogEntry::bytes).sum()))
                    .sorted(Comparator.comparingInt(LanguageTotal::files).reversed().thenComparing(LanguageTotal::language))
                    .toList();
        }

        /** Groups of two or more files with identical contents. */
        public List<List<CatalogEntry>> duplicates() {
            Map<String, List<CatalogEntry>> byHash = new LinkedHashMap<>();
            for (CatalogEntry e : entries) {
                if (e.bytes() > 0) byHash.computeIfAbsent(e.sha256(), k -> new ArrayList<>()).add(e);
            }
            return byHash.values().stream().filter(l -> l.size() > 1).toList();
        }

        /** Entries grouped by folder, folders in order. */
        public Map<String, List<CatalogEntry>> byFolder() {
            return entries.stream().collect(Collectors.groupingBy(CatalogEntry::folder, TreeMap::new, Collectors.toList()));
        }
    }

    public record LanguageTotal(String language, int files, long lines, long bytes) {
    }

    /** Scans {@code root} (not following symbolic links). */
    public static Catalog scan(Path root) {
        if (!Files.isDirectory(root)) {
            throw new IllegalArgumentException(root + " isn't a folder.");
        }
        List<CatalogEntry> entries = new ArrayList<>();
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(root) && SKIPPED_FOLDERS.contains(dir.getFileName().toString())) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (attrs.isRegularFile()) {
                        entries.add(describe(root, file, attrs.size()));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    // unreadable files are left out rather than stopping the whole scan
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't scan " + root + ": " + e.getMessage(), e);
        }
        entries.sort(Comparator.comparing(CatalogEntry::path));
        return new Catalog(root, entries);
    }

    public static CatalogEntry describe(Path root, Path file, long size) throws IOException {
        String rel = root.relativize(file).toString().replace('\\', '/');
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing from this Java", e);
        }
        long lines = 0;
        boolean binary = false;
        boolean lastWasNewline = true;
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = Files.newInputStream(file)) {
            int n;
            long seen = 0;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
                for (int i = 0; i < n; i++) {
                    byte b = buf[i];
                    if (b == 0 && seen + i < 8192) binary = true;
                    if (b == '\n') lines++;
                }
                lastWasNewline = buf[n - 1] == '\n';
                seen += n;
            }
        }
        if (size > 0 && !lastWasNewline) {
            lines++; // last line without a newline at the end
        }
        return new CatalogEntry(rel, Language.of(file.getFileName().toString()), size, binary ? -1 : lines,
                HexFormat.of().formatHex(sha.digest()));
    }
}
