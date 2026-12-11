package io.github.edxx11.rbi.farm;

import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureAttempt;
import io.github.edxx11.rbi.structure.StructureType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GroupFinderTest {

    @Test
    void circleThroughTwoAndThreePoints() {
        Circle two = Circle.enclosing(List.of(new double[]{0, 0}, new double[]{10, 0}));
        assertEquals(5, two.radius(), 1e-9);
        Circle three = Circle.enclosing(List.of(new double[]{0, 0}, new double[]{10, 0}, new double[]{0, 10}));
        assertEquals(Math.sqrt(50), three.radius(), 1e-9);
        // an obtuse triangle's smallest circle is the diameter of its longest side
        Circle obtuse = Circle.enclosing(List.of(new double[]{0, 0}, new double[]{10, 0}, new double[]{5, 1}));
        assertEquals(5, obtuse.radius(), 1e-9);
        assertEquals(0, Circle.enclosing(List.<double[]>of(new double[]{3, 4})).radius(), 1e-9);
    }

    @Test
    void everyGroupFitsItsAfkRadiusAndHasDistinctMembers() {
        List<StructureGroup> groups = new GroupFinder(12345L, McVersion.NEWEST).find(StructureType.SWAMP_HUT, 0, 0, 10_000, 2, 128);
        assertFalse(groups.isEmpty(), "double huts are common enough to find in 10000 blocks");
        for (StructureGroup g : groups) {
            assertTrue(g.size() >= 2);
            assertTrue(g.spot().radius() <= 128 + 1e-6);
            for (StructureAttempt a : g.members()) {
                assertTrue(g.spot().contains(a.chunk().centerBlockX(), a.chunk().centerBlockZ()));
            }
            assertEquals(g.size(), g.members().stream().map(StructureAttempt::chunk).distinct().count());
        }
        // biggest first
        for (int i = 1; i < groups.size(); i++) assertTrue(groups.get(i - 1).size() >= groups.get(i).size());
    }

    @Test
    void groupSizeAndTypeAreChecked() {
        GroupFinder f = new GroupFinder(1L, McVersion.NEWEST);
        assertThrows(IllegalArgumentException.class, () -> f.find(StructureType.SWAMP_HUT, 0, 0, 1000, 5, 128));
        assertThrows(IllegalArgumentException.class, () -> f.find(StructureType.BURIED_TREASURE, 0, 0, 1000, 2, 128));
    }
}
