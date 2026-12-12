package io.github.edxx11.rbi.render;

import io.github.edxx11.rbi.slime.SlimeChunks;
import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureAttempt;
import io.github.edxx11.rbi.structure.StructureLocator;
import io.github.edxx11.rbi.structure.StructureType;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Draws structure attempts and slime chunks around a point as an SVG picture, which opens in any browser.
 * Colours are from the RBIndustries dusk palette.
 */
public final class SvgMap {

    /** Largest area that can be drawn: 6000 blocks from the centre. */
    public static final int MAX_RADIUS = 6000;

    private static final String BG = "#160C12";
    private static final String GRID = "#331A26";
    private static final String TEXT = "#F1DFE3";
    private static final String DIM = "#B9A0A7";
    private static final String SLIME = "#8FAE7A";
    private static final Map<StructureType, String> COLOURS = new EnumMap<>(Map.ofEntries(
            Map.entry(StructureType.VILLAGE, "#E0A458"), Map.entry(StructureType.PILLAGER_OUTPOST, "#C8414B"),
            Map.entry(StructureType.DESERT_PYRAMID, "#D9B98C"), Map.entry(StructureType.JUNGLE_TEMPLE, "#6FA36B"),
            Map.entry(StructureType.SWAMP_HUT, "#9A7FB8"), Map.entry(StructureType.IGLOO, "#F3E6D3"),
            Map.entry(StructureType.OCEAN_MONUMENT, "#4FA3A8"), Map.entry(StructureType.WOODLAND_MANSION, "#8E3B3F"),
            Map.entry(StructureType.OCEAN_RUIN, "#7FC4C8"), Map.entry(StructureType.SHIPWRECK, "#B08A6A"),
            Map.entry(StructureType.RUINED_PORTAL, "#7A5C9E"), Map.entry(StructureType.ANCIENT_CITY, "#2F6F73"),
            Map.entry(StructureType.TRAIL_RUINS, "#C9825A"), Map.entry(StructureType.TRIAL_CHAMBERS, "#E8C27F"),
            Map.entry(StructureType.BURIED_TREASURE, "#FFD98A")));

    private SvgMap() {
    }

    /** What to draw. */
    public record Options(long seed, McVersion version, int centerX, int centerZ, int radius,
                          List<StructureType> types, boolean slimeChunks, int sizePx) {
        public Options {
            if (radius < 16 || radius > MAX_RADIUS) {
                throw new IllegalArgumentException("Map radius must be 16-" + MAX_RADIUS + " blocks.");
            }
            if (sizePx < 200 || sizePx > 4000) {
                throw new IllegalArgumentException("Map size must be 200-4000 pixels.");
            }
            types = List.copyOf(types);
        }
    }

