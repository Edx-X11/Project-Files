package io.github.edxx11.rbi.report;

import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.archive.ArchiveEntry;
import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StatusReportTest {

    @TempDir
    Path root;

    @Test
    void baaBucksAreFixedAndSimple() {
        ArchiveEntry text = new ArchiveEntry("a.java", "x", 100, 95, "Java", World.HQ, null, Department.RND, List.of(), "", false, Instant.EPOCH, Instant.EPOCH);
        ArchiveEntry bin = new ArchiveEntry("a.png", "y", 25 * 1024, -1, "Image", World.HQ, null, Department.WEB, List.of(), "", false, Instant.EPOCH, Instant.EPOCH);
        assertEquals(5 + 9, BaaBucks.value(text));
        assertEquals(5 + 2, BaaBucks.value(bin));
        assertEquals("1,234 BB", BaaBucks.format(1234));
    }

    @Test
    void totalsAddUp() throws Exception {
        Files.writeString(root.resolve("one.txt"), "1\n2\n3\n");
        Files.writeString(root.resolve("two.txt"), "1\n2\n3\n");
        Files.createDirectories(root.resolve("vrchat"));
        Files.writeString(root.resolve("vrchat/world.txt"), "harbour\n");
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.file("one.txt", null, Baa.REDBAA, null, null, null, null);
        StatusReport r = StatusReport.of(db);
        assertEquals(3, r.files());
        assertEquals(7, r.lines());
        assertEquals(2, r.unclaimed());
        assertEquals(1, r.duplicates());
        assertEquals(1, r.byOwner().get(Baa.REDBAA).files());
        assertEquals(1, r.byWorld().get(World.HARBORLIGHT_LOFT).files());
        assertEquals(r.value(), r.byWorld().values().stream().mapToLong(StatusReport.Line::value).sum());
        assertEquals(Math.round(r.value() * 0.13), r.ow2Cut());
        assertTrue(r.memo().stream().anyMatch(l -> l.contains("no owner")));
    }

    @Test
    void anEmptyArchiveStillReports() {
        StatusReport r = StatusReport.of(ArchiveDb.open(root));
        assertEquals(0, r.files());
        assertTrue(r.memo().get(1).contains("empty"));
    }
}
