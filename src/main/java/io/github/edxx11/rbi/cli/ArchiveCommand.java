package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.archive.ArchiveEntry;
import io.github.edxx11.rbi.archive.ArchiveQuery;
import io.github.edxx11.rbi.archive.CatalogReport;
import io.github.edxx11.rbi.archive.FileCatalog;
import io.github.edxx11.rbi.archive.Snapshot;
import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import io.github.edxx11.rbi.report.BaaBucks;
import io.github.edxx11.rbi.util.AtomicFiles;
import io.github.edxx11.rbi.util.Sizes;

import java.io.IOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** {@code rbi archive ...}: the RBI Corporate Archive, a database of every file in a folder. */
public final class ArchiveCommand implements Command {

    private static final List<String> SUBS = List.of("scan", "list", "show", "file", "search", "dupes", "report",
            "snapshot", "snapshots", "diff", "restore", "textures", "udon", "meshes", "unity");
    static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    @Override
    public String name() {
        return "archive";
    }

    @Override
    public String summary() {
        return "The Corporate Archive: index, file, search, deduplicate and snapshot a folder of projects";
    }

    @Override
    public String help() {
        return """
                rbi archive <what> ...   a database of every file in a folder (kept in its .rbi folder)

                  scan [--dry-run]                 index the folder: new files are filed automatically,
                                                   moved files keep their filing, changes are reported
                  list [filters] [--format ...]    every archived file
                  show <path>                      one file's record
                  file <path or glob> [--world W] [--owner BAA] [--dept D] [--tag a,b] [--untag a] [--notes TEXT]
                                                   file things by hand, e.g. file "archive/c/**" --dept infra
                  search <words> [--content] [filters]
                                                   search names, notes, tags and filing; --content also
                                                   looks inside text files and shows matching lines
                  dupes                            identical files (by SHA-256)
                  meshes [path or glob] [--problems]
                                                   OBJ meshes: triangles, size in metres, materials, UVs, broken faces
                  unity                            Unity .meta GUIDs: duplicates, orphaned .meta files, assets with
                                                   no .meta, prefab/scene/material references to missing GUIDs
                  udon [path or glob] [--problems]
                                                   UdonSharp scripts: sync mode, methods any player can trigger
                                                   over the network, Udon-incompatible C#, editor menu tools
                  textures [path or glob] [--problems]
                                                   texture sets (Tex_Book_Albedo.png + Tex_Book_Normal.png ...):
                                                   sizes, missing maps, non-power-of-two sizes (VRChat/Unity)
                  report [--out INDEX.md] [--format md|json] [--title TEXT]
                  snapshot <name> [--note TEXT]    save a copy of every file (stored once by contents)
                  snapshots                        list snapshots
                  diff <snapshot> [<other>]        what changed since a snapshot (or between two)
                  restore <snapshot> --to DIR [--overwrite]

                Filters: --world W --owner BAA --dept D --lang TYPE --tag T --limit N
                Shared:  --root DIR (default: the archive this folder is in, or this folder)

                Worlds:  marshintine, dnd, harborlight, rbifarms, tamriel, bg3, corekeeper, fallout76,
                         lotro, blackdesert, aion2, hq
                Cast:    redbaa, bluebaa, graybaa, purplebaa, greenbaa, pinkbaa, ow2
                Depts:   rnd, surveying, baaboost, web, infra, qa, import-export, archive
                """;
    }

    static Path root(Args a) {
        if (a.option("root").isPresent()) return Path.of(a.option("root").get()).toAbsolutePath().normalize();
        Path here = Path.of("").toAbsolutePath();
        return ArchiveDb.findRoot(here).orElse(here);
    }

    static ArchiveDb existing(Args a) {
        Path root = root(a);
        if (!ArchiveDb.exists(root)) {
            throw new UsageException("There's no archive in " + root + " yet. Start one with: rbi archive scan");
        }
        return ArchiveDb.open(root);
    }

