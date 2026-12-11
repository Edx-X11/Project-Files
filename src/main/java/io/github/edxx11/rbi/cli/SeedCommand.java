package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.farm.GroupFinder;
import io.github.edxx11.rbi.farm.StructureGroup;
import io.github.edxx11.rbi.render.SvgMap;
import io.github.edxx11.rbi.search.FilterParser;
import io.github.edxx11.rbi.search.SearchContext;
import io.github.edxx11.rbi.search.SeedSearch;
import io.github.edxx11.rbi.search.SeedSource;
import io.github.edxx11.rbi.seed.WorldSeed;
import io.github.edxx11.rbi.slime.SlimeChunks;
import io.github.edxx11.rbi.structure.ChunkPos;
import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureAttempt;
import io.github.edxx11.rbi.structure.StructureLocator;
import io.github.edxx11.rbi.structure.StructureType;
import io.github.edxx11.rbi.util.AtomicFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code rbi seed ...}: the Marshintine Surveying department's Minecraft seed tools. */
public final class SeedCommand implements Command {

    private static final List<String> SUBS = List.of("info", "world", "structures", "slime", "groups", "search", "random", "map", "types");

    @Override
    public String name() {
        return "seed";
    }

    @Override
    public String summary() {
        return "Marshintine Surveying: Minecraft seed structures, slime chunks, farms, search and maps";
    }

    @Override
    public String help() {
        return """
                rbi seed <what> ...   Minecraft Java Edition seed tools (1.16 and newer; default 1.21)

                  info <seed>                       the seed's numbers, nearest structures and slime chunks
                  world <world folder | level.dat | world_gen_settings.dat>
                                                    read a world's seed, version and data packs from its files [--all]
                  structures <seed>                 structure positions near a point
                      --type village,swamp_hut      which structures (default: all)
                      --radius 2000 --near X,Z      search area in blocks (default 2000 around 0,0)
                      --limit 50  --tp              show /tp commands
                  slime <seed> [--radius 160] [--near X,Z]   slime chunk map and the best 4x4 farm spot
                  groups <seed> --type swamp_hut [--size 2|3|4] [--radius 5000] [--afk 128]
                                                    structures sharing an AFK spot (quad witch huts...)
                  search --require FILTER [...]     find seeds matching every filter
                      --count 100000 | --from A --to B | --file seeds.txt
                      --max 10  --search-id N  --save TAG (adds matches to the seed vault)
                  random [--count 10]               random 64-bit seeds
                  map <seed> [--out map.svg] [--radius 1500] [--type ...] [--no-slime] [--size 1000]
                  types                             every structure, its spacing and biomes

                Shared: --version 1.21   --format text|csv|json|md   --out FILE

                A seed can be a number or text (text is turned into a number the way Minecraft does).
                Positions are where the game TRIES to place a structure; it only appears if the biome allows.

                """ + FilterParser.HELP;
    }

    @Override
    public int run(List<String> all, Console c) throws IOException {
        String sub = Command.sub(all, SUBS, "seed");
        List<String> rest = all.subList(1, all.size());
        return switch (sub) {
            case "info" -> info(rest, c);
            case "world" -> world(rest, c);
            case "structures" -> structures(rest, c);
            case "slime" -> slime(rest, c);
            case "groups" -> groups(rest, c);
            case "search" -> search(rest, c);
            case "random" -> random(rest, c);
            case "map" -> map(rest, c);
            default -> types(rest, c);
        };
    }

