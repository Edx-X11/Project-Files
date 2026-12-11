package io.github.edxx11.rbi.cli;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ArgsAndTableTest {

    private static Args parse(String... words) {
        return Args.parse(List.of(words), Set.of("radius", "near", "type", "require"), Set.of("tp"));
    }

    @Test
    void parsesOptionsFlagsAndNegativeNumbers() {
        Args a = parse("-123", "--radius", "500", "--near=-10,20", "--tp", "--type", "village,igloo", "--type", "hut");
        assertEquals(List.of("-123"), a.positional());
        assertEquals(500, a.intOption("radius", 0, 0, 1000));
        assertArrayEquals(new int[]{-10, 20}, a.point("near"));
        assertTrue(a.flag("tp"));
        assertEquals(List.of("village", "igloo", "hut"), a.list("type"));
    }

    @Test
    void repeatedRequiresAreKeptWhole() {
        Args a = parse("--require", "village:500", "--require", "group:swamp_hut:2000:4");
        assertEquals(List.of("village:500", "group:swamp_hut:2000:4"), a.all("require"));
    }

    @Test
    void mistakesGiveClearErrors() {
        assertThrows(UsageException.class, () -> parse("--nope"));
        assertThrows(UsageException.class, () -> parse("--radius"));
        assertThrows(UsageException.class, () -> parse("--tp=yes"));
        assertThrows(UsageException.class, () -> parse("-x"));
        assertThrows(UsageException.class, () -> parse("--radius", "lots").intOption("radius", 1, 0, 10));
        assertThrows(UsageException.class, () -> parse("--radius", "50").intOption("radius", 1, 0, 10));
        assertThrows(UsageException.class, () -> parse("--near", "1").point("near"));
        assertThrows(UsageException.class, () -> parse("--near", "1,99999999999").point("near"));
        assertThrows(UsageException.class, () -> parse("a", "b").maxPositional(1));
    }

    @Test
    void csvIsQuotedAndSafeForSpreadsheets() {
        Table t = new Table(List.of("Name", "Notes"), List.of(List.of("=cmd()", "a, \"b\""), List.of("+1", "line\nbreak")));
        String csv = t.csv();
        assertTrue(csv.contains("'=cmd()"));
        assertTrue(csv.contains("\"a, \"\"b\"\"\""));
        assertTrue(csv.contains("'+1"));
        assertTrue(csv.contains("\"line\nbreak\""));
    }

    @Test
    void jsonAndMarkdown() {
        Table t = new Table(List.of("Block X", "Name|odd"), List.of(List.of("10", "a|b")), 0);
        assertTrue(t.json().contains("\"blockX\": \"10\""));
        assertTrue(t.markdown().contains("a\\|b"));
        assertTrue(t.markdown().contains("---: |"));
        assertEquals(Table.Format.MARKDOWN, Table.Format.parse("md"));
        assertThrows(UsageException.class, () -> Table.Format.parse("xml"));
    }
}
