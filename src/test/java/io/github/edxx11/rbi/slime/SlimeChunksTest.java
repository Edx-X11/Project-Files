package io.github.edxx11.rbi.slime;

import io.github.edxx11.rbi.structure.ChunkPos;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class SlimeChunksTest {

    @Test
    void matchesIndependentReference() throws Exception {
        int checked = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/placement-vectors.csv")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.startsWith("L,")) continue;
                String[] v = line.split(",");
                assertEquals(v[4].equals("1"), SlimeChunks.isSlimeChunk(Long.parseLong(v[1]), Integer.parseInt(v[2]), Integer.parseInt(v[3])), line);
                checked++;
            }
        }
        assertTrue(checked > 1000);
    }

    @Test
    void aboutOneChunkInTen() {
        int n = 0;
        for (int x = -50; x < 50; x++) for (int z = -50; z < 50; z++) if (SlimeChunks.isSlimeChunk(99L, x, z)) n++;
        assertTrue(n > 850 && n < 1150, "slime chunks: " + n);
    }

    @Test
    void aroundIsSortedAndInsideTheRadius() {
        List<ChunkPos> list = SlimeChunks.around(5L, 40, -40, 200);
        for (int i = 0; i < list.size(); i++) {
            assertTrue(list.get(i).distanceTo(40, -40) <= 200);
            assertTrue(SlimeChunks.isSlimeChunk(5L, list.get(i).x(), list.get(i).z()));
            if (i > 0) assertTrue(list.get(i).distanceTo(40, -40) >= list.get(i - 1).distanceTo(40, -40));
        }
    }

    @Test
    void densestSquareCountIsCorrect() {
        SlimeChunks.Cluster c = SlimeChunks.densestSquare(1234L, 0, 0, 400, 4);
        int n = 0;
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) if (SlimeChunks.isSlimeChunk(1234L, c.corner().x() + x, c.corner().z() + z)) n++;
        assertEquals(n, c.count());
        assertTrue(c.count() >= 3, "some 4x4 square in a 50x50 area has at least 3");
        assertThrows(IllegalArgumentException.class, () -> SlimeChunks.densestSquare(1, 0, 0, 100, 0));
    }
}
