package io.github.edxx11.rbi.structure;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Minecraft Java Edition version, such as {@code 1.21.4} or {@code 26.1}.
 *
 * <p>The RBI Archive supports 1.16 and newer. Structure placement has been the same since 1.18 apart from new
 * structures being added, so any version from 1.21 on (including the year-numbered 26.x releases) behaves
 * like the newest one.
 */
public record McVersion(int major, int minor, int patch) implements Comparable<McVersion> {

    public static final McVersion V1_16 = new McVersion(1, 16, 0);
    public static final McVersion V1_18 = new McVersion(1, 18, 0);
    public static final McVersion V1_19 = new McVersion(1, 19, 0);
    public static final McVersion V1_20 = new McVersion(1, 20, 0);
    public static final McVersion V1_21 = new McVersion(1, 21, 0);
    /** What the RBI Archive assumes when no version is given. */
    public static final McVersion NEWEST = V1_21;
    /** The oldest version the RBI Archive knows the structure rules for. */
    public static final McVersion OLDEST = V1_16;

    private static final Pattern FORMAT = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})(?:\\.(\\d{1,3}))?$");

    public McVersion {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("Version numbers can't be negative");
        }
    }

    /**
     * Reads {@code 1.21}, {@code 1.20.4} or {@code 26.1}; {@code latest}/{@code newest} mean {@link #NEWEST}.
     *
     * @throws IllegalArgumentException for anything else, or versions older than 1.16
     */
    public static McVersion parse(String text) {
        if (text == null || text.isBlank()) {
            return NEWEST;
        }
        String t = text.trim().toLowerCase();
        if (t.equals("latest") || t.equals("newest")) {
            return NEWEST;
        }
        Matcher m = FORMAT.matcher(t);
        if (!m.matches()) {
            throw new IllegalArgumentException("\"" + text + "\" isn't a Minecraft version. Use something like 1.21 or 1.20.4.");
        }
        McVersion v = new McVersion(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                m.group(3) == null ? 0 : Integer.parseInt(m.group(3)));
        if (v.compareTo(OLDEST) < 0) {
            throw new IllegalArgumentException("RBI supports Minecraft " + OLDEST.label() + " and newer, not " + text + ".");
        }
        return v;
    }

    public boolean isAtLeast(McVersion other) {
        return compareTo(other) >= 0;
    }

    @Override
    public int compareTo(McVersion o) {
        if (major != o.major) return Integer.compare(major, o.major);
        if (minor != o.minor) return Integer.compare(minor, o.minor);
        return Integer.compare(patch, o.patch);
    }

    /** {@code 1.21} or {@code 1.20.4}. */
    public String label() {
        return patch == 0 ? major + "." + minor : major + "." + minor + "." + patch;
    }

    @Override
    public String toString() {
        return label();
    }
}