    public static String render(Options o) {
        int margin = 40;
        int legendH = 26 + 18 * ((o.types().size() + (o.slimeChunks() ? 1 : 0) + 2) / 3);
        int size = o.sizePx();
        double scale = (size - 2.0 * margin) / (2.0 * o.radius()); // pixels per block
        int minX = o.centerX() - o.radius();
        int minZ = o.centerZ() - o.radius();

        StringBuilder svg = new StringBuilder(64_000);
        svg.append(String.format(Locale.ROOT,
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"%d\" height=\"%d\" viewBox=\"0 0 %d %d\" font-family=\"Source Sans 3, Segoe UI, system-ui, sans-serif\">%n",
                size, size + legendH, size, size + legendH));
        svg.append("<rect width=\"100%\" height=\"100%\" fill=\"").append(BG).append("\"/>\n");
        svg.append(String.format(Locale.ROOT, "<text x=\"%d\" y=\"24\" fill=\"%s\" font-size=\"16\" font-weight=\"600\">Seed %d · Minecraft %s · %d blocks around %d, %d</text>%n",
                margin, TEXT, o.seed(), o.version().label(), o.radius(), o.centerX(), o.centerZ()));

        // grid every 256 blocks (16 chunks), labelled
        int step = o.radius() > 2000 ? 1024 : 256;
        for (int b = Math.floorDiv(minX, step) * step; b <= o.centerX() + o.radius(); b += step) {
            if (b < minX) continue;
            double px = margin + (b - minX) * scale;
            svg.append(line(px, margin, px, size - margin));
            svg.append(label(px, size - margin + 14, Integer.toString(b), "middle"));
        }
        for (int b = Math.floorDiv(minZ, step) * step; b <= o.centerZ() + o.radius(); b += step) {
            if (b < minZ) continue;
            double py = margin + (b - minZ) * scale;
            svg.append(line(margin, py, size - margin, py));
            svg.append(label(margin - 4, py + 4, Integer.toString(b), "end"));
        }

        if (o.slimeChunks()) {
            double cs = Math.max(16 * scale, 0.6);
            for (var c : SlimeChunks.around(o.seed(), o.centerX(), o.centerZ(), (int) Math.ceil(o.radius() * Math.sqrt(2)))) {
                double px = margin + (c.minBlockX() - minX) * scale;
                double py = margin + (c.minBlockZ() - minZ) * scale;
                if (px + cs < margin || py + cs < margin || px > size - margin || py > size - margin) continue;
                svg.append(String.format(Locale.ROOT, "<rect x=\"%.1f\" y=\"%.1f\" width=\"%.1f\" height=\"%.1f\" fill=\"%s\" opacity=\"0.35\"/>%n",
                        px, py, cs, cs, SLIME));
            }
        }

        StructureLocator loc = new StructureLocator(o.seed(), o.version());
        int searchRadius = (int) Math.ceil(o.radius() * Math.sqrt(2));
        double dot = Math.max(3, Math.min(8, 32 * scale));
        for (StructureType t : o.types()) {
            for (StructureAttempt a : loc.around(t, o.centerX(), o.centerZ(), Math.min(searchRadius, StructureLocator.MAX_RADIUS))) {
                double px = margin + (a.chunk().centerBlockX() - minX) * scale;
                double py = margin + (a.chunk().centerBlockZ() - minZ) * scale;
                if (px < margin || py < margin || px > size - margin || py > size - margin) continue;
                svg.append(String.format(Locale.ROOT,
                        "<circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\" fill=\"%s\" stroke=\"%s\" stroke-width=\"1\"><title>%s at %d, %d</title></circle>%n",
                        px, py, dot, COLOURS.get(t), BG, t.displayName(), a.blockX(), a.blockZ()));
            }
        }

        // centre marker
        double cx = margin + (o.centerX() - minX) * scale;
        double cz = margin + (o.centerZ() - minZ) * scale;
        svg.append(String.format(Locale.ROOT, "<path d=\"M%.1f %.1fh16M%.1f %.1fv16\" stroke=\"%s\" stroke-width=\"2\"/>%n",
                cx - 8, cz, cx, cz - 8, TEXT));

        // legend
        int ly = size + 4;
        int i = 0;
        if (o.slimeChunks()) {
            svg.append(legend(margin, ly, SLIME, "Slime chunk", true));
            i++;
        }
        for (StructureType t : o.types()) {
            int col = i % 3;
            int row = i / 3;
            svg.append(legend(margin + col * 240, ly + row * 18, COLOURS.get(t), t.displayName(), false));
            i++;
        }
        int rows = (i + 2) / 3;
        svg.append(String.format(Locale.ROOT, "<text x=\"%d\" y=\"%d\" fill=\"%s\" font-size=\"11\">Structure dots are where the game tries to place them; biomes decide if they appear. Surveyed by the RBI Marshintine branch.</text>%n",
                margin, ly + rows * 18 + 10, DIM));
        svg.append("</svg>\n");
        return svg.toString();
    }

    private static String line(double x1, double y1, double x2, double y2) {
        return String.format(Locale.ROOT, "<line x1=\"%.1f\" y1=\"%.1f\" x2=\"%.1f\" y2=\"%.1f\" stroke=\"%s\" stroke-width=\"1\"/>%n", x1, y1, x2, y2, GRID);
    }

    private static String label(double x, double y, String text, String anchor) {
        return String.format(Locale.ROOT, "<text x=\"%.1f\" y=\"%.1f\" fill=\"%s\" font-size=\"10\" text-anchor=\"%s\">%s</text>%n", x, y, DIM, anchor, text);
    }

    private static String legend(int x, int y, String colour, String name, boolean square) {
        String mark = square
                ? String.format(Locale.ROOT, "<rect x=\"%d\" y=\"%d\" width=\"10\" height=\"10\" fill=\"%s\" opacity=\"0.6\"/>", x, y + 2, colour)
                : String.format(Locale.ROOT, "<circle cx=\"%d\" cy=\"%d\" r=\"5\" fill=\"%s\"/>", x + 5, y + 7, colour);
        return mark + String.format(Locale.ROOT, "<text x=\"%d\" y=\"%d\" fill=\"%s\" font-size=\"12\">%s</text>%n", x + 16, y + 11, TEXT, name);
    }
}