    static <T> T parse(java.util.function.Function<String, T> f, String value) {
        if (value == null) return null;
        try {
            return f.apply(value);
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
    }

    @Override
    public int run(List<String> all, Console c) throws IOException {
        String sub = Command.sub(all, SUBS, "archive");
        Args a = Args.parse(all.subList(1, all.size()),
                Set.of("root", "world", "owner", "dept", "lang", "tag", "untag", "notes", "limit", "format", "out", "title", "note", "to"),
                Set.of("dry-run", "content", "overwrite", "problems"));
        return switch (sub) {
            case "scan" -> scan(a, c);
            case "list" -> list(a, c, null);
            case "search" -> {
                String text = String.join(" ", a.positional());
                if (text.isBlank()) throw new UsageException("Give words to look for: rbi archive search seed --content");
                yield list(a, c, text);
            }
            case "show" -> show(a, c);
            case "file" -> file(a, c);
            case "dupes" -> dupes(a, c);
            case "report" -> report(a, c);
            case "snapshot" -> snapshot(a, c);
            case "snapshots" -> snapshots(a, c);
            case "diff" -> diff(a, c);
            case "textures" -> textures(a, c);
            case "udon" -> udon(a, c);
            case "meshes" -> meshes(a, c);
            case "unity" -> unity(a, c);
            default -> restore(a, c);
        };
    }

    private int scan(Args a, Console c) {
        a.maxPositional(0);
        Path root = root(a);
        boolean fresh = !ArchiveDb.exists(root);
        ArchiveDb db = ArchiveDb.open(root);
        boolean dry = a.flag("dry-run");
        ArchiveDb.ScanReport r = db.scan(dry);
        if (!dry) db.save();
        c.heading((fresh ? "New archive opened in " : "Archive scanned: ") + root + (dry ? " (dry run, nothing saved)" : ""));
        if (r.isEmpty()) {
            c.println("  Nothing changed. " + r.unchanged() + " files, all accounted for.");
            return 0;
        }
        line(c, c.good("+"), "added", r.added());
        line(c, c.warn("~"), "changed", r.changed());
        line(c, c.red("-"), "removed", r.removed());
        if (!r.moved().isEmpty()) {
            c.println("  " + c.teal(">") + " " + r.moved().size() + " moved (filing kept)");
            r.moved().entrySet().stream().limit(10).forEach(e -> c.println(c.dim("      " + e.getKey() + "  ->  " + e.getValue())));
        }
        c.println("  " + r.unchanged() + " unchanged");
        if (fresh && !dry) {
            c.println();
            c.println(c.dim("  New files were filed automatically. Claim some: rbi archive file \"src/**\" --owner redbaa"));
        }
        return 0;
    }

    private static void line(Console c, String mark, String what, List<String> paths) {
        if (paths.isEmpty()) return;
        c.println("  " + mark + " " + paths.size() + " " + what);
        paths.stream().limit(10).forEach(p -> c.println(c.dim("      " + p)));
        if (paths.size() > 10) c.println(c.dim("      ... and " + (paths.size() - 10) + " more"));
    }

    private ArchiveQuery query(Args a, String text) {
        return new ArchiveQuery(text, parse(World::parse, a.option("world", null)), parse(Baa::parse, a.option("owner", null)),
                parse(Department::parse, a.option("dept", null)), a.option("lang", null), a.option("tag", null),
                a.flag("content"), a.intOption("limit", 10_000, 1, 1_000_000));
    }

    private int list(Args a, Console c, String text) throws IOException {
        if (text == null) a.maxPositional(0);
        ArchiveDb db = existing(a);
        List<ArchiveQuery.Hit> hits = db.search(query(a, text));
        Table.Format f = SeedCommand.format(a);
        if (f == Table.Format.TEXT && a.option("out").isEmpty()) {
            if (hits.isEmpty()) {
                c.println(c.dim("Nothing on the shelves matches."));
                return 0;
            }
            for (ArchiveQuery.Hit h : hits) {
                ArchiveEntry e = h.entry();
                String owner = e.owner() == null ? c.dim("unclaimed") : colour(c, e.owner());
                c.println(c.accent(e.path()) + "  " + c.dim(e.language() + " · " + (e.world() == null ? "unfiled" : e.world().branch())
                        + " · " + e.department().displayName() + " · ") + owner
                        + (e.tags().isEmpty() ? "" : "  " + c.teal("#" + String.join(" #", e.tags()))));
                if (!e.notes().isEmpty()) c.println(c.dim("    " + e.notes()));
                for (ArchiveQuery.LineHit l : h.lines()) c.println(c.dim("    " + l.number() + ": ") + l.text());
            }
            c.println(c.dim(hits.size() + " file(s)"));
            return 0;
        }
        List<List<String>> rows = hits.stream().map(h -> {
            ArchiveEntry e = h.entry();
            return List.of(e.path(), e.language(), e.world() == null ? "" : e.world().id(), e.owner() == null ? "" : e.owner().id(),
                    e.department().id(), String.join(" ", e.tags()), Long.toString(e.bytes()), e.isText() ? Long.toString(e.lines()) : "",
                    e.sha256(), e.notes());
        }).toList();
        SeedCommand.emit(new Table(List.of("Path", "Type", "World", "Owner", "Department", "Tags", "Bytes", "Lines", "SHA-256", "Notes"), rows, 6, 7), a, c);
        return 0;
    }

    static String colour(Console c, Baa b) {
        return switch (b) {
            case REDBAA -> c.red(b.displayName());
            case BLUEBAA -> c.teal(b.displayName());
            default -> c.accent(b.displayName());
        };
    }

    private int show(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        String p = a.positional(0, "file path");
        ArchiveEntry e = db.get(p).orElseThrow(() -> new UsageException("\"" + p + "\" isn't in the archive. Paths are relative to " + db.root()));
        c.heading(e.path());
        c.println("  Type        " + e.language() + (e.isText() ? ", " + e.lines() + " lines" : ", binary") + ", " + Sizes.human(e.bytes()));
        c.println("  Branch      " + (e.world() == null ? "unfiled" : e.world().branch() + " (" + e.world().game() + ")"));
        c.println("  Owner       " + (e.owner() == null ? c.dim("unclaimed") : colour(c, e.owner()) + c.dim(" · " + e.owner().role())));
        c.println("  Department  " + e.department().displayName() + c.dim(" · " + e.department().description()));
        c.println("  Filed       " + (e.handFiled() ? "by hand" : c.dim("automatically (a re-scan may refile it)")));
        c.println("  Tags        " + (e.tags().isEmpty() ? c.dim("none") : String.join(", ", e.tags())));
        if (!e.notes().isEmpty()) c.println("  Notes       " + e.notes());
        c.println("  Value       " + BaaBucks.format(BaaBucks.value(e)) + c.dim(" (fictional)"));
        c.println("  SHA-256     " + c.dim(e.sha256()));
        c.println("  First seen  " + WHEN.format(e.firstSeen()) + "   changed " + WHEN.format(e.lastChanged()));
        return 0;
    }

    private int file(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        String pattern = a.positional(0, "file path or glob (quote globs: \"archive/c/**\")");
        World w = parse(World::parse, a.option("world", null));
        Baa o = parse(Baa::parse, a.option("owner", null));
        Department d = parse(Department::parse, a.option("dept", null));
        List<String> add = a.list("tag");
        List<String> remove = a.list("untag");
        String notes = a.option("notes", null);
        if (w == null && o == null && d == null && add.isEmpty() && remove.isEmpty() && notes == null) {
            throw new UsageException("Say how to file it: --world, --owner, --dept, --tag, --untag or --notes.");
        }
        List<ArchiveEntry> done;
        try {
            done = db.file(pattern, w, o, d, add, remove, notes);
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
        db.save();
        c.println(c.good("Filed " + done.size() + " file(s).") + (o == Baa.OW2 ? c.dim("  OW2 says thanks. OW2 will be in touch.") : ""));
        return 0;
    }

    private int udon(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        List<ArchiveEntry> pool = a.positionalOpt(0).map(db::match).orElse(List.copyOf(db.entries()));
        List<io.github.edxx11.rbi.archive.UdonScan.Script> found = io.github.edxx11.rbi.archive.UdonScan.scan(pool, db.root());
        if (a.flag("problems")) found = found.stream().filter(s -> !s.ok()).toList();
        if (found.isEmpty()) {
            c.println(c.dim(a.flag("problems") ? "Nothing to fix in the UdonSharp scripts." : "No UdonSharp scripts or editor tools found."));
            return 0;
        }
        int bad = 0;
        for (var s : found) {
            String head = s.kind().equals("editor tool") ? c.dim("editor tool") : c.dim("sync " + s.syncMode() + (s.syncedFields() > 0 ? ", " + s.syncedFields() + " synced" : ""));
            c.println((s.ok() ? c.good("ok  ") : c.warn("fix ")) + c.accent(s.className()) + "  " + head + c.dim("  " + s.path()));
            for (String m : s.menuItems()) c.println(c.dim("      menu: " + m));
            if (!s.networkExposed().isEmpty()) {
                c.println("      " + c.warn("any player can call these on everyone with SendCustomNetworkEvent: " + String.join(", ", s.networkExposed()))
                        + c.dim(" (rename to _Name if they're local-only)"));
            }
            if (!s.networkEvents().isEmpty()) c.println(c.dim("      network events (sent with SendCustomNetworkEvent here, so any player can trigger them): " + String.join(", ", s.networkEvents())));
            for (String w : s.warnings()) c.println("      " + c.warn(w));
            if (!s.ok()) bad++;
        }
        c.println(c.dim(found.size() + " script(s), " + bad + " to look at. This is a pattern check: the UdonSharp compiler and Build & Test are the real proof."));
        return 0;
    }

    private int meshes(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        List<ArchiveEntry> pool = a.positionalOpt(0).map(db::match).orElse(List.copyOf(db.entries()));
        List<io.github.edxx11.rbi.archive.MeshCheck.Mesh> found = io.github.edxx11.rbi.archive.MeshCheck.scan(pool, db.root());
        if (a.flag("problems")) found = found.stream().filter(m -> !m.ok()).toList();
        if (found.isEmpty()) {
            c.println(c.dim(a.flag("problems") ? "No mesh problems found." : "No OBJ meshes found."));
            return 0;
        }
        long tris = 0;
        int bad = 0;
        for (var m : found) {
            tris += m.triangles();
            c.println((m.ok() ? c.good("ok  ") : c.warn("fix ")) + c.accent(m.name()) + c.dim("  " + m.triangles() + " tris, "
                    + m.size() + " m, " + (m.materials().isEmpty() ? "no material" : String.join(", ", m.materials()))
                    + (m.hasUvs() ? "" : ", no UVs") + "  " + m.path()));
            for (String p : m.problems()) c.println("      " + c.warn(p));
            if (!m.ok()) bad++;
        }
        c.println(c.dim(found.size() + " mesh(es), " + tris + " triangles in all, " + bad + " to look at."));
        return 0;
    }

    private int unity(Args a, Console c) {
        a.maxPositional(0);
        ArchiveDb db = existing(a);
        var r = io.github.edxx11.rbi.archive.UnityRefs.scan(db.entries(), db.root());
        if (r.guids().isEmpty() && r.yamlFilesRead() == 0) {
            c.println(c.dim("No Unity .meta files or YAML assets found."));
            return 0;
        }
        c.println(c.accent("Unity GUIDs") + c.dim("  " + r.guids().size() + " .meta file(s), " + r.yamlFilesRead()
                + " YAML asset(s), " + r.references() + " reference(s)"));
        r.duplicateGuids().forEach((g, ps) -> c.println("  " + c.warn("same GUID " + g + ": " + String.join(", ", ps))
                + c.dim(" (Unity will give one a new GUID and break what pointed at it)")));
        if (!r.metaWithoutAsset().isEmpty()) {
            c.println("  " + c.warn(r.metaWithoutAsset().size() + " .meta file(s) without their asset") + c.dim(" (fine if the asset just wasn't archived)"));
            r.metaWithoutAsset().stream().limit(20).forEach(p -> c.println(c.dim("      " + p)));
        }
        if (!r.assetsWithoutMeta().isEmpty()) {
            c.println("  " + c.warn(r.assetsWithoutMeta().size() + " asset(s) without a .meta") + c.dim(" (Unity makes a new GUID on import, so references to the old one break)"));
            r.assetsWithoutMeta().stream().limit(20).forEach(p -> c.println(c.dim("      " + p)));
        }
        r.missingRefs().forEach((p, gs) -> c.println("  " + c.warn(p + " refers to " + gs.size() + " GUID(s) not in this archive")
                + c.dim(" (in a package, or not archived?) " + String.join(", ", gs.stream().limit(4).toList()) + (gs.size() > 4 ? " ..." : ""))));
        if (r.clean() && r.metaWithoutAsset().isEmpty() && r.assetsWithoutMeta().isEmpty()) c.println(c.good("  Every reference resolves."));
        return 0;
    }

    private int textures(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        List<ArchiveEntry> pool = a.positionalOpt(0).map(db::match).orElse(List.copyOf(db.entries()));
        List<io.github.edxx11.rbi.archive.TextureSets.TextureSet> sets = io.github.edxx11.rbi.archive.TextureSets.find(pool, db.root());
        if (a.flag("problems")) sets = sets.stream().filter(s -> !s.ok()).toList();
        if (sets.isEmpty()) {
            c.println(c.dim(a.flag("problems") ? "No texture problems found." : "No texture sets found (names like Tex_Wood_Albedo.png and Tex_Wood_Normal.png)."));
            return 0;
        }
        int bad = 0;
        for (var s : sets) {
            String maps = String.join(" ", s.maps().values().stream().map(t -> t.kind().name().toLowerCase(java.util.Locale.ROOT)
                    + t.size().map(z -> " " + z).orElse("")).toList());
            c.println((s.ok() ? c.good("ok  ") : c.warn("fix ")) + c.accent(s.name()) + "  " + c.dim(maps));
            for (String p : s.problems()) c.println("      " + c.warn(p));
            if (!s.ok()) bad++;
        }
        c.println(c.dim(sets.size() + " texture set(s), " + bad + " with something to fix."));
        return 0;
    }

    private int dupes(Args a, Console c) {
        a.maxPositional(0);
        List<List<ArchiveEntry>> groups = existing(a).duplicates();
        if (groups.isEmpty()) {
            c.println(c.good("No duplicates. The Archive department is thrilled."));
            return 0;
        }
        long wasted = 0;
        for (List<ArchiveEntry> g : groups) {
            wasted += g.getFirst().bytes() * (g.size() - 1);
            c.println(c.warn(Sizes.human(g.getFirst().bytes()) + " x " + g.size()));
            g.forEach(e -> c.println("    " + e.path()));
        }
        c.println(c.dim(groups.size() + " group(s); the extra copies use " + Sizes.human(wasted) + "."));
        return 0;
    }

    private int report(Args a, Console c) {
        a.maxPositional(0);
        Path root = root(a);
        String title = a.option("title", "Archive index: " + root.getFileName());
        boolean json = a.option("format", "md").equalsIgnoreCase("json");
        // the report reads the folder directly, so it works with or without an archive database
        FileCatalog.Catalog cat = FileCatalog.scan(root);
        Map<String, ArchiveEntry> filing = ArchiveDb.exists(root)
                ? ArchiveDb.open(root).entries().stream().collect(java.util.stream.Collectors.toMap(ArchiveEntry::path, e -> e))
                : Map.of();
        String text = json ? CatalogReport.json(cat) : CatalogReport.markdown(cat, title, filing);
        if (a.option("out").isPresent()) {
            Path out = Path.of(a.option("out").get());
            AtomicFiles.writeString(out, text, false);
            c.println(c.good("Report written to " + out + " (" + cat.entries().size() + " files)."));
        } else {
            c.out().print(text);
        }
        return 0;
    }

    private int snapshot(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        String name = a.positional(0, "snapshot name, e.g. before-cleanup");
        db.scan(false); // snapshot what's really there now
        var r = callUsage(() -> db.takeSnapshot(name, a.option("note", "")));
        db.save();
        c.println(c.good("Snapshot \"" + name + "\" taken: " + r.snapshot().files().size() + " files, " + r.newObjects() + " new copies ("
                + Sizes.human(r.bytesStored()) + "), " + r.reusedObjects() + " already stored."));
        if (!r.missing().isEmpty()) c.println(c.warn("  " + r.missing().size() + " file(s) vanished during the snapshot and were left out."));
        return 0;
    }

    private int snapshots(Args a, Console c) {
        a.maxPositional(0);
        List<Snapshot> list = existing(a).snapshots();
        if (list.isEmpty()) {
            c.println(c.dim("No snapshots yet. Take one: rbi archive snapshot before-cleanup --note \"just in case\""));
            return 0;
        }
        List<List<String>> rows = list.stream().map(s -> List.of(s.name(), WHEN.format(s.createdAt()), Integer.toString(s.files().size()), s.note())).toList();
        c.table(List.of("Snapshot", "Taken", "Files", "Note"), rows, 2);
        return 0;
    }

    private int diff(Args a, Console c) {
        a.maxPositional(2);
        ArchiveDb db = existing(a);
        String first = a.positional(0, "snapshot name");
        String second = a.positionalOpt(1).orElse(null);
        if (second == null) db.scan(false);
        Snapshot.Diff d = callUsage(() -> db.diff(first, second));
        c.heading("Since " + first + (second == null ? " (compared with now)" : " (compared with " + second + ")"));
        if (d.isEmpty()) {
            c.println("  No differences.");
            return 0;
        }
        line(c, c.good("+"), "added", d.added());
        line(c, c.warn("~"), "changed", d.changed());
        line(c, c.red("-"), "removed", d.removed());
        return 0;
    }

    private int restore(Args a, Console c) {
        a.maxPositional(1);
        ArchiveDb db = existing(a);
        String name = a.positional(0, "snapshot name");
        Path to = Path.of(a.option("to").orElseThrow(() -> new UsageException("Say where to restore to: --to restored-" + name
                + " (a new folder; restoring never touches the archive itself).")));
        int n = callUsage(() -> db.restore(name, to, a.flag("overwrite")));
        c.println(c.good("Restored " + n + " files from \"" + name + "\" into " + to.toAbsolutePath()));
        return 0;
    }

    private static <T> T callUsage(java.util.function.Supplier<T> s) {
        try {
            return s.get();
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
    }

    static List<String> ids(Object[] values) {
        List<String> out = new ArrayList<>();
        for (Object v : values) out.add(v.toString());
        return out;
    }
}
