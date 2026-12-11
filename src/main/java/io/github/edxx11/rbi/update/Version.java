package io.github.edxx11.rbi.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A release version such as {@code 2.1.57} (also accepts a leading {@code v}). Development builds
 * ({@code 2.1-dev}) compare lower than any release of the same series and never ask to update.
 */
public record Version(List<Integer> parts, boolean dev, String text) implements Comparable<Version> {

    public Version {
        parts = List.copyOf(parts);
    }

    public static Version parse(String s) {
        if (s == null || s.isBlank()) return new Version(List.of(0), true, "dev");
        String t = s.strip();
        if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
        boolean dev = t.toLowerCase(Locale.ROOT).contains("dev") || t.toLowerCase(Locale.ROOT).contains("snapshot");
        List<Integer> nums = new ArrayList<>();
        for (String p : t.split("[.\\-+]")) {
            if (p.isEmpty() || !p.chars().allMatch(Character::isDigit)) break;
            nums.add(Integer.parseInt(p.length() > 9 ? p.substring(0, 9) : p));
        }
        if (nums.isEmpty()) nums.add(0);
        return new Version(nums, dev, t);
    }

    @Override
    public int compareTo(Version o) {
        int n = Math.max(parts.size(), o.parts.size());
        for (int i = 0; i < n; i++) {
            int a = i < parts.size() ? parts.get(i) : 0;
            int b = i < o.parts.size() ? o.parts.get(i) : 0;
            if (a != b) return Integer.compare(a, b);
        }
        return Boolean.compare(!dev, !o.dev);
    }

    public boolean newerThan(Version o) {
        return compareTo(o) > 0;
    }

    @Override
    public String toString() {
        return text;
    }
}
