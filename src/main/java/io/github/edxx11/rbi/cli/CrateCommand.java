package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.archive.ArchiveEntry;
import io.github.edxx11.rbi.archive.ArchiveQuery;
import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import io.github.edxx11.rbi.ow2.Crate;
import io.github.edxx11.rbi.util.Sizes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** {@code rbi crate ...}: OW2's black-market import/export. */
public final class CrateCommand implements Command {

    private static final List<String> SUBS = List.of("pack", "peek", "unpack");

    @Override
    public String name() {
        return "crate";
    }

    @Override
    public String summary() {
        return "OW2 Import/Export: pack archived files into a verified crate (zip) and unpack it elsewhere";
    }

    @Override
    public String help() {
        return """
                rbi crate <what> ...   OW2's black-market import/export. No questions asked, every hash checked.

                  pack [path or glob] --out NAME.crate.zip [--label TEXT] [--world W] [--owner BAA] [--dept D] [--tag T]
                        packs archived files (everything matching the path/glob and the filters)
                  peek NAME.crate.zip              what's inside, without unpacking
                  unpack NAME.crate.zip --to DIR [--overwrite]
                        unpacks, checking every file against the crate's manifest; files that don't match
                        ("counterfeit") and paths that try to escape the folder are refused

                Shared: --root DIR (the archive to pack from)
                """;
    }

    @Override
    public int run(List<String> all, Console c) {
        String sub = Command.sub(all, SUBS, "crate");
        Args a = Args.parse(all.subList(1, all.size()), Set.of("out", "label", "to", "root", "world", "owner", "dept", "tag"), Set.of("overwrite"));
        switch (sub) {
            case "pack" -> {
                a.maxPositional(1);
                ArchiveDb db = ArchiveCommand.existing(a);
                Path out = Path.of(a.option("out").orElseThrow(() -> new UsageException("Name the crate: --out shipment.crate.zip")));
                List<ArchiveEntry> chosen = a.positionalOpt(0).map(db::match).orElse(List.copyOf(db.entries()));
                ArchiveQuery filter = new ArchiveQuery(null, ArchiveCommand.parse(World::parse, a.option("world", null)),
                        ArchiveCommand.parse(Baa::parse, a.option("owner", null)), ArchiveCommand.parse(Department::parse, a.option("dept", null)),
                        null, a.option("tag", null), false, Integer.MAX_VALUE);
                Set<String> allowed = new java.util.HashSet<>();
                db.search(filter).forEach(h -> allowed.add(h.entry().path()));
                chosen = chosen.stream().filter(e -> allowed.contains(e.path())).toList();
                Path outAbs = out.toAbsolutePath().normalize();
                chosen = chosen.stream().filter(e -> !db.root().resolve(e.path()).equals(outAbs)).toList();
                Crate.Packed p;
                try {
                    p = Crate.pack(db.root(), chosen, out, a.option("label", null));
                } catch (IllegalArgumentException e) {
                    throw new UsageException(e.getMessage());
                }
                c.println(c.good("Crate packed: " + p.files() + " files, " + Sizes.human(p.bytes()) + " -> " + out));
                c.println(c.dim("  OW2 will deliver it. OW2 always delivers. Eventually."));
            }
            case "peek" -> {
                a.maxPositional(1);
                Map<?, ?> m = Crate.manifest(crateFile(a));
                c.heading(String.valueOf(m.get("label")));
                c.println(c.dim("  packed " + m.get("packedAt") + " by " + m.get("packedBy")));
                if (m.get("files") instanceof List<?> files) {
                    for (Object o : files) {
                        if (o instanceof Map<?, ?> f) {
                            c.println("  " + f.get("path") + c.dim("  " + (f.get("bytes") instanceof Number n ? Sizes.human(n.longValue()) : "")
                                    + (f.get("world") != null ? " · " + f.get("world") : "") + (f.get("owner") != null ? " · " + f.get("owner") : "")));
                        }
                    }
                    c.println(c.dim("  " + files.size() + " file(s)"));
                }
            }
            default -> {
                a.maxPositional(1);
                Path crate = crateFile(a);
                Path to = Path.of(a.option("to").orElseThrow(() -> new UsageException("Say where to unpack: --to DIR")));
                Crate.Unpacked u = Crate.unpack(crate, to, a.flag("overwrite"));
                c.println(c.good("Unpacked " + u.written() + " file(s) into " + to.toAbsolutePath()));
                if (!u.skippedExisting().isEmpty()) c.println(c.warn("  " + u.skippedExisting().size() + " already existed and were kept (use --overwrite)."));
                if (!u.counterfeit().isEmpty()) c.println(c.red("  " + u.counterfeit().size() + " counterfeit file(s) refused (contents don't match the manifest): ")
                        + String.join(", ", u.counterfeit()));
                if (!u.refused().isEmpty()) c.println(c.red("  " + u.refused().size() + " suspicious path(s) refused: ") + String.join(", ", u.refused()));
                return u.clean() ? 0 : 1;
            }
        }
        return 0;
    }

    private static Path crateFile(Args a) {
        Path p = Path.of(a.positional(0, "crate file"));
        if (!Files.isRegularFile(p)) throw new UsageException("No crate at " + p);
        return p;
    }
}
