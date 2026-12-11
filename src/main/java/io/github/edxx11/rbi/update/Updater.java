package io.github.edxx11.rbi.update;

import io.github.edxx11.rbi.util.Json;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipFile;

/**
 * Finds the newest release on GitHub, downloads {@code rbi.jar}, checks it against the release's
 * {@code rbi.jar.sha256}, and puts it in place of the running jar.
 *
 * <p>On Windows a running jar can't be replaced, so the new one is left next to it as {@code rbi.jar.next};
 * the {@code rbi.cmd} launcher swaps it in the next time it starts.
 */
public final class Updater {

    public static final String REPO = "Edx-X11/Project-Files";
    public static final URI GITHUB_API = URI.create("https://api.github.com/");
    /** The updated jar must contain this, so a wrong file can never replace rbi. */
    static final String MAIN_CLASS_ENTRY = "io/github/edxx11/rbi/Rbi.class";
    static final long MAX_JAR_BYTES = 64L * 1024 * 1024;

    private final URI api;
    private final String repo;
    private final HttpClient http;
    private final String userAgent;

    public Updater(URI api, String repo, Duration timeout, String currentVersion) {
        this.api = api;
        this.repo = repo;
        this.http = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NORMAL).build();
        this.userAgent = "rbi/" + currentVersion + " (+https://github.com/" + REPO + ")";
    }

    public static Updater github(String currentVersion) {
        return new Updater(GITHUB_API, REPO, Duration.ofSeconds(6), currentVersion);
    }

    /** The newest published release, if the repository has one with an {@code rbi.jar}. */
    public Optional<Release> latest() throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(api.resolve("repos/" + repo + "/releases/latest"))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", userAgent)
                .GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() == 404) return Optional.empty();
        if (res.statusCode() != 200) {
            throw new IOException("GitHub answered " + res.statusCode() + (res.statusCode() == 403 ? " (rate limit? try again in an hour)" : ""));
        }
        return parse(res.body());
    }

    static Optional<Release> parse(String json) {
        if (!(Json.parse(json) instanceof Map<?, ?> m)) return Optional.empty();
        if (Boolean.TRUE.equals(m.get("draft")) || Boolean.TRUE.equals(m.get("prerelease"))) return Optional.empty();
        String tag = Json.str(m, "tag_name", "");
        URI jar = null, sum = null;
        if (m.get("assets") instanceof List<?> assets) {
            for (Object o : assets) {
                if (!(o instanceof Map<?, ?> a)) continue;
                String name = Json.str(a, "name", "");
                String url = Json.str(a, "browser_download_url", "");
                if (url.isEmpty()) continue;
                if (name.equals("rbi.jar")) jar = URI.create(url);
                if (name.equals("rbi.jar.sha256")) sum = URI.create(url);
            }
        }
        if (tag.isEmpty() || jar == null || sum == null) return Optional.empty();
        Instant at = null;
        try {
            at = Instant.parse(Json.str(m, "published_at", ""));
        } catch (RuntimeException ignored) {
            // no date is fine
        }
        String page = Json.str(m, "html_url", "https://github.com/" + REPO + "/releases");
        return Optional.of(new Release(Version.parse(tag), tag, jar, sum, URI.create(page), at));
    }

    /** What {@link #install} did. */
    public enum Outcome { REPLACED, STAGED }

    /**
     * Downloads the release's jar, verifies it and installs it over {@code target}. The old jar is kept as
     * {@code rbi.jar.old} until the next successful update.
     */
    public Outcome install(Release r, Path target) throws IOException, InterruptedException {
        Path dir = target.toAbsolutePath().getParent();
        String expected = expectedSha(r.checksum());
        Path part = dir.resolve(target.getFileName() + ".download");
        try {
            download(r.jar(), part);
            String actual = sha256(part);
            if (!actual.equalsIgnoreCase(expected)) {
                throw new IOException("The download doesn't match the release's checksum (expected " + expected + ", got " + actual + "). Nothing was changed.");
            }
            try (ZipFile z = new ZipFile(part.toFile())) {
                if (z.getEntry(MAIN_CLASS_ENTRY) == null) throw new IOException("The download isn't an rbi jar. Nothing was changed.");
            }
            Path old = dir.resolve(target.getFileName() + ".old");
            try {
                if (Files.exists(target)) Files.copy(target, old, StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return Outcome.REPLACED;
            } catch (IOException locked) {
                // Windows keeps the running jar locked: leave it for the launcher to swap in.
                Files.move(part, dir.resolve(target.getFileName() + ".next"), StandardCopyOption.REPLACE_EXISTING);
                return Outcome.STAGED;
            }
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private String expectedSha(URI checksum) throws IOException, InterruptedException {
        HttpResponse<String> res = http.send(get(checksum), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() != 200) throw new IOException("Couldn't fetch the checksum (" + res.statusCode() + ").");
        String first = res.body().strip().split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (!first.matches("[0-9a-f]{64}")) throw new IOException("The release's checksum file isn't a SHA-256.");
        return first;
    }

    private void download(URI uri, Path to) throws IOException, InterruptedException {
        HttpResponse<InputStream> res = http.send(get(uri), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body()) {
            if (res.statusCode() != 200) throw new IOException("Download failed (" + res.statusCode() + ").");
            long n = 0;
            byte[] buf = new byte[64 * 1024];
            try (var out = Files.newOutputStream(to)) {
                int r;
                while ((r = in.read(buf)) > 0) {
                    n += r;
                    if (n > MAX_JAR_BYTES) throw new IOException("The download is far bigger than rbi should be. Stopped.");
                    out.write(buf, 0, r);
                }
            }
        }
    }

    private HttpRequest get(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(2)).header("User-Agent", userAgent).GET().build();
    }

    public static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The jar this program is running from, if it is running from a jar. */
    public static Optional<Path> runningJar() {
        try {
            Path p = Path.of(Updater.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return p.toString().endsWith(".jar") && Files.isRegularFile(p) ? Optional.of(p) : Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
