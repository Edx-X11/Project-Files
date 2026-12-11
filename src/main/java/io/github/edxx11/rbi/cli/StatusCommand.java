package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.report.BaaBucks;
import io.github.edxx11.rbi.report.StatusReport;
import io.github.edxx11.rbi.util.Sizes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code rbi status}: the quarterly status report. */
public final class StatusCommand implements Command {

    @Override
    public String name() {
        return "status";
    }

    @Override
    public String summary() {
        return "The quarterly status report: files, lines and holdings in BaaBucks by branch, department and Baa";
    }

    @Override
    public String help() {
        return """
                rbi status [--root DIR]

                Real numbers about the archive (files, lines, size, duplicates, unclaimed files), grouped by
                RBI branch, department and owner, valued in BaaBucks (fictional; OW2 takes 13%).
                """;
    }

    @Override
    public int run(List<String> raw, Console c) {
        Args a = Args.parse(raw, Set.of("root"), Set.of());
        a.maxPositional(0);
        ArchiveDb db = ArchiveCommand.existing(a);
        StatusReport r = StatusReport.of(db);
        Banner.print(c);
        c.heading("QUARTERLY STATUS REPORT");
        r.memo().forEach(l -> c.println("  " + l));
        c.println();
        c.println(String.format(Locale.ROOT, "  %s files · %s lines · %s · %s",
                c.accent(String.format(Locale.ROOT, "%,d", r.files())), String.format(Locale.ROOT, "%,d", r.lines()),
                Sizes.human(r.bytes()), c.warn(BaaBucks.format(r.value()))));
        db.lastScan().ifPresent(t -> c.println(c.dim("  last scanned " + ArchiveCommand.WHEN.format(t))));
        c.println();
        List<List<String>> w = new ArrayList<>();
        r.byWorld().forEach((k, l) -> w.add(List.of(k.branch(), k.game(), Integer.toString(l.files()), BaaBucks.format(l.value()))));
        c.table(List.of("Branch", "World", "Files", "Value"), w, 2, 3);
        c.println();
        List<List<String>> d = new ArrayList<>();
        r.byDept().forEach((k, l) -> d.add(List.of(k.displayName(), Integer.toString(l.files()), String.format(Locale.ROOT, "%,d", l.lines()))));
        c.table(List.of("Department", "Files", "Lines"), d, 1, 2);
        c.println();
        List<List<String>> o = new ArrayList<>();
        for (Baa b : Baa.values()) {
            StatusReport.Line l = r.byOwner().get(b);
            o.add(List.of(b.displayName(), b.role(), l == null ? "0" : Integer.toString(l.files()), l == null ? "-" : BaaBucks.format(l.value())));
        }
        c.table(List.of("Baa", "Role", "Files", "Holdings"), o, 2, 3);
        if (r.duplicates() > 0) {
            c.println();
            c.println(c.warn("  " + r.duplicates() + " duplicate(s) wasting " + Sizes.human(r.wastedBytes()) + ". See: rbi archive dupes"));
        }
        return 0;
    }
}
