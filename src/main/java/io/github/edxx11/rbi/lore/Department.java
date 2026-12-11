package io.github.edxx11.rbi.lore;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** RBIndustries departments. Every file is filed with one. */
public enum Department {
    RND("rnd", "R&D", "Experiments, prototypes and questionable decisions"),
    SURVEYING("surveying", "Marshintine Surveying", "Seeds, maps and world generation"),
    BAABOOST("baaboost", "BaaBoost Production", "Things people actually use"),
    WEB("web", "Web & Media", "Websites, styles, art and posters"),
    INFRA("infra", "Infrastructure", "Servers, networks, kernels and firewalls"),
    QA("qa", "Quality Assurance", "Tests"),
    IMPORT_EXPORT("import-export", "OW2 Import/Export", "Crates moving between worlds"),
    ARCHIVE("archive", "The Archive", "Kept for history, not in active use");

    private final String id;
    private final String displayName;
    private final String description;

    Department(String id, String displayName, String description) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
    }

    public String id() { return id; }

    public String displayName() { return displayName; }

    public String description() { return description; }

    public static Optional<Department> find(String s) {
        if (s == null) return Optional.empty();
        String k = s.trim().toLowerCase(Locale.ROOT).replace(' ', '-').replace("&", "n");
        return Arrays.stream(values()).filter(d -> d.id.equals(k) || d.name().equalsIgnoreCase(k.replace('-', '_'))).findFirst();
    }

    public static Department parse(String s) {
        return find(s).orElseThrow(() -> new IllegalArgumentException("Unknown department \"" + s + "\". Departments: "
                + String.join(", ", Arrays.stream(values()).map(Department::id).toList())));
    }
}
