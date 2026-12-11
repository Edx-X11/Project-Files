package io.github.edxx11.rbi.update;

import io.github.edxx11.rbi.util.AtomicFiles;
import io.github.edxx11.rbi.util.Json;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The once-a-day "a new version is out" line. Reading the answer is instant (it comes from a small cache
 * file); refreshing the cache happens in the background at most once a day, never in CI, and never when
 * {@code RBI_NO_UPDATE_CHECK} is set. Updating itself is always a deliberate {@code rbi update}.
 */
public final class UpdateNotice {

    static final Duration EVERY = Duration.ofHours(24);
    private final Path cache;
    private final Version current;

    public UpdateNotice(Path cache, Version current) {
        this.cache = cache;
        this.current = current;
    }

    public static Path defaultCache() {
        String home = System.getenv("RBI_HOME");
        Path base = home != null && !home.isBlank() ? Path.of(home) : Path.of(System.getProperty("user.home"), ".rbi");
        return base.resolve("update-check.json");
    }

    /** Whether background checks are allowed here at all. */
    public static boolean allowed(Map<String, String> env, Version current) {
        if (current.dev()) return false;
        if (env.containsKey("RBI_NO_UPDATE_CHECK") || env.containsKey("CI") || env.containsKey("GITHUB_ACTIONS")) return false;
        return true;
    }

    /** The newer version recorded by the last check, if there is one. */
    public Optional<String> pending() {
        Map<?, ?> m = read();
        String latest = Json.str(m, "latest", "");
        if (latest.isEmpty()) return Optional.empty();
        return Version.parse(latest).newerThan(current) ? Optional.of(latest) : Optional.empty();
    }

    public boolean due(Instant now) {
        Map<?, ?> m = read();
        try {
            return Instant.parse(Json.str(m, "checked", "")).plus(EVERY).isBefore(now);
        } catch (RuntimeException e) {
            return true;
        }
    }

    public void record(Instant now, String latest) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("checked", now.toString());
        m.put("latest", latest);
        try {
            Files.createDirectories(cache.getParent());
            AtomicFiles.writeString(cache, Json.write(m), false);
        } catch (Exception ignored) {
            // a read-only home folder just means no notice
        }
    }

    /** Starts a background refresh if one is due. The thread is a daemon: it never delays exit. */
    public Thread refreshInBackground(Updater updater) {
        Thread t = Thread.ofVirtual().unstarted(() -> {
            Instant now = Instant.now();
            try {
                updater.latest().ifPresentOrElse(r -> record(now, r.tag()), () -> record(now, ""));
            } catch (Exception e) {
                record(now, Json.str(read(), "latest", ""));
            }
        });
        t.start();
        return t;
    }

    private Map<?, ?> read() {
        try {
            if (Files.isRegularFile(cache) && Files.size(cache) < 4096 && Json.parse(Files.readString(cache)) instanceof Map<?, ?> m) return m;
        } catch (Exception ignored) {
            // treat a broken cache as empty
        }
        return Map.of();
    }
}