    static WorldSeed seedArg(Args a) {
        a.maxPositional(1);
        try {
            return WorldSeed.parse(a.positional(0, "seed (a number or text, e.g. rbi seed info 12345)"));
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
    }

    static McVersion version(Args a) {
        try {
            return McVersion.parse(a.option("version", null));
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
    }

    static List<StructureType> types(Args a, McVersion v) {
        List<String> names = a.list("type");
        if (names.isEmpty()) return StructureType.in(v);
        List<StructureType> out = new ArrayList<>();
        for (String n : names) {
            try {
                StructureType t = StructureType.parse(n);
                if (!t.existsIn(v)) throw new UsageException(t.displayName() + " doesn't exist in Minecraft " + v.label() + " (added in " + t.since().label() + ").");
                out.add(t);
            } catch (IllegalArgumentException e) {
                throw new UsageException(e.getMessage());
            }
        }
        return out;
    }

    static Table.Format format(Args a) {
        return Table.Format.parse(a.option("format", "text"));
    }

    /** Prints a table, or writes it to --out. */
    static void emit(Table t, Args a, Console c) throws IOException {
        Table.Format f = format(a);
        if (a.option("out").isPresent()) {
            Path out = Path.of(a.option("out").get());
            AtomicFiles.writeString(out, t.render(f == Table.Format.TEXT ? Table.Format.MARKDOWN : f), false);
            c.println(c.good("Saved " + t.rows().size() + " rows to " + out));
        } else {
            t.print(c, f);
        }
    }

    // ------------------------------------------------------------------ info

    private int info(List<String> raw, Console c) {
        Args a = Args.parse(raw, Set.of("version", "near"), Set.of());
        WorldSeed seed = seedArg(a);
        McVersion v = version(a);
        int[] p = a.point("near");
        c.heading("Marshintine Survey: seed " + seed.value());
        c.println("  Seed            " + seed.describe());
        c.println("  Structure seed  " + seed.structureSeed() + c.dim("  (lowest 48 bits: decides structures and slime chunks)"));
        c.println("  Sister seed     " + seed.sister((int) ((seed.value() >>> 48) + 1) & 0xFFFF).value() + c.dim("  (same structures, different biomes)"));
        c.println("  Version         Minecraft " + v.label());
        c.println();
        c.heading("Nearest to " + p[0] + ", " + p[1]);
        StructureLocator loc = new StructureLocator(seed.value(), v);
        List<List<String>> rows = new ArrayList<>();
        for (StructureType t : StructureType.in(v)) {
            loc.nearest(t, p[0], p[1], 10_000).ifPresentOrElse(
                    at -> rows.add(List.of(t.displayName(), Integer.toString(at.blockX()), Integer.toString(at.blockZ()),
                            Long.toString(Math.round(at.distance())), t.biomes())),
                    () -> rows.add(List.of(t.displayName(), "-", "-", "> 10000", t.biomes())));
        }
        c.table(List.of("Structure", "X", "Z", "Blocks", "Appears if the biome is"), rows, 1, 2, 3);
        c.println();
        int slime = SlimeChunks.around(seed.value(), p[0], p[1], 128).size();
        SlimeChunks.Cluster best = SlimeChunks.densestSquare(seed.value(), p[0], p[1], 512, 4);
        c.println("  Slime chunks within 128 blocks: " + c.good(Integer.toString(slime)));
        c.println("  Best 4x4 slime farm within 512: " + best.count() + " slime chunks around " + best.centerBlockX() + ", " + best.centerBlockZ());
        return 0;
    }

    // ------------------------------------------------------------------ world files

    private int world(List<String> raw, Console c) throws IOException {
        Args a = Args.parse(raw, Set.of(), Set.of("all"));
        a.maxPositional(1);
        Path p = Path.of(a.positional(0, "world folder, level.dat or world_gen_settings.dat"));
        if (!Files.exists(p)) throw new UsageException("Nothing at " + p);
        io.github.edxx11.rbi.seed.WorldInfo w;
        try {
            w = io.github.edxx11.rbi.seed.WorldInfo.read(p);
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
        c.heading("World: " + w.levelName());
        c.println("  Version       " + w.version() + (w.dataVersion() > 0 ? c.dim("  (data version " + w.dataVersion() + ")") : ""));
        if (!w.server().isEmpty()) c.println("  Saved by      " + w.server());
        if (w.spawn() != null) c.println("  Spawn         " + w.spawn()[0] + ", " + w.spawn()[1] + ", " + w.spawn()[2]);
        c.println("  Seed          " + w.seed().map(x -> c.accent(Long.toString(x)) + c.dim("  from " + w.seedFile().map(Path::toString).orElse("")))
                .orElse(c.warn("not in these files")));
        if (!w.dataPacks().isEmpty()) {
            c.println("  Data packs    " + w.dataPacks().size() + ":");
            int show = a.flag("all") ? w.dataPacks().size() : Math.min(8, w.dataPacks().size());
            w.dataPacks().subList(0, show).forEach(dp -> c.println(c.dim("                  " + dp)));
            if (show < w.dataPacks().size()) c.println(c.dim("                  ... and " + (w.dataPacks().size() - show) + " more (--all)"));
        }
        for (String n : w.notes()) c.println(c.warn("  ! ") + n);
        w.seed().ifPresent(x -> {
            c.println();
            c.println(c.dim("  Next: rbi seed info " + x + (w.spawn() != null ? " --near " + w.spawn()[0] + "," + w.spawn()[2] : "")
                    + "   ·   rbi vault add " + x + " --name \"" + w.levelName() + "\""));
        });
        return w.seed().isPresent() ? 0 : 1;
    }

    // ------------------------------------------------------------------ structures

    private int structures(List<String> raw, Console c) throws IOException {
        Args a = Args.parse(raw, Set.of("version", "near", "radius", "type", "limit", "format", "out"), Set.of("tp"));
        WorldSeed seed = seedArg(a);
        McVersion v = version(a);
        int[] p = a.point("near");
        int radius = a.intOption("radius", 2000, 1, StructureLocator.MAX_RADIUS);
        int limit = a.intOption("limit", 50, 1, 100_000);
        List<StructureAttempt> list = new StructureLocator(seed.value(), v).around(types(a, v), p[0], p[1], radius);
        boolean tp = a.flag("tp");
        List<List<String>> rows = new ArrayList<>();
        for (StructureAttempt at : list.subList(0, Math.min(limit, list.size()))) {
            List<String> r = new ArrayList<>(List.of(at.type().displayName(), Integer.toString(at.blockX()), Integer.toString(at.blockZ()),
                    Long.toString(Math.round(at.distance())), at.chunk().x() + ", " + at.chunk().z()));
            if (tp) r.add(at.teleportCommand());
            rows.add(r);
        }
        List<String> head = new ArrayList<>(List.of("Structure", "X", "Z", "Blocks", "Chunk"));
        if (tp) head.add("Teleport");
        if (format(a) == Table.Format.TEXT && a.option("out").isEmpty()) {
            c.heading(list.size() + " structure attempts within " + radius + " blocks of " + p[0] + ", " + p[1]
                    + (list.size() > limit ? " (showing " + limit + ")" : ""));
        }
        emit(new Table(head, rows, 1, 2, 3), a, c);
        return 0;
    }

    // ------------------------------------------------------------------ slime

    private int slime(List<String> raw, Console c) throws IOException {
        Args a = Args.parse(raw, Set.of("near", "radius", "format", "out"), Set.of());
        WorldSeed seed = seedArg(a);
        int[] p = a.point("near");
        int radius = a.intOption("radius", 160, 16, 2000);
        List<ChunkPos> chunks = SlimeChunks.around(seed.value(), p[0], p[1], radius);
        if (format(a) != Table.Format.TEXT || a.option("out").isPresent()) {
            List<List<String>> rows = chunks.stream().map(ch -> List.of(Integer.toString(ch.x()), Integer.toString(ch.z()),
                    Integer.toString(ch.minBlockX()), Integer.toString(ch.minBlockZ()), Long.toString(Math.round(ch.distanceTo(p[0], p[1]))))).toList();
            emit(new Table(List.of("Chunk X", "Chunk Z", "Block X", "Block Z", "Blocks"), rows, 0, 1, 2, 3, 4), a, c);
            return 0;
        }
        c.heading(chunks.size() + " slime chunks within " + radius + " blocks of " + p[0] + ", " + p[1]);
        Set<ChunkPos> set = new HashSet<>(chunks);
        ChunkPos centre = ChunkPos.ofBlock(p[0], p[1]);
        int r = Math.floorDiv(radius, 16);
        c.println(c.dim("  north is up · # slime chunk · + you · each character is one chunk"));
        for (int z = centre.z() - r; z <= centre.z() + r; z++) {
            StringBuilder line = new StringBuilder("  ");
            for (int x = centre.x() - r; x <= centre.x() + r; x++) {
                ChunkPos ch = new ChunkPos(x, z);
                if (ch.equals(centre)) line.append(c.red("+"));
                else if (set.contains(ch)) line.append(c.good("#"));
                else line.append(c.dim("·"));
            }
            c.println(line.toString());
        }
        SlimeChunks.Cluster best = SlimeChunks.densestSquare(seed.value(), p[0], p[1], radius, 4);
        c.println();
        c.println("  Best 4x4 farm spot: " + best.count() + " slime chunks, centred on " + best.centerBlockX() + ", " + best.centerBlockZ()
                + c.dim("  (slimes spawn below Y 40 in these chunks)"));
        return 0;
    }

    // ------------------------------------------------------------------ groups

    private int groups(List<String> raw, Console c) throws IOException {
        Args a = Args.parse(raw, Set.of("version", "near", "radius", "type", "size", "afk", "limit", "format", "out"), Set.of());
        WorldSeed seed = seedArg(a);
        McVersion v = version(a);
        int[] p = a.point("near");
        List<StructureType> ts = types(a, v);
        if (ts.size() != 1 || a.list("type").isEmpty()) {
            throw new UsageException("Give one --type, e.g. --type swamp_hut (also good: monument, outpost).");
        }
        int radius = a.intOption("radius", 5000, 100, StructureLocator.MAX_RADIUS);
        int size = a.intOption("size", 2, 2, 4);
        int afk = a.intOption("afk", (int) GroupFinder.DEFAULT_AFK_RADIUS, 16, 256);
        List<StructureGroup> gs;
        try {
            gs = new GroupFinder(seed.value(), v).find(ts.getFirst(), p[0], p[1], radius, size, afk);
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
        int limit = a.intOption("limit", 20, 1, 1000);
        List<List<String>> rows = new ArrayList<>();
        for (StructureGroup g : gs.subList(0, Math.min(limit, gs.size()))) {
            rows.add(List.of(g.label(), Math.round(g.spot().x()) + ", " + Math.round(g.spot().z()),
                    Long.toString(Math.round(g.spot().radius())), Long.toString(Math.round(g.distance())),
                    String.join("  ", g.members().stream().map(m -> m.blockX() + "," + m.blockZ()).toList())));
        }
        if (format(a) == Table.Format.TEXT && a.option("out").isEmpty()) {
            c.heading(gs.size() + " groups of " + size + "+ " + ts.getFirst().displayName().toLowerCase(Locale.ROOT) + "s within " + radius + " blocks");
            if (gs.isEmpty()) {
                c.println(c.dim("  None. Try a bigger --radius, a smaller --size, or another seed (rbi seed search --require group:swamp_hut:5000:4)."));
                return 0;
            }
        }
        emit(new Table(List.of("Group", "AFK spot", "Spread", "Blocks away", "Structures"), rows, 2, 3), a, c);
        if (format(a) == Table.Format.TEXT) {
            c.println(c.dim("  Spread = blocks from the AFK spot to the furthest structure's chunk centre. Check the exact layout in game before building."));
        }
        return 0;
    }

    // ------------------------------------------------------------------ search

    private int search(List<String> raw, Console c) throws IOException {
        Args a = Args.parse(raw, Set.of("require", "count", "from", "to", "file", "max", "search-id", "version", "near", "format", "out", "save"), Set.of());
        a.maxPositional(0);
        McVersion v = version(a);
        int[] p = a.point("near");
        SeedSearch search;
        try {
            search = new SeedSearch(FilterParser.parseAll(a.all("require")), new SearchContext(v, p[0], p[1]));
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
        SeedSource source;
        if (a.option("file").isPresent()) {
            Path f = Path.of(a.option("file").get());
            if (!Files.isRegularFile(f)) throw new UsageException("No file at " + f);
            List<WorldSeed> seeds = new ArrayList<>();
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                String t = line.strip();
                if (!t.isEmpty() && !t.startsWith("#")) seeds.add(WorldSeed.parse(t));
            }
            if (seeds.isEmpty()) throw new UsageException(f + " has no seeds (one per line).");
            source = new SeedSource.Listed(seeds);
        } else if (a.option("from").isPresent() || a.option("to").isPresent()) {
            long from = a.longOption("from", 0, Long.MIN_VALUE, Long.MAX_VALUE);
            long to = a.longOption("to", from + 99_999, Long.MIN_VALUE, Long.MAX_VALUE);
            try {
                source = new SeedSource.Range(from, to);
            } catch (IllegalArgumentException e) {
                throw new UsageException(e.getMessage());
            }
        } else {
            long id = a.option("search-id").isPresent() ? a.longOption("search-id", 0, Long.MIN_VALUE, Long.MAX_VALUE) : new SecureRandom().nextLong();
            source = new SeedSource.Random(a.longOption("count", 100_000, 1, 10_000_000_000L), id);
        }
        int max = a.intOption("max", 10, 1, 10_000);
        boolean text = format(a) == Table.Format.TEXT && a.option("out").isEmpty();
        if (text) {
            c.heading("Surveying " + source.describe() + " for: " + String.join(" + ", search.filters().stream().map(f -> f.describe()).toList()));
        }
        SeedSearch.Result r = search.run(source, max);
        List<List<String>> rows = r.matches().stream().map(m -> List.of(Long.toString(m.seed()), String.join("; ", m.details()))).toList();
        if (text && rows.isEmpty()) {
            c.println(c.warn("  No matching seeds in " + String.format(Locale.ROOT, "%,d", r.checked()) + ". Loosen a filter or check more seeds (--count)."));
        } else {
            emit(new Table(List.of("Seed", "Found"), rows), a, c);
        }
        if (text) {
            c.println(c.dim(String.format(Locale.ROOT, "  Checked %,d seeds in %.1f s (%,.0f a second).", r.checked(), r.took().toMillis() / 1000.0, r.seedsPerSecond())));
        }
        if (a.option("save").isPresent() && !r.matches().isEmpty()) {
            int added = VaultCommand.saveMatches(r.matches(), a.option("save").get(), v);
            c.println(c.good("  Saved " + added + " new seed(s) to the vault with the tag \"" + a.option("save").get() + "\"."));
        }
        return 0;
    }

    // ------------------------------------------------------------------ random, map, types

    private int random(List<String> raw, Console c) {
        Args a = Args.parse(raw, Set.of("count"), Set.of());
        a.maxPositional(0);
        int n = a.intOption("count", 10, 1, 100_000);
        SecureRandom rng = new SecureRandom();
        for (int i = 0; i < n; i++) c.println(Long.toString(WorldSeed.random(rng).value()));
        return 0;
    }

    private int map(List<String> raw, Console c) {
        Args a = Args.parse(raw, Set.of("version", "near", "radius", "type", "out", "size"), Set.of("no-slime"));
        WorldSeed seed = seedArg(a);
        McVersion v = version(a);
        int[] p = a.point("near");
        List<StructureType> ts = a.list("type").isEmpty()
                ? StructureType.in(v).stream().filter(StructureType::usesRegions).toList()
                : types(a, v);
        String svg;
        try {
            svg = SvgMap.render(new SvgMap.Options(seed.value(), v, p[0], p[1], a.intOption("radius", 1500, 16, SvgMap.MAX_RADIUS),
                    ts, !a.flag("no-slime"), a.intOption("size", 1000, 200, 4000)));
        } catch (IllegalArgumentException e) {
            throw new UsageException(e.getMessage());
        }
        Path out = Path.of(a.option("out", "seed-" + seed.value() + ".svg"));
        AtomicFiles.writeString(out, svg, false);
        c.println(c.good("Map saved to " + out.toAbsolutePath()) + c.dim("  (open it in a web browser)"));
        return 0;
    }

    private int types(List<String> raw, Console c) {
        Args a = Args.parse(raw, Set.of("version"), Set.of());
        McVersion v = version(a);
        List<List<String>> rows = new ArrayList<>();
        for (StructureType t : StructureType.values()) {
            rows.add(List.of(t.id(), t.displayName(), t.usesRegions() ? t.spacing(v) + " / " + t.separation() : "1% of chunks",
                    t.since().label() + "+", t.existsIn(v) ? "" : "not in " + v.label(), t.biomes()));
        }
        c.table(List.of("Name", "Structure", "Spacing / gap (chunks)", "Since", "", "Biomes"), rows);
        return 0;
    }
}
