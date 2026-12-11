package io.github.edxx11.rbi.structure;

import java.util.Objects;

/**
 * A place where the game tries to start a structure. It appears there if the biome (and for some
 * structures, the terrain) allows it.
 *
 * @param type     what kind of structure
 * @param chunk    the chunk it starts in
 * @param distance blocks from the point that was searched around to the middle of the chunk
 */
public record StructureAttempt(StructureType type, ChunkPos chunk, double distance) {

    public StructureAttempt {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(chunk, "chunk");
    }

    /** Block X to go to (the chunk's corner, the same as most map tools show). */
    public int blockX() {
        return type == StructureType.BURIED_TREASURE ? chunk.minBlockX() + 9 : chunk.minBlockX();
    }

    /** Block Z to go to. */
    public int blockZ() {
        return type == StructureType.BURIED_TREASURE ? chunk.minBlockZ() + 9 : chunk.minBlockZ();
    }

    /** A ready-to-paste teleport command (Y 100 is above most terrain; use spectator mode). */
    public String teleportCommand() {
        return "/tp @s " + blockX() + " 100 " + blockZ();
    }
}
