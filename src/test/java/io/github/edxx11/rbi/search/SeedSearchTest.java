package io.github.edxx11.rbi.search;

import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureLocator;
import io.github.edxx11.rbi.structure.StructureType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SeedSearchTest {

    private final SearchContext ctx = SearchContext.atOrigin(McVersion.NEWEST);

    @Test
    void filtersParse() {
        assertEquals(new Filter.StructureNear(StructureType.VILLAGE, 500, 1), FilterParser.parse("village:500"));
        assertEquals(new Filter.StructureNear(StructureType.VILLAGE, 1000, 3), FilterParser.parse(" Village:1000:3 "));
        assertEquals(new Filter.StructureAbsent(StructureType.RUINED_PORTAL, 300), FilterParser.parse("!ruined_portal:300"));
        assertEquals(new Filter.SlimeNear(64, 6), FilterParser.parse("slime:64:6"));
        assertEquals(new Filter.GroupNear(StructureType.SWAMP_HUT, 2000, 4, 128), FilterParser.parse("group:witch_hut:2000:4"));
        assertEquals(112, ((Filter.GroupNear) FilterParser.parse("group:monument:3000:2:112")).afkRadius());
        for (String bad : List.of("", "village", "village:abc", "castle:100", "slime:10", "group:hut:100:9", "village:-5", "a:b:c:d")) {
            assertThrows(IllegalArgumentException.class, () -> FilterParser.parse(bad), bad);
        }
    }

    @Test
    void filtersWrittenBackParseToTheSameThing() {
        for (String s : List.of("village:500", "village:1000:3", "!ruined_portal:300", "slime:64:6", "group:swamp_hut:2000:4")) {
            assertEquals(FilterParser.parse(s), FilterParser.parse(FilterParser.parse(s).describe()));
        }
    }

    @Test
    void everyMatchReallyMatches() {
        SeedSearch s = new SeedSearch(List.of(FilterParser.parse("village:250"), FilterParser.parse("slime:48:3")), ctx);
        SeedSearch.Result r = s.run(new SeedSource.Range(0, 3000), 5);
        assertFalse(r.matches().isEmpty());
        for (SeedSearch.Match m : r.matches()) {
            assertFalse(new StructureLocator(m.seed(), McVersion.NEWEST).around(StructureType.VILLAGE, 0, 0, 250).isEmpty());
            assertEquals(2, m.details().size());
        }
    }

    @Test
    void searchesAreRepeatableAndInOrder() {
        SeedSearch s = new SeedSearch(List.of(FilterParser.parse("swamp_hut:400")), ctx);
        SeedSearch.Result a = s.run(new SeedSource.Random(5000, 77L), 8);
        SeedSearch.Result b = s.run(new SeedSource.Random(5000, 77L), 8);
        assertEquals(a.matches(), b.matches());
        SeedSearch.Result range = s.run(new SeedSource.Range(-2000, 2000), 20);
        for (int i = 1; i < range.matches().size(); i++) assertTrue(range.matches().get(i).seed() > range.matches().get(i - 1).seed());
    }

    @Test
    void absentFilterRejectsSeedsWithTheStructure() {
        long seed = 12345L;
        boolean hasPortal = !new StructureLocator(seed, McVersion.NEWEST).around(StructureType.RUINED_PORTAL, 0, 0, 500).isEmpty();
        assertEquals(!hasPortal, new Filter.StructureAbsent(StructureType.RUINED_PORTAL, 500).test(seed, ctx).isPresent());
    }

    @Test
    void sourcesAreValidated() {
        assertThrows(IllegalArgumentException.class, () -> new SeedSource.Range(10, 5));
        assertThrows(IllegalArgumentException.class, () -> new SeedSource.Random(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new SeedSearch(List.of(), ctx));
        assertEquals(11, new SeedSource.Range(-5, 5).size());
    }
}
