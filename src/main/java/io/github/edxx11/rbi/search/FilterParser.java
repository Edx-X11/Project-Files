package io.github.edxx11.rbi.search;

import io.github.edxx11.rbi.farm.GroupFinder;
import io.github.edxx11.rbi.structure.StructureType;

import java.util.List;
import java.util.Locale;

/**
 * Reads filters typed on the command line.
 *
 * <pre>
 * village:500              a village attempt within 500 blocks
 * village:1000:3           at least 3 village attempts within 1000 blocks
 * !ruined_portal:300       no ruined portal within 300 blocks
 * slime:64:6               at least 6 slime chunks within 64 blocks
 * group:swamp_hut:2000:4   4 swamp huts sharing an AFK spot within 2000 blocks
 * group:monument:3000:2:112   ... with a custom AFK radius
 * </pre>
 */
public final class FilterParser {

    private FilterParser() {
    }

    public static final String HELP = """
            Filters (all must match):
              <structure>:<radius>[:<count>]        e.g. village:500 or village:1000:3
              !<structure>:<radius>                 none within the radius, e.g. !ruined_portal:300
              slime:<radius>:<count>                e.g. slime:64:6
              group:<structure>:<radius>:<size>[:<afk radius>]   e.g. group:swamp_hut:2000:4
            Radii are in blocks from the search centre (default 0, 0).""";

    public static List<Filter> parseAll(List<String> texts) {
        return texts.stream().map(FilterParser::parse).toList();
    }

    public static Filter parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Empty filter.\n" + HELP);
        }
        String t = text.trim().toLowerCase(Locale.ROOT);
        String[] p = t.split(":");
        try {
            if (p[0].equals("slime")) {
                need(p, 3, 3, text);
                return new Filter.SlimeNear(num(p[1], "radius"), num(p[2], "count"));
            }
            if (p[0].equals("group")) {
                need(p, 4, 5, text);
                double afk = p.length == 5 ? num(p[4], "AFK radius") : GroupFinder.DEFAULT_AFK_RADIUS;
                return new Filter.GroupNear(StructureType.parse(p[1]), num(p[2], "radius"), num(p[3], "group size"), afk);
            }
            if (p[0].startsWith("!")) {
                need(p, 2, 2, text);
                return new Filter.StructureAbsent(StructureType.parse(p[0].substring(1)), num(p[1], "radius"));
            }
            need(p, 2, 3, text);
            return new Filter.StructureNear(StructureType.parse(p[0]), num(p[1], "radius"), p.length == 3 ? num(p[2], "count") : 1);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Filter \"" + text + "\": " + e.getMessage(), e);
        }
    }

    private static void need(String[] parts, int min, int max, String text) {
        if (parts.length < min || parts.length > max) {
            throw new IllegalArgumentException("wrong number of parts.\n" + HELP);
        }
    }

    private static int num(String s, String what) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(what + " must be a whole number, not \"" + s + "\"");
        }
    }
}
