package io.github.edxx11.rbi.ow2;

import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.lore.Baa;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class CrateTest {

    @TempDir
    Path dir;

    private ArchiveDb archive() throws IOException {
        Path root = dir.resolve("hq");
        Files.createDirectories(root.resolve("lua"));
        Files.writeString(root.resolve("lua/seed.lua"), "print('baa')\n");
        Files.writeString(root.resolve("readme.txt"), "hello");
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        db.file("lua/**", null, Baa.OW2, null, List.of("contraband"), null, null);
        return db;
    }

    @Test
    void packsPeeksAndUnpacksWithFiling() throws IOException {
        ArchiveDb db = archive();
        Path crate = dir.resolve("out/ship.crate.zip");
        Crate.Packed p = Crate.pack(db.root(), List.copyOf(db.entries()), crate, "Test shipment");
        assertEquals(2, p.files());
        Map<?, ?> m = Crate.manifest(crate);
        assertEquals("Test shipment", m.get("label"));
        assertTrue(m.toString().contains("contraband"));

        Path to = dir.resolve("unpacked");
        Crate.Unpacked u = Crate.unpack(crate, to, false);
        assertTrue(u.clean());
        assertEquals(2, u.written());
        assertEquals("print('baa')\n", Files.readString(to.resolve("lua/seed.lua")));
        Crate.Unpacked again = Crate.unpack(crate, to, false);
        assertEquals(2, again.skippedExisting().size());
        assertEquals(2, Crate.unpack(crate, to, true).written());
    }

    @Test
    void counterfeitAndEscapingFilesAreRefused() throws IOException {
        Path crate = dir.resolve("bad.crate.zip");
        String manifest = """
                {"format":"rbi-crate","label":"dodgy","files":[
                  {"path":"good.txt","sha256":"2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"},
                  {"path":"fake.txt","sha256":"0000000000000000000000000000000000000000000000000000000000000000"},
                  {"path":"../escape.txt","sha256":"2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"}]}
                """;
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(crate))) {
            put(z, "files/good.txt", "hello");
            put(z, "files/fake.txt", "not what the manifest says");
            put(z, "files/../escape.txt", "hello");
            put(z, "files/unlisted.txt", "hello");
            put(z, "rbi-crate.json", manifest);
        }
        Path to = dir.resolve("landing");
        Crate.Unpacked u = Crate.unpack(crate, to, false);
        assertEquals(1, u.written());
        assertEquals(List.of("fake.txt"), u.counterfeit());
        assertTrue(u.refused().contains("../escape.txt"));
        assertTrue(u.refused().contains("unlisted.txt"));
        assertFalse(Files.exists(dir.resolve("escape.txt")));
        assertFalse(Files.exists(to.resolve("fake.txt")));
        assertFalse(u.clean());
    }

    @Test
    void crateFilesStartWithTheirSignature() throws IOException {
        ArchiveDb db = archive();
        Path crate = Crate.withExtension(dir.resolve("ship"));
        assertEquals("ship.rbicrate", crate.getFileName().toString());
        Crate.pack(db.root(), List.copyOf(db.entries()), crate, "Signed");
        assertTrue(Crate.hasSignature(crate));
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(crate.toFile())) {
            ZipEntry first = z.entries().nextElement();
            assertEquals("mimetype", first.getName());
            assertEquals(ZipEntry.STORED, first.getMethod());
            assertEquals(Crate.MEDIA_TYPE, new String(z.getInputStream(first).readAllBytes(), StandardCharsets.US_ASCII));
            assertTrue(z.getComment().startsWith("RBI crate"));
        }
        assertEquals(2, Crate.manifest(crate).get("formatVersion") instanceof Number n ? n.intValue() : -1);
        assertEquals("other.zip", Crate.withExtension(dir.resolve("other.zip")).getFileName().toString());
    }

    @Test
    void olderCratesWithoutASignatureStillOpen() throws IOException {
        Path old = dir.resolve("old.crate.zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(old))) {
            put(z, "files/good.txt", "hello");
            put(z, "rbi-crate.json", "{\"format\":\"rbi-crate\",\"label\":\"old\",\"files\":[{\"path\":\"good.txt\",\"sha256\":\"2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824\"}]}");
        }
        assertFalse(Crate.hasSignature(old));
        assertEquals(1, Crate.unpack(old, dir.resolve("o"), false).written());
    }

    @Test
    void defaultDestinationIsBesideTheCrateAndNeverExisting() throws IOException {
        Path crate = dir.resolve("Harborlight.rbicrate");
        Files.writeString(crate, "x");
        assertEquals(dir.resolve("Harborlight").toAbsolutePath(), Crate.defaultDestination(crate));
        Files.createDirectories(dir.resolve("Harborlight"));
        assertEquals(dir.resolve("Harborlight (2)").toAbsolutePath(), Crate.defaultDestination(crate));
        assertEquals(dir.resolve("old").toAbsolutePath(), Crate.defaultDestination(dir.resolve("old.crate.zip")));
    }

    @Test
    void aPlainZipIsNotSigned() throws IOException {
        Path zip = dir.resolve("p.zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            put(z, "mimetype", Crate.MEDIA_TYPE);  // right name and text, but deflated: not the signature
        }
        assertFalse(Crate.hasSignature(zip));
        assertFalse(Crate.hasSignature(dir.resolve("missing.rbicrate")));
    }

    @Test
    void notACrate() throws IOException {
        Path zip = dir.resolve("plain.zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            put(z, "a.txt", "a");
        }
        assertThrows(IllegalArgumentException.class, () -> Crate.manifest(zip));
        assertThrows(IllegalArgumentException.class, () -> Crate.pack(dir, List.of(), dir.resolve("x.zip"), null));
    }

    private static void put(ZipOutputStream z, String name, String text) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        OutputStream o = z;
        o.write(text.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }
}
