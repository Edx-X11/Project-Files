package io.github.edxx11.rbi.archive;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.edxx11.rbi.util.AtomicFiles;

/** Stores file contents by SHA-256 under {@code .rbi/objects/ab/cdef...} and restores them. */
public final class SnapshotStore {

    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");

    private final Path root;
    private final Path objects;

    SnapshotStore(Path root, Path objects) {
        this.root = root;
        this.objects = objects;
    }

    /** What a snapshot stored. */
    public record Result(Snapshot snapshot, int newObjects, int reusedObjects, long bytesStored, List<String> missing) {
    }

    Path objectPath(String sha) {
        if (!HASH.matcher(sha).matches()) {
            throw new IllegalArgumentException("Not a SHA-256 hash: " + sha);
        }
        return objects.resolve(sha.substring(0, 2)).resolve(sha.substring(2));
    }

    Result take(String name, String note, Collection<String> paths, Instant now) {
        Map<String, String> files = new TreeMap<>();
        int fresh = 0;
        int reused = 0;
        long bytes = 0;
        List<String> missing = new ArrayList<>();
        try {
            Files.createDirectories(objects);
            for (String p : paths) {
                Path src = root.resolve(p);
                Path tmp = Files.createTempFile(objects, "in-", ".tmp");
                try {
                    String sha;
                    long size;
                    try (InputStream in = new DigestInputStream(Files.newInputStream(src), sha256());
                         OutputStream out = Files.newOutputStream(tmp)) {
                        size = in.transferTo(out);
                        sha = HexFormat.of().formatHex(((DigestInputStream) in).getMessageDigest().digest());
                    } catch (NoSuchFileException gone) {
                        missing.add(p);
                        continue;
                    }
                    Path dest = objectPath(sha);
                    if (Files.exists(dest)) {
                        reused++;
                    } else {
                        Files.createDirectories(dest.getParent());
                        AtomicFiles.move(tmp, dest);
                        fresh++;
                        bytes += size;
                    }
                    files.put(p, sha);
                } finally {
                    Files.deleteIfExists(tmp);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Snapshot failed: " + e.getMessage(), e);
        }
        return new Result(new Snapshot(name, now, note, files), fresh, reused, bytes, missing);
    }

    int restore(Snapshot s, Path target, boolean overwrite) {
        Path dest = target.toAbsolutePath().normalize();
        try {
            if (Files.exists(dest) && !overwrite) {
                try (Stream<Path> list = Files.list(dest)) {
                    if (list.findAny().isPresent()) {
                        throw new IllegalArgumentException(dest + " isn't empty. Pick a new folder, or add --overwrite.");
                    }
                }
            }
            List<String> problems = new ArrayList<>();
            int written = 0;
            for (Map.Entry<String, String> e : s.files().entrySet()) {
                Path out = dest.resolve(e.getKey()).normalize();
                if (!out.startsWith(dest)) {
                    problems.add(e.getKey() + " (path leaves the folder; skipped)");
                    continue;
                }
                Path obj = objectPath(e.getValue());
                if (!Files.exists(obj)) {
                    problems.add(e.getKey() + " (stored copy is missing)");
                    continue;
                }
                Files.createDirectories(out.getParent());
                Path tmp = Files.createTempFile(out.getParent(), ".restore-", ".tmp");
                try {
                    String sha;
                    try (InputStream in = new DigestInputStream(Files.newInputStream(obj), sha256());
                         OutputStream o = Files.newOutputStream(tmp)) {
                        in.transferTo(o);
                        sha = HexFormat.of().formatHex(((DigestInputStream) in).getMessageDigest().digest());
                    }
                    if (!sha.equals(e.getValue())) {
                        problems.add(e.getKey() + " (stored copy is damaged)");
                        continue;
                    }
                    AtomicFiles.move(tmp, out);
                    written++;
                } finally {
                    Files.deleteIfExists(tmp);
                }
            }
            if (!problems.isEmpty()) {
                throw new IllegalStateException("Restored " + written + " files, but " + problems.size() + " couldn't be: "
                        + String.join("; ", problems.subList(0, Math.min(5, problems.size())))
                        + (problems.size() > 5 ? "; ..." : ""));
            }
            return written;
        } catch (IOException e) {
            throw new UncheckedIOException("Restore failed: " + e.getMessage(), e);
        }
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
