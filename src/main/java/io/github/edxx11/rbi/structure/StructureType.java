package io.github.edxx11.rbi.structure;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The Overworld structures the RBI Archive can place, with Minecraft's placement settings for each one
 * (the {@code random_spread} values from the game's structure sets).
 *
 * <p>These say where the game <em>tries</em> to place a structure. Whether it really appears there also
 * depends on the biome (and for a few structures the terrain), which RBI doesn't simulate: see
 * {@link #biomes()} for where each one can appear.
 */
public enum StructureType {
    VILLAGE("village", "Village", 10387312, 34, 8, SpreadType.LINEAR, McVersion.V1_16,
            "plains, meadow, desert, savanna, taiga, snowy plains", "villages"),
    PILLAGER_OUTPOST("outpost", "Pillager outpost", 165745296, 32, 8, SpreadType.LINEAR, McVersion.V1_16,
            "village biomes, grove, snowy slopes, peaks, cherry grove", "outposts", "pillager_outpost"),
    DESERT_PYRAMID("desert_pyramid", "Desert pyramid", 14357617, 32, 8, SpreadType.LINEAR, McVersion.V1_16,
            "desert", "desert_temple", "pyramid"),
    JUNGLE_TEMPLE("jungle_temple", "Jungle temple", 14357619, 32, 8, SpreadType.LINEAR, McVersion.V1_16,
            "jungle, bamboo jungle", "jungle_pyramid"),
    SWAMP_HUT("swamp_hut", "Swamp hut", 14357620, 32, 8, SpreadType.LINEAR, McVersion.V1_16,
            "swamp", "witch_hut", "hut", "huts"),
    IGLOO("igloo", "Igloo", 14357618, 32, 8, SpreadType.LINEAR, McVersion.V1_16,
            "snowy plains, snowy taiga, snowy slopes", "igloos"),
    OCEAN_MONUMENT("monument", "Ocean monument", 10387313, 32, 5, SpreadType.TRIANGULAR, McVersion.V1_16,
            "deep oceans", "ocean_monument", "monuments"),
    WOODLAND_MANSION("mansion", "Woodland mansion", 10387319, 80, 20, SpreadType.TRIANGULAR, McVersion.V1_16,
            "dark forest", "woodland_mansion", "mansions"),
    OCEAN_RUIN("ocean_ruin", "Ocean ruin", 14357621, 20, 8, SpreadType.LINEAR, McVersion.V1_16,
            "oceans", "ruins"),
    SHIPWRECK("shipwreck", "Shipwreck", 165745295, 24, 4, SpreadType.LINEAR, McVersion.V1_16,
            "oceans and beaches", "shipwrecks"),
    RUINED_PORTAL("ruined_portal", "Ruined portal", 34222645, 40, 15, SpreadType.LINEAR, McVersion.V1_16,
            "almost anywhere", "portal", "portals"),
    ANCIENT_CITY("ancient_city", "Ancient city", 20083232, 24, 8, SpreadType.LINEAR, McVersion.V1_19,
            "deep dark (around Y -51)", "city", "ancient_cities"),
    TRAIL_RUINS("trail_ruins", "Trail ruins", 83469867, 34, 8, SpreadType.LINEAR, McVersion.V1_20,
            "taiga, snowy taiga, old growth taiga, birch forest, jungle", "trail_ruin"),
    TRIAL_CHAMBERS("trial_chambers", "Trial chambers", 94251327, 34, 12, SpreadType.LINEAR, McVersion.V1_21,
            "underground, anywhere except the deep dark", "trial_chamber", "chambers"),
    /**
     * Buried treasure can be in any chunk (1% of them) instead of one per region, so it doesn't use the
     * spacing/separation settings; {@link StructurePlacement} handles it separately.
     */
    BURIED_TREASURE("buried_treasure", "Buried treasure", 10387320, 1, 0, SpreadType.LINEAR, McVersion.V1_16,
            "beaches", "treasure");

    private final String id;
    private final String displayName;
    private final int salt;
    private final int spacing;
    private final int separation;
    private final SpreadType spread;
    private final McVersion since;
    private final String biomes;
    private final List<String> aliases;

    StructureType(String id, String displayName, int salt, int spacing, int separation, SpreadType spread,
                  McVersion since, String biomes, String... aliases) {
        this.id = id;
        this.displayName = displayName;
        this.salt = salt;
        this.spacing = spacing;
        this.separation = separation;
        this.spread = spread;
        this.since = since;
        this.biomes = biomes;
        this.aliases = List.of(aliases);
    }

    /** Short name used on the command line, such as {@code swamp_hut}. */
    public String id() { return id; }

    public String displayName() { return displayName; }

    public int salt() { return salt; }

    /** Region size in chunks for this version (villages were 32 before 1.18). */
    public int spacing(McVersion version) {
        if (this == VILLAGE && !version.isAtLeast(McVersion.V1_18)) {
            return 32;
        }
        return spacing;
    }

    /** Chunks at the positive edge of each region where the structure can't start. */
    public int separation() { return separation; }

    public SpreadType spread() { return spread; }

    /** The first version with this structure. */
    public McVersion since() { return since; }

    /** Where it can appear, in words. */
    public String biomes() { return biomes; }

    public boolean existsIn(McVersion version) {
        return version.isAtLeast(since);
    }

    /** True for structures placed one per region (everything except buried treasure). */
    public boolean usesRegions() {
        return this != BURIED_TREASURE;
    }

    /** Finds a type by its id, display name or a common nickname ({@code witch_hut}, {@code temple}...). */
    public static Optional<StructureType> find(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String key = name.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return Arrays.stream(values())
                .filter(t -> t.id.equals(key) || t.name().equalsIgnoreCase(key)
                        || t.displayName.toLowerCase(Locale.ROOT).replace(' ', '_').equals(key)
                        || t.aliases.contains(key))
                .findFirst();
    }

    /** Like {@link #find(String)} but with a helpful error listing the names that work. */
    public static StructureType parse(String name) {
        return find(name).orElseThrow(() -> new IllegalArgumentException(
                "Unknown structure \"" + name + "\". Known: " + String.join(", ", ids())));
    }

    public static List<String> ids() {
        return Arrays.stream(values()).map(StructureType::id).toList();
    }

    /** Every type that exists in a version. */
    public static List<StructureType> in(McVersion version) {
        return Arrays.stream(values()).filter(t -> t.existsIn(version)).toList();
    }
}
