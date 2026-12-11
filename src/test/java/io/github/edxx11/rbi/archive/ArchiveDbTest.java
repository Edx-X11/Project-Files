package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ArchiveDbTest {

    @TempDir
    Path root;

    private void write(String path, String text) throws IOException {
        Path p = root.resolve(path);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }

    @BeforeEach
    void files() throws IOException {
        write("src/main/java/Seed.java", "class Seed {\n  long seed = 1;\n}\n");
        write("archive/c/firewall.c", "int main(){return 0;}\n");
        write("vrchat/harborlight/Board.cs", "// udon\nclass Board {}\n");
        write("web/index.html", "<h1>BaaBoost</h1>\n");
        write("copy1.txt", "same contents");
        write("copy2.txt", "same contents");
        write(".git/HEAD", "ignored");
    }

    @Test
    void firstScanFilesEverythingAutomatically() {
        ArchiveDb db = ArchiveDb.open(root);
        ArchiveDb.ScanReport r = db.scan(false);
        assertEquals(6, r.added().size());
        assertTrue(db.get(".git/HEAD").isEmpty(), ".git is never archived");
        ArchiveEntry fw = db.get("archive/c/firewall.c").orElseThrow();
        assertEquals("C", fw.language());
        assertEquals(Department.ARCHIVE, fw.department());
        assertEquals(World.HARBORLIGHT_LOFT, db.get("vrchat/harborlight/Board.cs").orElseThrow().world());
        assertEquals(Department.WEB, db.get("web/index.html").orElseThrow().department());
        assertEquals(3, db.get("src/main/java/Seed.java").orElseThrow().lines());
        assertFalse(fw.handFiled());
    }

    @Test
    void savesAndReopens() {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.file("src/**", World.MARSHINTINE, Baa.REDBAA, null, List.of("core"), null, "the main code");
        db.save();
        assertTrue(ArchiveDb.exists(root));
        assertTrue(Files.exists(root.resolve(".rbi/.gitignore")));
        ArchiveDb again = ArchiveDb.open(root);
        ArchiveEntry e = again.get("src/main/java/Seed.java").orElseThrow();
        assertEquals(Baa.REDBAA, e.owner());
        assertEquals(List.of("core"), e.tags());
        assertEquals("the main code", e.notes());
        assertTrue(e.handFiled());
        assertTrue(again.lastScan().isPresent());
    }

    @Test
    void rescansReportChangesMovesAndRemovals() throws IOException {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.file("archive/c/firewall.c", null, Baa.BLUEBAA, Department.INFRA, null, null, null);
        write("web/index.html", "<h1>BaaBoost 2</h1>\n");
        Files.move(root.resolve("archive/c/firewall.c"), root.resolve("archive/c/fw.c"));
        Files.delete(root.resolve("copy2.txt"));
        write("new.md", "# hi\n");

        ArchiveDb.ScanReport r = db.scan(false);
        assertEquals(List.of("new.md"), r.added());
        assertEquals(List.of("web/index.html"), r.changed());
        assertEquals(List.of("copy2.txt"), r.removed());
        assertEquals("archive/c/fw.c", r.moved().get("archive/c/firewall.c"));
        ArchiveEntry moved = db.get("archive/c/fw.c").orElseThrow();
        assertEquals(Baa.BLUEBAA, moved.owner(), "filing follows a moved file");
        assertEquals(Department.INFRA, moved.department(), "hand filing isn't guessed again");
        assertTrue(db.scan(false).isEmpty());
    }

    @Test
    void dryRunChangesNothing() throws IOException {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        write("extra.txt", "x");
        assertEquals(1, db.scan(true).added().size());
        assertTrue(db.get("extra.txt").isEmpty());
    }

    @Test
    void findsDuplicates() {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        List<List<ArchiveEntry>> d = db.duplicates();
        assertEquals(1, d.size());
        assertEquals(List.of("copy1.txt", "copy2.txt"), d.getFirst().stream().map(ArchiveEntry::path).toList());
    }

    @Test
    void searchMatchesFilingAndContents() {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.file("web/**", null, Baa.PINKBAA, null, List.of("poster"), null, null);
        assertEquals(1, db.search(new ArchiveQuery("poster", null, null, null, null, null, false, 100)).size());
        assertEquals(1, db.search(new ArchiveQuery(null, null, Baa.PINKBAA, null, null, null, false, 100)).size());
        assertTrue(db.search(new ArchiveQuery("baaboost", null, null, null, null, null, false, 100)).isEmpty(),
                "without --content only names and filing are searched");
        List<ArchiveQuery.Hit> inside = db.search(new ArchiveQuery("baaboost", null, null, null, null, null, true, 100));
        assertEquals(1, inside.size());
        assertEquals(1, inside.getFirst().lines().getFirst().number());
        assertEquals(1, db.search(new ArchiveQuery(null, null, null, null, "c", null, false, 100)).size());
        assertEquals(2, db.search(new ArchiveQuery(null, null, null, null, null, null, false, 2)).size(), "limit");
    }

    @Test
    void globsAndFoldersMatch() {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        assertEquals(1, db.match("archive/c").size());
        assertEquals(1, db.match("archive/c/").size());
        assertEquals(2, db.match("copy*.txt").size());
        assertEquals(1, db.match("./web/index.html").size());
        assertThrows(IllegalArgumentException.class, () -> db.file("nowhere/**", World.HQ, null, null, null, null, null));
    }

    @Test
    void snapshotsRestoreExactContents() throws IOException {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        SnapshotStore.Result r = db.takeSnapshot("v1", "first");
        assertEquals(6, r.snapshot().files().size());
        assertEquals(5, r.newObjects(), "identical files are stored once");
        assertThrows(IllegalArgumentException.class, () -> db.takeSnapshot("v1", ""));
        assertThrows(IllegalArgumentException.class, () -> db.takeSnapshot("../evil", ""));

        write("web/index.html", "changed");
        db.scan(false);
        Snapshot.Diff d = db.diff("v1", null);
        assertEquals(List.of("web/index.html"), d.changed());

        Path out = root.getParent().resolve(root.getFileName() + "-restored");
        assertEquals(6, db.restore("v1", out, false));
        assertEquals("<h1>BaaBoost</h1>\n", Files.readString(out.resolve("web/index.html")));
        assertThrows(IllegalArgumentException.class, () -> db.restore("v1", out, false), "won't write into a folder that isn't empty");
        assertEquals(6, db.restore("v1", out, true));

        db.save();
        assertEquals(1, ArchiveDb.open(root).snapshots().size());
    }

    @Test
    void aDamagedSnapshotObjectIsNoticed() throws IOException {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        SnapshotStore.Result r = db.takeSnapshot("v1", "");
        String sha = r.snapshot().files().get("web/index.html");
        Path obj = root.resolve(".rbi/objects").resolve(sha.substring(0, 2)).resolve(sha.substring(2));
        Files.writeString(obj, "tampered");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> db.restore("v1", root.getParent().resolve(root.getFileName() + "-r2"), false));
        assertTrue(e.getMessage().contains("damaged"));
    }

    @Test
    void aDamagedIndexIsReportedNotOverwritten() throws IOException {
        Files.createDirectories(root.resolve(".rbi"));
        Files.writeString(root.resolve(".rbi/archive.json"), "{oops");
        assertThrows(IllegalStateException.class, () -> ArchiveDb.open(root));
        assertEquals("{oops", Files.readString(root.resolve(".rbi/archive.json")));
    }

    @Test
    void findsTheRootFromASubfolder() {
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.save();
        assertEquals(root.toAbsolutePath().normalize(), ArchiveDb.findRoot(root.resolve("src/main")).orElseThrow());
    }
}
