package io.github.edxx11.rbi.lore;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** The cast. Any of them can own a file in the archive. */
public enum Baa {
    REDBAA("redbaa", "RedBaa", "Co-founder and CEO", "38;2;200;65;75"),
    BLUEBAA("bluebaa", "BlueBaa", "Co-founder", "38;2;79;163;168"),
    GRAYBAA("graybaa", "GrayBaa", "RedBaa's evil doppelganger", "38;2;150;140;135"),
    PURPLEBAA("purplebaa", "PurpleBaa", "BlueBaa's evil doppelganger", "38;2;154;127;184"),
    GREENBAA("greenbaa", "GreenBaa", "The eco-friendly Baa, small guide and mascot", "38;2;143;174;122"),
    PINKBAA("pinkbaa", "PinkBaa", "Is just PinkBaa", "38;2;226;150;170"),
    OW2("ow2", "OW2", "Omnipotent black-market dealer between worlds", "38;2;95;180;150");

    private final String id;
    private final String displayName;
    private final String role;
    private final String ansi;

    Baa(String id, String displayName, String role, String ansi) {
        this.id = id;
        this.displayName = displayName;
        this.role = role;
        this.ansi = ansi;
    }

    public String id() { return id; }

    public String displayName() { return displayName; }

    public String role() { return role; }

    /** Terminal colour code for this character. */
    public String ansi() { return ansi; }

    public static Optional<Baa> find(String s) {
        if (s == null) return Optional.empty();
        String k = s.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        return Arrays.stream(values()).filter(b -> b.id.equals(k) || b.name().equalsIgnoreCase(k)).findFirst();
    }

    public static Baa parse(String s) {
        return find(s).orElseThrow(() -> new IllegalArgumentException("Unknown Baa \"" + s + "\". The cast: "
                + String.join(", ", Arrays.stream(values()).map(Baa::id).toList())));
    }
}
