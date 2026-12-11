package io.github.edxx11.rbi.structure;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StructureLocatorTest {

    private final StructureLocator loc = new StructureLocator(12345L, McVersion.NEWEST);

    @Test
    void resultsAreInsideTheRadiusAndNearestFirst() {
        List<StructureAttempt> list = loc.around(StructureType.VILLAGE, 100, -300, 3000);
        assertFalse(list.isEmpty());
        double last = -1;
        for (StructureAttempt a : list) {
            assertTrue(a.distance() <= 3000);
            assertTrue(a.distance() >= last);
            assertEquals(a.chunk().distanceTo(100, -300), a.distance(), 1e-9);
            last = a.distance();
        }
    }

    @Test
    void nearestIsTheFirstResultOfAWideSearch() {
        StructureAttempt n = loc.nearest(StructureType.SWAMP_HUT, 0, 0, 10_000).orElseThrow();
        assertEquals(loc.around(StructureType.SWAMP_HUT, 0, 0, 5000).getFirst(), n);
    }

    @Test
    void aBiggerRadiusFindsEverythingASmallerOneDid() {
        List<StructureAttempt> small = loc.around(StructureType.RUINED_PORTAL, 0, 0, 800);
        List<StructureAttempt> big = loc.around(StructureType.RUINED_PORTAL, 0, 0, 1600);
        assertTrue(big.containsAll(small));
    }

    @Test
    void structuresMissingFromAVersionAreNotFound() {
        StructureLocator old = new StructureLocator(1L, McVersion.parse("1.20.4"));
        assertTrue(old.around(StructureType.TRIAL_CHAMBERS, 0, 0, 5000).isEmpty());
        assertTrue(old.nearest(StructureType.TRIAL_CHAMBERS, 0, 0, 5000).isEmpty());
        assertFalse(old.around(StructureType.TRAIL_RUINS, 0, 0, 5000).isEmpty());
    }

    @Test
    void radiusIsChecked() {
        assertThrows(IllegalArgumentException.class, () -> loc.around(StructureType.VILLAGE, 0, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> loc.around(StructureType.VILLAGE, 0, 0, StructureLocator.MAX_RADIUS + 1));
    }

    @Test
    void severalTypesAreMergedInDistanceOrder() {
        List<StructureAttempt> mixed = loc.around(List.of(StructureType.VILLAGE, StructureType.IGLOO), 0, 0, 2000);
        assertEquals(loc.count(StructureType.VILLAGE, 0, 0, 2000) + loc.count(StructureType.IGLOO, 0, 0, 2000), mixed.size());
        for (int i = 1; i < mixed.size(); i++) assertTrue(mixed.get(i).distance() >= mixed.get(i - 1).distance());
    }

    @Test
    void teleportCommandUsesBlockCoordinates() {
        StructureAttempt a = new StructureAttempt(StructureType.VILLAGE, new ChunkPos(-3, 5), 0);
        assertEquals("/tp @s -48 100 80", a.teleportCommand());
        StructureAttempt t = new StructureAttempt(StructureType.BURIED_TREASURE, new ChunkPos(1, 1), 0);
        assertEquals(25, t.blockX());
    }

    @Test
    void typesAreFoundByNicknames() {
        assertEquals(StructureType.SWAMP_HUT, StructureType.parse("witch_hut"));
        assertEquals(StructureType.SWAMP_HUT, StructureType.parse("Swamp Hut"));
        assertEquals(StructureType.OCEAN_MONUMENT, StructureType.parse("monument"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> StructureType.parse("castle"));
        assertTrue(e.getMessage().contains("village"));
    }

    @Test
    void versionsParse() {
        assertEquals(new McVersion(1, 20, 4), McVersion.parse("1.20.4"));
        assertEquals(McVersion.NEWEST, McVersion.parse(null));
        assertEquals(McVersion.NEWEST, McVersion.parse("latest"));
        assertTrue(McVersion.parse("26.1").isAtLeast(McVersion.V1_21));
        assertThrows(IllegalArgumentException.class, () -> McVersion.parse("1.12"));
        assertThrows(IllegalArgumentException.class, () -> McVersion.parse("one point twenty"));
        assertEquals("1.20.4", McVersion.parse("1.20.4").label());
    }
}
