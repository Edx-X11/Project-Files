package io.github.edxx11.rbi.archive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Unity identifies every asset by the GUID in its {@code .meta} file, and scenes, prefabs and materials refer to
 * each other by GUID. This finds the things that go wrong when Unity folders are copied, backed up or shared by hand:
 * <ul>
 *   <li>two .meta files with the same GUID (Unity re-assigns one, and every reference to it breaks);</li>
 *   <li>.meta files whose asset is missing, and assets without a .meta (references to them break on import);</li>
 *   <li>references from YAML assets (.prefab, .unity, .mat, .asset, .controller...) to GUIDs no archived .meta has.</li>
 * </ul>
 * A reference that isn't found may simply live in a package (VRChat SDK, UdonSharp) or in a folder that wasn't
 * archived, so those are reported as "not here" rather than as errors.
 */
public final class UnityRefs {

    private static final Pattern META_GUID = Pattern.compile("(?m)^guid:\\s*([0-9a-f]{32})\\s*$");
    private static final Pattern FOLDER = Pattern.compile("(?m)^folderAsset:\\s*yes\\s*$");
    private static final Pattern REF = Pattern.compile("guid:\\s*([0-9a-f]{32})");
    /** Built-in GUIDs: Unity's default resources and extra resources. */
    private static final java.util.Set<String> BUILT_IN = java.util.Set.of(
            "0000000000000000e000000000000000", "0000000000000000f000000000000000", "0000000000000000d000000000000000");
    private static final java.util.Set<String> YAML = java.util.Set.of(
            "prefab", "unity", "mat", "asset", "controller", "anim", "overridecontroller", "mask", "physicmaterial",
            "lighting", "playable", "signal", "spriteatlas", "terrainlayer", "preset");
    private static final long MAX_BYTES = 32L * 1024 * 1024;

    private UnityRefs() {
    }

    /** The result for one archive. */
    public record Report(Map<String, String> guids, Map<String, List<String>> duplicateGuids, List<String> metaWithoutAsset,
                         List<String> assetsWithoutMeta, Map<String, List<String>> missingRefs, int yamlFilesRead, int references) {

        public boolean clean() {
            return duplicateGuids.isEmpty() && missingRefs.isEmpty();
        }
    }

    public static Report scan(Collection<ArchiveEntry> entries, Path root) {
        Map<String, String> guids = new TreeMap<>();
        Map<String, List<String>> dupes = new TreeMap<>();
        TreeSet<String> paths = new TreeSet<>();
        for (ArchiveEntry e : entries) paths.add(e.path());
        List<String> metaWithoutAsset = new ArrayList<>();
        List<String> assetsWithoutMeta = new ArrayList<>();
        boolean anyMeta = false;

        for (ArchiveEntry e : entries) {
            if (!e.path().endsWith(".meta")) continue;
            anyMeta = true;
            String text = read(root, e);
            if (text == null) continue;
            Matcher m = META_GUID.matcher(text);
            if (!m.find()) continue;
            String guid = m.group(1);
            String asset = e.path().substring(0, e.path().length() - ".meta".length());
            String previous = guids.putIfAbsent(guid, asset);
            if (previous != null) {
                dupes.computeIfAbsent(guid, g -> new ArrayList<>(List.of(previous))).add(asset);
            }
            boolean folder = FOLDER.matcher(text).find();
            boolean present = folder ? paths.ceiling(asset + "/") != null && paths.ceiling(asset + "/").startsWith(asset + "/") : paths.contains(asset);
            if (!present) metaWithoutAsset.add(e.path());
        }
        if (anyMeta) {
            for (ArchiveEntry e : entries) {
                String p = e.path();
                if (p.endsWith(".meta") || !p.contains("Assets/") && !p.startsWith("Assets")) continue;
                if (!paths.contains(p + ".meta")) assetsWithoutMeta.add(p);
            }
        }

        Map<String, List<String>> missing = new LinkedHashMap<>();
        int yamlRead = 0, refs = 0;
        for (ArchiveEntry e : entries) {
            String ext = ext(e.path());
            if (!YAML.contains(ext)) continue;
            String text = read(root, e);
            if (text == null || !text.startsWith("%YAML")) continue;
            yamlRead++;
            Matcher m = REF.matcher(text);
            TreeSet<String> seen = new TreeSet<>();
            while (m.find()) {
                String g = m.group(1);
                refs++;
                if (BUILT_IN.contains(g) || guids.containsKey(g) || !seen.add(g)) continue;
                missing.computeIfAbsent(e.path(), k -> new ArrayList<>()).add(g);
            }
        }
        return new Report(guids, dupes, metaWithoutAsset, assetsWithoutMeta, missing, yamlRead, refs);
    }

    private static String ext(String path) {
        int dot = path.lastIndexOf('.');
        return dot < 0 ? "" : path.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String read(Path root, ArchiveEntry e) {
        if (e.bytes() > MAX_BYTES) return null;
        try {
            return Files.readString(root.resolve(e.path()), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }
}
