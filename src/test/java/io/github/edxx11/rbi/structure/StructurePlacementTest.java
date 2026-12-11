package io.github.edxx11.rbi.structure;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StructurePlacementTest {

    private static List<String[]> vectors(String kind) throws IOException {
        List<String[]> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(StructurePlacementTest.class.getResourceAsStream("/placement-vectors.csv")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith(kind + ",")) out.add(line.split(","));
            }
        }
        return out;
    }

    @Test
    void matchesIndependentReferenceForEveryStructure() throws IOException {
        List<String[]> rows = vectors("S");
        assertTrue(rows.size() > 1000, "reference file loaded");
        for (String[] v : rows) {
            long seed = Long.parseLong(v[1]);
            StructureType t = StructureType.valueOf(v[2]);
            Optional<ChunkPos> got = StructurePlacement.attemptInRegion(t, McVersion.NEWEST, seed, Integer.parseInt(v[3]), Integer.parseInt(v[4]));
            if (v[5].equals("none")) {
                assertTrue(got.isEmpty(), "no attempt expected: " + String.join(",", v));
            } else {
                assertEquals(new ChunkPos(Integer.parseInt(v[5]), Integer.parseInt(v[6])), got.orElseThrow(), String.join(",", v));
            }
        }
    }

    @Test
    void buriedTreasureMatchesReference() throws IOException {
        Set<String> expected = new HashSet<>();
        for (String[] v : vectors("T")) expected.add(v[1] + "," + v[2] + "," + v[3]);
        for (long seed : new long[]{0L, 8675309L}) {
            for (int x = -20; x <= 20; x++) {
                for (int z = -20; z <= 20; z++) {
                    assertEquals(expected.contains(seed + "," + x + "," + z), StructurePlacement.isBuriedTreasureChunk(seed, x, z),
                            "treasure " + seed + " " + x + "," + z);
                }
            }
        }
    }

    @Test
    void attemptsStayInsideTheirRegionAwayFromThePositiveEdge() {
        for (StructureType t : StructureType.values()) {
            if (!t.usesRegions()) continue;
            int spacing = t.spacing(McVersion.NEWEST);
            for (int rx = -5; rx <= 5; rx++) {
                for (int rz = -5; rz <= 5; rz++) {
                    final int fx = rx;
                    final int fz = rz;
                    StructurePlacement.attemptInRegion(t, McVersion.NEWEST, 987654321L, rx, rz).ifPresent(c -> {
                        int ox = c.x() - fx * spacing;
                        int oz = c.z() - fz * spacing;
                        assertTrue(ox >= 0 && ox < spacing - t.separation(), t + " x offset " + ox);
                        assertTrue(oz >= 0 && oz < spacing - t.separation(), t + " z offset " + oz);
                    });
                }
            }
        }
    }

    @Test
    void outpostsAppearInAboutOneRegionInFive() {
        int hits = 0;
        int total = 0;
        for (int rx = -30; rx < 30; rx++) {
            for (int rz = -30; rz < 30; rz++) {
                total++;
                if (StructurePlacement.attemptInRegion(StructureType.PILLAGER_OUTPOST, McVersion.NEWEST, 42L, rx, rz).isPresent()) hits++;
            }
        }
        double share = hits / (double) total;
        assertTrue(share > 0.12 && share < 0.28, "outpost share " + share);
    }

    @Test
    void villagesUsedSmallerRegionsBefore118() {
        assertEquals(32, StructureType.VILLAGE.spacing(McVersion.parse("1.17.1")));
        assertEquals(34, StructureType.VILLAGE.spacing(McVersion.parse("1.18")));
    }

    @Test
    void onlyTheTopSixteenBitsOfTheSeedDontMatter() {
        long seed = 0x0000_1234_5678_9ABCL;
        long sister = 0x7FFF_1234_5678_9ABCL;
        for (StructureType t : StructureType.values()) {
            if (!t.usesRegions() || t == StructureType.PILLAGER_OUTPOST) continue; // the outpost roll uses all 64 bits
            assertEquals(StructurePlacement.attemptInRegion(t, McVersion.NEWEST, seed, 3, -2),
                    StructurePlacement.attemptInRegion(t, McVersion.NEWEST, sister, 3, -2), t.name());
        }
    }

    @Test
    void buriedTreasureIsNotPlacedByRegion() {
        assertThrows(IllegalArgumentException.class,
                () -> StructurePlacement.attemptInRegion(StructureType.BURIED_TREASURE, McVersion.NEWEST, 1L, 0, 0));
    }

    @Test
    void regionsUseFloorDivision() {
        assertEquals(-1, StructurePlacement.regionOf(-1, 34));
        assertEquals(0, StructurePlacement.regionOf(33, 34));
        assertEquals(-2, StructurePlacement.regionOf(-35, 34));
    }
}
