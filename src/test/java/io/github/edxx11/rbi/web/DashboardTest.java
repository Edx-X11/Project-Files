package io.github.edxx11.rbi.web;

import io.github.edxx11.rbi.archive.ArchiveDb;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DashboardTest {

    @TempDir
    Path root;

    @Test
    void servesReadOnlyEscapedPages() throws Exception {
        Files.writeString(root.resolve("notes.txt"), "hi");
        Files.writeString(root.resolve("seeds.md"), "village near spawn\n");
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.file("notes.txt", null, null, null, java.util.List.of("<img src=x>"), null, "<script>alert(1)</script>");
        db.save();
        Dashboard d = new Dashboard(root, "127.0.0.1", 0);
        d.start();
        try {
            HttpClient http = HttpClient.newHttpClient();
            String base = "http://127.0.0.1:" + d.port();
            HttpResponse<String> home = http.send(HttpRequest.newBuilder(URI.create(base + "/")).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, home.statusCode());
            assertTrue(home.body().contains("Manufacturer of anything and everything"));
            assertTrue(home.headers().firstValue("Content-Security-Policy").orElse("").contains("default-src 'none'"));

            HttpResponse<String> files = http.send(HttpRequest.newBuilder(URI.create(base + "/files")).build(), HttpResponse.BodyHandlers.ofString());
            assertFalse(files.body().contains("<script>alert"), "notes are escaped");
            assertFalse(files.body().contains("<img src=x>"), "tags are escaped");
            assertTrue(files.body().contains("&lt;script&gt;"));

            HttpResponse<String> search = http.send(HttpRequest.newBuilder(URI.create(base + "/files?q=village&content=1")).build(), HttpResponse.BodyHandlers.ofString());
            assertTrue(search.body().contains("seeds.md"));

            HttpResponse<String> survey = http.send(HttpRequest.newBuilder(URI.create(base + "/survey?seed=12345&radius=300")).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, survey.statusCode());
            assertTrue(survey.body().contains("data:image/svg+xml;base64,"));

            assertEquals(400, http.send(HttpRequest.newBuilder(URI.create(base + "/files?world=atlantis")).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(404, http.send(HttpRequest.newBuilder(URI.create(base + "/admin")).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(405, http.send(HttpRequest.newBuilder(URI.create(base + "/")).POST(HttpRequest.BodyPublishers.ofString("x")).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode());
        } finally {
            d.stop();
        }
    }

    @Test
    void escapesHtml() {
        assertEquals("&lt;a href=&quot;x&quot;&gt;&amp;&#39;", Dashboard.esc("<a href=\"x\">&'"));
    }
}
