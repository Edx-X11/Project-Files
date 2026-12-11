package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.util.ImageSize;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Groups texture maps into sets for game worlds (VRChat, Unity): {@code Tex_Book_Albedo.png} and
 * {@code Tex_Book_Normal.png} are one set, "Tex_Book". Each set is checked for the things that cause trouble
 * when building worlds: sizes that aren't powers of two (no mipmaps, blurry or wasteful compression on
 * Quest), maps of different sizes within a set, and missing colour maps.
 */
public final class TextureSets {

    /** Map kinds, by the name endings tools commonly use. */
    public enum MapKind {
        ALBEDO("albedo", "basecolor", "base_color", "diffuse", "color", "col", "maintex"),
        NORMAL("normal", "nrm", "norm", "bump", "normalgl", "normaldx"),
        METALLIC("metallic", "metal", "metallicsmoothness"),
        ROUGHNESS("roughness", "rough", "smoothness", "gloss"),
        OCCLUSION("ao", "occlusion", "ambientocclusion"),
        EMISSION("emission", "emissive", "glow"),
        HEIGHT("height", "displacement", "disp", "parallax"),
        MASK("mask", "detailmask", "orm", "arm");

        private final List<String> suffixes;

        MapKind(String... suffixes) {
            this.suffixes = List.of(suffixes);
        }
    }

    private static final Pattern NAME = Pattern.compile("^(.*?)[_\\- .]([A-Za-z]+)\\.(png|jpe?g|tga|psd|exr|tiff?)$", Pattern.CASE_INSENSITIVE);

    private TextureSets() {
    }

    /** One map in a set. */
    public record TextureMap(MapKind kind, ArchiveEntry entry, Optional<ImageSize.Size> size) {
    }

    /** A set and what's wrong with it (if anything). */
    public record TextureSet(String name, Map<MapKind, TextureMap> maps, List<String> problems) {
        public boolean ok() {
            return problems.isEmpty();
        }
    }

    /** Finds texture sets among archived files. Files that aren't recognisable maps are ignored. */
    public static List<TextureSet> find(Collection<ArchiveEntry> entries, Path root) {
        Map<String, Map<MapKind, TextureMap>> sets = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ArchiveEntry e : entries) {
            Matcher m = NAME.matcher(e.fileName());
            if (!m.matches()) continue;
            Optional<MapKind> kind = kindOf(m.group(2));
            if (kind.isEmpty()) continue;
            String key = (e.folder().isEmpty() ? "" : e.folder() + "/") + m.group(1);
            Optional<ImageSize.Size> size = ImageSize.of(root.resolve(e.path()));
            sets.computeIfAbsent(key, k -> new LinkedHashMap<>()).put(kind.get(), new TextureMap(kind.get(), e, size));
        }
        List<TextureSet> out = new ArrayList<>();
        sets.forEach((name, maps) -> out.add(new TextureSet(name, maps, check(maps))));
        return out;
    }

    static Optional<MapKind> kindOf(String suffix) {
        String s = suffix.toLowerCase(Locale.ROOT);
        for (MapKind k : MapKind.values()) {
            if (k.suffixes.contains(s)) return Optional.of(k);
        }
        return Optional.empty();
    }

    static List<String> check(Map<MapKind, TextureMap> maps) {
        List<String> problems = new ArrayList<>();
        ImageSize.Size first = null;
        boolean mixed = false;
        for (TextureMap t : maps.values()) {
            if (t.size().isEmpty()) continue;
            ImageSize.Size s = t.size().get();
            if (!s.powerOfTwo()) problems.add(t.kind().name().toLowerCase(Locale.ROOT) + " is " + s + ", not a power of two");
            if (s.width() > 4096 || s.height() > 4096) problems.add(t.kind().name().toLowerCase(Locale.ROOT) + " is " + s + ", larger than 4096");
            if (first == null) first = s;
            else if (!first.equals(s)) mixed = true;
        }
        if (mixed) problems.add("maps have different sizes");
        if (!maps.containsKey(MapKind.ALBEDO) && !maps.containsKey(MapKind.EMISSION)) problems.add("no albedo (colour) map");
        return problems;
    }
}
