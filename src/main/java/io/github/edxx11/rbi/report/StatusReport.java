package io.github.edxx11.rbi.report;

import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.archive.ArchiveEntry;
import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The quarterly status report: real numbers about the archive, presented the way RBIndustries would.
 *
 * @param files       how many files
 * @param lines       lines of text
 * @param bytes       total size
 * @param value       total value in BaaBucks
 * @param byWorld     per branch
 * @param byDept      per department
 * @param byOwner     per Baa (unclaimed files are left out)
 * @param unclaimed   files nobody owns yet
 * @param duplicates  extra copies of identical files
 * @param wastedBytes bytes those extra copies use
 */
public record StatusReport(int files, long lines, long bytes, long value, Map<World, Line> byWorld,
                           Map<Department, Line> byDept, Map<Baa, Line> byOwner, int unclaimed, int duplicates,
                           long wastedBytes) {

    /** Totals for one group. */
    public record Line(int files, long lines, long bytes, long value) {
        Line plus(ArchiveEntry e) {
            return new Line(files + 1, lines + Math.max(0, e.lines()), bytes + e.bytes(), value + BaaBucks.value(e));
        }
    }

    private static final Line ZERO = new Line(0, 0, 0, 0);

    public static StatusReport of(ArchiveDb db) {
        Collection<ArchiveEntry> all = db.entries();
        Map<World, Line> w = new EnumMap<>(World.class);
        Map<Department, Line> d = new EnumMap<>(Department.class);
        Map<Baa, Line> o = new EnumMap<>(Baa.class);
        long lines = 0;
        long bytes = 0;
        long value = 0;
        int unclaimed = 0;
        for (ArchiveEntry e : all) {
            lines += Math.max(0, e.lines());
            bytes += e.bytes();
            value += BaaBucks.value(e);
            w.merge(e.world() == null ? World.HQ : e.world(), ZERO.plus(e), StatusReport::add);
            d.merge(e.department(), ZERO.plus(e), StatusReport::add);
            if (e.owner() == null) unclaimed++;
            else o.merge(e.owner(), ZERO.plus(e), StatusReport::add);
        }
        int dupes = 0;
        long wasted = 0;
        for (List<ArchiveEntry> g : db.duplicates()) {
            dupes += g.size() - 1;
            wasted += g.getFirst().bytes() * (g.size() - 1);
        }
        return new StatusReport(all.size(), lines, bytes, value, w, d, o, unclaimed, dupes, wasted);
    }

    private static Line add(Line a, Line b) {
        return new Line(a.files + b.files, a.lines + b.lines, a.bytes + b.bytes, a.value + b.value);
    }

    public long ow2Cut() {
        return Math.round(value * BaaBucks.OW2_CUT);
    }

    /** The memo at the top of the report: dry corporate, warm underneath. */
    public List<String> memo() {
        List<String> m = new ArrayList<>();
        m.add("To: all employees and shareholders. From: the RBI board (two sheep).");
        if (files == 0) {
            m.add("The archive is empty. This is either very efficient or very worrying.");
            return m;
        }
        m.add("Holdings are valued at " + BaaBucks.format(value) + ", before OW2 takes " + BaaBucks.format(ow2Cut()) + " for \"logistics\".");
        if (unclaimed > 0) {
            m.add(unclaimed + " file" + (unclaimed == 1 ? " has" : "s have") + " no owner. Unclaimed property belongs to the company. Claim it with: rbi archive file <path> --owner <baa>");
        } else {
            m.add("Every file has an owner. The board is proud of you.");
        }
        if (duplicates > 0) {
            m.add(duplicates + " duplicate file" + (duplicates == 1 ? " is" : "s are") + " taking up shelf space. See: rbi archive dupes");
        }
        m.add("Remember to drink BaaBoost responsibly. Remember to drink water too.");
        return m;
    }
}
