package io.github.edxx11.rbi.update;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class UpdaterTest {

    @TempDir
    Path dir;

    @Test
    void versionsCompareNumerically() {
        assertTrue(Version.parse("v2.1.10").newerThan(Version.parse("2.1.9")));
        assertTrue(Version.parse("2.1.0").newerThan(Version.parse("2.1-dev")));
        assertFalse(Version.parse("2.1").newerThan(Version.parse("2.1.0")));
        assertTrue(Version.parse("3").newerThan(Version.parse("2.99.99")));
        assertTrue(Version.parse("2.1-dev").dev());
        assertFalse(Version.parse("v2.1.4").dev());
    }

    @Test
    void parsesAReleaseAndIgnoresOnesWithoutTheJar() {
        String json = """
                {"tag_name":"v2.1.7","html_url":"https://example.org/r","published_at":"2026-12-11T07:00:00Z","draft":false,"prerelease":false,
                 "assets":[{"name":"rbi.jar","browser_download_url":"https://example.org/rbi.jar"},
                           {"name":"rbi.jar.sha256","browser_download_url":"https://example.org/rbi.jar.sha256"}]}
                """;
        Release r = Updater.parse(json).orElseThrow();
        assertEquals("v2.1.7", r.tag());
        assertEquals(Version.parse("2.1.7"), r.version());
        assertTrue(Updater.parse("{\"tag_name\":\"v1\",\"assets\":[]}").isEmpty());
        assertTrue(Updater.parse(json.replace("\"prerelease\":false", "\"prerelease\":true")).isEmpty());
    }

    private static byte[] jar(String marker) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            z.putNextEntry(new ZipEntry(Updater.MAIN_CLASS_ENTRY));
            z.write(marker.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return b.toByteArray();
    }

    /** A fake GitHub: the release JSON, the jar and its checksum. */
    private HttpServer github(byte[] jarBytes, String checksum) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + s.getAddress().getPort();
        Map<String, byte[]> files = new HashMap<>();
        files.put("/repos/o/r/releases/latest", ("{\"tag_name\":\"v9.0.1\",\"assets\":[{\"name\":\"rbi.jar\",\"browser_download_url\":\"" + base
                + "/dl/rbi.jar\"},{\"name\":\"rbi.jar.sha256\",\"browser_download_url\":\"" + base + "/dl/rbi.jar.sha256\"}]}").getBytes(StandardCharsets.UTF_8));
        files.put("/dl/rbi.jar", jarBytes);
        files.put("/dl/rbi.jar.sha256", (checksum + "  rbi.jar\n").getBytes(StandardCharsets.UTF_8));
        s.createContext("/", ex -> {
            byte[] body = files.get(ex.getRequestURI().getPath());
            ex.sendResponseHeaders(body == null ? 404 : 200, body == null ? -1 : body.length);
            if (body != null) ex.getResponseBody().write(body);
            ex.close();
        });
        s.start();
        return s;
    }

    private Updater updater(HttpServer s) {
        return new Updater(URI.create("http://127.0.0.1:" + s.getAddress().getPort() + "/"), "o/r", Duration.ofSeconds(5), "1.0.0");
    }

    @Test
    void installsAVerifiedJarAndKeepsTheOldOne() throws Exception {
        byte[] fresh = jar("new");
        Path tmp = dir.resolve("probe.bin");
        Files.write(tmp, fresh);
        HttpServer s = github(fresh, Updater.sha256(tmp));
        try {
            Path target = dir.resolve("rbi.jar");
            Files.write(target, jar("old"));
            Updater u = updater(s);
            Release r = u.latest().orElseThrow();
            assertEquals("v9.0.1", r.tag());
            assertEquals(Updater.Outcome.REPLACED, u.install(r, target));
            assertArrayEquals(fresh, Files.readAllBytes(target));
            assertTrue(Files.exists(dir.resolve("rbi.jar.old")));
            assertFalse(Files.exists(dir.resolve("rbi.jar.download")));
        } finally {
            s.stop(0);
        }
    }

    @Test
    void refusesADownloadThatDoesNotMatchTheChecksum() throws Exception {
        HttpServer s = github(jar("tampered"), "0".repeat(64));
        try {
            Path target = dir.resolve("rbi.jar");
            byte[] before = jar("old");
            Files.write(target, before);
            Updater u = updater(s);
            IOException e = assertThrows(IOException.class, () -> u.install(u.latest().orElseThrow(), target));
            assertTrue(e.getMessage().contains("checksum"), e.getMessage());
            assertArrayEquals(before, Files.readAllBytes(target));
            assertFalse(Files.exists(dir.resolve("rbi.jar.download")));
        } finally {
            s.stop(0);
        }
    }

    @Test
    void refusesSomethingThatIsNotAnRbiJar() throws Exception {
        byte[] notRbi = "just text".getBytes(StandardCharsets.UTF_8);
        Path tmp = dir.resolve("probe.bin");
        Files.write(tmp, notRbi);
        HttpServer s = github(notRbi, Updater.sha256(tmp));
        try {
            Path target = dir.resolve("rbi.jar");
            Files.write(target, jar("old"));
            Updater u = updater(s);
            assertThrows(IOException.class, () -> u.install(u.latest().orElseThrow(), target));
        } finally {
            s.stop(0);
        }
    }

    @Test
    void noticeComesFromTheDailyCache() {
        UpdateNotice n = new UpdateNotice(dir.resolve("update-check.json"), Version.parse("2.1.3"));
        Instant now = Instant.parse("2026-12-11T08:00:00Z");
        assertTrue(n.due(now));
        assertTrue(n.pending().isEmpty());
        n.record(now, "v2.1.5");
        assertFalse(n.due(now.plus(Duration.ofHours(23))));
        assertTrue(n.due(now.plus(Duration.ofHours(25))));
        assertEquals("v2.1.5", n.pending().orElseThrow());
        n.record(now, "v2.1.3");
        assertTrue(n.pending().isEmpty());
        assertFalse(UpdateNotice.allowed(Map.of("CI", "true"), Version.parse("2.1.3")));
        assertFalse(UpdateNotice.allowed(Map.of(), Version.parse("2.1-dev")));
        assertTrue(UpdateNotice.allowed(Map.of(), Version.parse("2.1.3")));
    }
}
