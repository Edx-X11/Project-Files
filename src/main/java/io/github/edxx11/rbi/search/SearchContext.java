package io.github.edxx11.rbi.search;

import io.github.edxx11.rbi.structure.McVersion;

import java.util.Objects;

/** The version and the point (usually spawn, 0, 0) that filters measure from. */
public record SearchContext(McVersion version, int centerX, int centerZ) {
    public SearchContext {
        Objects.requireNonNull(version, "version");
    }

    public static SearchContext atOrigin(McVersion version) {
        return new SearchContext(version, 0, 0);
    }
}
