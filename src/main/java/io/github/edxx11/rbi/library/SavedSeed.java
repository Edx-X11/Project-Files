package io.github.edxx11.rbi.library;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A seed kept in the library.
 *
 * @param seed    the 64-bit seed
 * @param input   what was typed for it, if it was text
 * @param name    a short name you chose
 * @param notes   anything you want to remember
 * @param tags    lowercase labels such as {@code survival} or {@code quad-huts}
 * @param version the Minecraft version it was checked in
 * @param added   when it was saved
 */
public record SavedSeed(long seed, String input, String name, String notes, List<String> tags, String version,
                        Instant added) {

    public SavedSeed {
        name = name == null || name.isBlank() ? Long.toString(seed) : name.strip();
        notes = notes == null ? "" : notes.strip();
        tags = normaliseTags(tags);
        version = version == null ? "" : version;
        Objects.requireNonNull(added, "added");
    }

    public static List<String> normaliseTags(List<String> tags) {
        if (tags == null) {
            return List.of();
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String t : tags) {
            if (t == null) continue;
            String clean = t.strip().toLowerCase(Locale.ROOT).replace(' ', '-');
            if (!clean.isEmpty()) set.add(clean);
        }
        return List.copyOf(set);
    }

    public boolean hasTag(String tag) {
        return tags.contains(tag.strip().toLowerCase(Locale.ROOT));
    }

    public SavedSeed withNotes(String newNotes) {
        return new SavedSeed(seed, input, name, newNotes, tags, version, added);
    }

    public SavedSeed withName(String newName) {
        return new SavedSeed(seed, input, newName, notes, tags, version, added);
    }

    public SavedSeed withTags(List<String> newTags) {
        return new SavedSeed(seed, input, name, notes, newTags, version, added);
    }
}
