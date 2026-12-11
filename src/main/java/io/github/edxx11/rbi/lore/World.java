package io.github.edxx11.rbi.lore;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The worlds where RBIndustries has a branch. OW2 moves RedBaa and BlueBaa between them; every file in the
 * archive can be filed under one.
 */
public enum World {
    MARSHINTINE("marshintine", "Marshintine", "Minecraft", "The Nation of Marshintine: RBI headquarters and the company server",
            "minecraft", "mc", "datapack", "mcmeta", "seed", "marshintine", "mcfunction", "fabric", "neoforge"),
    MARSHINTINE_CAMPAIGN("dnd", "Marshintine campaign", "D&D 5e", "The tabletop campaign set in Marshintine, guided by Lady A's Traveler's Handbook",
            "dnd", "d&d", "5e", "campaign", "kashmir", "struknderk", "glasirkina", "cavurbisk", "colloka", "lopara"),
    HARBORLIGHT_LOFT("harborlight", "Harborlight Loft", "VRChat", "A cozy harbour world with BaaBoost, BaaBucks and sheep plushies",
            "vrchat", "vrc", "udon", "udonsharp", "harborlight", "cozy", "unity", "vcc", "baaboost", "baafast", "baabucks"),
    RBIFARMS("rbifarms", "RBIFarms", "Stardew Valley", "The farming branch", "stardew", "rbifarms"),
    TAMRIEL("tamriel", "Tamriel trading company", "Skyrim and ESO", "A trading group and band of merchants", "skyrim", "eso", "tamriel"),
    BALDURS_GATE("bg3", "Adventurers' guild and fishing co.", "Baldur's Gate 3", "Questing for the guild, fishing for the company",
            "bg3", "baldur", "baldurs"),
    CORE_KEEPER("corekeeper", "Underground ore kingdom", "Core Keeper", "Where RBI mines its ore", "corekeeper", "core-keeper"),
    WASTELAND("fallout76", "Wasteland outpost", "Fallout 76", "Sent by OW2 to survive the wasteland together", "fallout", "fallout76", "fo76"),
    MIDDLE_EARTH("lotro", "R&D artifact expedition", "Lord of the Rings Online", "Hunting artifacts for R&D weapons research", "lotro"),
    HOUSE_MARSHINTINE("blackdesert", "House Marshintine", "Black Desert", "Family name Marshintine; the guild funds it", "blackdesert", "bdo"),
    AION("aion2", "Lone travellers", "Aion 2", "Two lone travellers in the realm", "aion"),
    HQ("hq", "Head office", "Everywhere else", "General company business: tools, websites, infrastructure, paperwork");

    private final String id;
    private final String branch;
    private final String game;
    private final String description;
    private final List<String> keywords;

    World(String id, String branch, String game, String description, String... keywords) {
        this.id = id;
        this.branch = branch;
        this.game = game;
        this.description = description;
        this.keywords = List.of(keywords);
    }

    public String id() { return id; }

    /** RBI's name for its branch in this world. */
    public String branch() { return branch; }

    public String game() { return game; }

    public String description() { return description; }

    /** Words in a file path that suggest this world (used for automatic filing). */
    public List<String> keywords() { return keywords; }

    public static Optional<World> find(String s) {
        if (s == null) return Optional.empty();
        String k = s.trim().toLowerCase(Locale.ROOT).replace(' ', '-');
        return Arrays.stream(values()).filter(w -> w.id.equals(k) || w.name().equalsIgnoreCase(k.replace('-', '_'))
                || w.branch.toLowerCase(Locale.ROOT).replace(' ', '-').equals(k)
                || w.game.toLowerCase(Locale.ROOT).replace(' ', '-').equals(k)).findFirst();
    }

    public static World parse(String s) {
        return find(s).orElseThrow(() -> new IllegalArgumentException("Unknown world \"" + s + "\". Worlds: "
                + String.join(", ", Arrays.stream(values()).map(World::id).toList())));
    }
}
