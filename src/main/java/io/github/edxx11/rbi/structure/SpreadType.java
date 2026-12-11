package io.github.edxx11.rbi.structure;

import java.util.Random;

/** How a structure is offset inside its region, as in Minecraft's {@code spread_type}. */
public enum SpreadType {
    /** Any offset is equally likely. */
    LINEAR {
        @Override
        int offset(Random random, int range) {
            return random.nextInt(range);
        }
    },
    /** The average of two rolls, so offsets near the middle of the region are more likely. */
    TRIANGULAR {
        @Override
        int offset(Random random, int range) {
            return (random.nextInt(range) + random.nextInt(range)) / 2;
        }
    };

    abstract int offset(Random random, int range);
}
