package io.github.edxx11.rbi.farm;

import io.github.edxx11.rbi.structure.StructureAttempt;

import java.util.List;

/**
 * Several structures of one type close enough together that a player standing at {@code spot} is within
 * {@code spot.radius()} blocks of all of them (for example a "quad witch hut" farm).
 *
 * @param members the structures, sorted by position
 * @param spot    the AFK spot and how far the furthest structure is from it
 * @param distance blocks from the search centre to the AFK spot
 */
public record StructureGroup(List<StructureAttempt> members, Circle spot, double distance) {

    public StructureGroup {
        members = List.copyOf(members);
    }

    public int size() {
        return members.size();
    }

    public String label() {
        return switch (size()) {
            case 2 -> "double";
            case 3 -> "triple";
            case 4 -> "quad";
            default -> size() + "x";
        };
    }
}
