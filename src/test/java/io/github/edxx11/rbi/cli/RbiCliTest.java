package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.Rbi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Runs whole command lines, like a person would. */
class RbiCliTest {

    @TempDir
    Path dir;

    private String out;
    private String err;

    private int run(String... args) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ByteArrayOutputStream e = new ByteArrayOutputStream();
        int code = Rbi.run(List.of(args), new PrintStream(o, true, StandardCharsets.UTF_8), new PrintStream(e, true, StandardCharsets.UTF_8), false);
        out = o.toString(StandardCharsets.UTF_8);
        err = e.toString(StandardCharsets.UTF_8);
        return code;
    }

    @Test
    void helpAndVersion() {
        assertEquals(0, run());
        assertTrue(out.contains("Manufacturer of anything and everything"));
        assertEquals(0, run("help", "seed"));
        assertTrue(out.contains("Filters"));
        assertEquals(0, run("archive", "--help"));
        assertEquals(0, run("version"));
        assertTrue(out.startsWith("rbi " + Rbi.VERSION));
        assertFalse(out.contains("\u001b["), "no colour codes when colour is off");
    }

    @Test
    void mistakesExitWithCode2() {
        assertEquals(2, run("teleport"));
        assertEquals(2, run("seed"));
        assertEquals(2, run("seed", "fly"));
        assertEquals(2, run("seed", "structures", "1", "--radius", "abc"));
        assertEquals(2, run("seed", "structures", "1", "--type", "castle"));
        assertTrue(err.contains("Unknown structure"));
        assertEquals(2, run("archive", "list", "--root", dir.toString()));
        assertTrue(err.contains("rbi archive scan"));
    }

    @Test
    void seedCommands() {
        assertEquals(0, run("seed", "info", "Marshintine"));
        assertTrue(out.contains(Long.toString("Marshintine".hashCode())));
        assertEquals(0, run("seed", "structures", "12345", "--type", "village", "--radius", "1500", "--format", "csv"));
        assertTrue(out.startsWith("Structure,X,Z,Blocks,Chunk"));
        assertEquals(0, run("seed", "slime", "12345", "--radius", "64"));
        assertTrue(out.contains("+"));
        assertEquals(0, run("seed", "random", "--count", "3"));
        assertEquals(3, out.strip().lines().count());
        assertEquals(0, run("seed", "types", "--version", "1.20"));
        assertTrue(out.contains("not in 1.20"));
        assertEquals(0, run("seed", "search", "--require", "village:300", "--from", "0", "--to", "500", "--max", "2", "--format", "json"));
        assertTrue(out.trim().startsWith("["));
        Path svg = dir.resolve("map.svg");
        assertEquals(0, run("seed", "map", "12345", "--radius", "500", "--out", svg.toString()));
        assertTrue(assertDoesNotThrow(() -> Files.readString(svg)).startsWith("<svg"));
    }

    @Test
    void archiveWorkflow() throws Exception {
        Path root = dir.resolve("projects");
        Files.createDirectories(root.resolve("lua"));
        Files.writeString(root.resolve("lua/seed.lua"), "print('baa')\n");
        Files.writeString(root.resolve("notes.txt"), "remember the BaaBoost\n");
        String r = root.toString();
        assertEquals(0, run("archive", "scan", "--root", r));
        assertTrue(out.contains("2 added"));
        assertEquals(0, run("archive", "file", "lua/**", "--owner", "ow2", "--tag", "contraband", "--root", r));
        assertTrue(out.contains("OW2"));
        assertEquals(2, run("archive", "file", "lua/**", "--owner", "blackbaa", "--root", r));
        assertEquals(0, run("archive", "search", "baaboost", "--content", "--root", r));
        assertTrue(out.contains("notes.txt"));
        assertEquals(0, run("archive", "show", "lua/seed.lua", "--root", r));
        assertTrue(out.contains("contraband"));
        assertEquals(0, run("status", "--root", r));
        assertTrue(out.contains("QUARTERLY STATUS REPORT"));
        assertEquals(0, run("archive", "snapshot", "v1", "--root", r));
        assertEquals(0, run("archive", "snapshots", "--root", r));
        assertTrue(out.contains("v1"));
        Path report = dir.resolve("INDEX.md");
        assertEquals(0, run("archive", "report", "--out", report.toString(), "--root", r));
        assertTrue(Files.readString(report).contains("| Lua |"));
        Path crate = dir.resolve("c.crate.zip");
        assertEquals(0, run("crate", "pack", "--owner", "ow2", "--out", crate.toString(), "--root", r));
        assertEquals(0, run("crate", "peek", crate.toString()));
        assertTrue(out.contains("lua/seed.lua"));
        assertFalse(out.contains("notes.txt"));
        assertEquals(0, run("crate", "unpack", crate.toString(), "--to", dir.resolve("landed").toString()));
        assertTrue(Files.exists(dir.resolve("landed/lua/seed.lua")));
    }

    @Test
    void vaultWorkflow() {
        String v = dir.resolve("vault.json").toString();
        assertEquals(0, run("vault", "add", "12345", "--name", "Test world", "--tag", "farm", "--vault", v));
        assertEquals(0, run("vault", "list", "--vault", v, "--format", "csv"));
        assertTrue(out.contains("Test world"));
        assertEquals(0, run("vault", "tag", "12345", "quad,huts", "--vault", v));
        assertTrue(out.contains("farm, quad, huts"));
        assertEquals(0, run("vault", "find", "quad", "--vault", v));
        assertTrue(out.contains("12345"));
        assertEquals(2, run("vault", "show", "999", "--vault", v));
        assertEquals(0, run("vault", "remove", "12345", "--vault", v));
        List<String> after = new ArrayList<>();
        run("vault", "list", "--vault", v);
        after.add(out);
        assertTrue(after.getFirst().contains("empty"));
    }
}
