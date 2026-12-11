package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.library.SavedSeed;
import io.github.edxx11.rbi.library.SeedLibrary;
import io.github.edxx11.rbi.search.SeedSearch;
import io.github.edxx11.rbi.seed.WorldSeed;
import io.github.edxx11.rbi.structure.McVersion;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** {@code rbi vault ...}: the Marshintine Seed Vault, your saved Minecraft seeds. */
public final class VaultCommand implements Command {

    private static final List<String> SUBS = List.of("add", "list", "find", "show", "remove", "tag", "note", "export", "import");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());

    @Override
    public String name() {
        return "vault";
    }

    @Override
    public String summary() {
        return "The Marshintine Seed Vault: save, tag and find Minecraft seeds";
    }

    @Override
    public String help() {
        return """
                rbi vault <what> ...   your saved Minecraft seeds (kept in ~/.rbi/seed-vault.json, or $RBI_HOME)

                  add <seed> [--name N] [--notes TEXT] [--tag a,b] [--version 1.21]
                  list [--tag T] [--format text|csv|json|md] [--out FILE]
                  find <text>                     search names, notes, tags and numbers
                  show <seed>
                  remove <seed>
                  tag <seed> a,b [--remove]       add (or remove) tags
                  note <seed> TEXT                replace the notes
                  export [--format md|csv|json] --out FILE
                  import FILE                     merge another vault file in

                Shared: --vault FILE to use a different vault file.
                """;
    }

    static SeedLibrary open(Args a) {
        return SeedLibrary.open(a.option("vault").map(Path::of).orElse(SeedLibrary.defaultFile()));
    }

    /** Used by {@code rbi seed search --save}. */
    static int saveMatches(List<SeedSearch.Match> matches, String tag, McVersion v) {
        SeedLibrary lib = SeedLibrary.open(SeedLibrary.defaultFile());
        int added = 0;
        for (SeedSearch.Match m : matches) {
            if (lib.put(new SavedSeed(m.seed(), null, null, String.join("; ", m.details()), List.of(tag), v.label(), Instant.now()))) {
                added++;
            }
        }
        lib.save();
        return added;
    }

    @Override
    public int run(List<String> all, Console c) throws IOException {
        String sub = Command.sub(all, SUBS, "vault");
        List<String> raw = all.subList(1, all.size());
        Args a = Args.parse(raw, Set.of("name", "notes", "tag", "version", "format", "out", "vault"), Set.of("remove"));
        SeedLibrary lib = open(a);
        switch (sub) {
            case "add" -> {
                WorldSeed s = SeedCommand.seedArg(a);
                String v = a.option("version").map(x -> SeedCommand.version(a).label()).orElse("");
                boolean fresh = lib.put(new SavedSeed(s.value(), s.kind() == WorldSeed.Kind.TEXT ? s.input() : null,
                        a.option("name", null), a.option("notes", ""), a.list("tag"), v, Instant.now()));
                lib.save();
                c.println(c.good((fresh ? "Filed " : "Updated ") + s.describe() + " in the vault."));
            }
            case "list" -> {
                a.maxPositional(0);
                List<SavedSeed> list = a.option("tag").isPresent() ? lib.withTag(a.option("tag").get()) : lib.all();
                print(list, a, c, lib.size() == 0 ? "The vault is empty. Add one: rbi vault add <seed> --name \"Spawn village\"" : "Nothing with that tag.");
            }
            case "find" -> {
                String q = String.join(" ", a.positional());
                if (q.isBlank()) throw new UsageException("Give something to look for: rbi vault find village");
                print(lib.search(q), a, c, "Nothing matches \"" + q + "\".");
            }
            case "show" -> {
                SavedSeed s = lib.get(SeedCommand.seedArg(a).value()).orElseThrow(() -> new UsageException("That seed isn't in the vault."));
                c.heading(s.name());
                c.println("  Seed     " + s.seed() + (s.input() != null ? c.dim("  (from \"" + s.input() + "\")") : ""));
                c.println("  Tags     " + (s.tags().isEmpty() ? c.dim("none") : String.join(", ", s.tags())));
                c.println("  Version  " + (s.version().isEmpty() ? c.dim("not set") : s.version()));
                c.println("  Saved    " + DAY.format(s.added()));
                if (!s.notes().isEmpty()) c.println("  Notes    " + s.notes());
            }
            case "remove" -> {
                long seed = SeedCommand.seedArg(a).value();
                if (!lib.remove(seed)) throw new UsageException("That seed isn't in the vault.");
                lib.save();
                c.println(c.good("Removed " + seed + " from the vault."));
            }
            case "tag" -> {
                a.maxPositional(2);
                long seed = WorldSeed.parse(a.positional(0, "seed")).value();
                List<String> tags = List.of(a.positional(1, "tags (comma separated)").split(","));
                SavedSeed s = lib.get(seed).orElseThrow(() -> new UsageException("That seed isn't in the vault."));
                List<String> next = new ArrayList<>(s.tags());
                if (a.flag("remove")) next.removeAll(SavedSeed.normaliseTags(tags)); else next.addAll(tags);
                lib.replace(s.withTags(next));
                lib.save();
                c.println(c.good("Tags now: " + String.join(", ", lib.get(seed).orElseThrow().tags())));
            }
            case "note" -> {
                if (a.positional().size() < 2) throw new UsageException("Usage: rbi vault note <seed> \"text\"");
                long seed = WorldSeed.parse(a.positional().getFirst()).value();
                SavedSeed s = lib.get(seed).orElseThrow(() -> new UsageException("That seed isn't in the vault."));
                lib.replace(s.withNotes(String.join(" ", a.positional().subList(1, a.positional().size()))));
                lib.save();
                c.println(c.good("Notes saved."));
            }
            case "export" -> {
                a.maxPositional(0);
                if (a.option("out").isEmpty()) throw new UsageException("Give a file: rbi vault export --format md --out seeds.md");
                SeedCommand.emit(table(lib.all()), a, c);
            }
            default -> {
                a.maxPositional(1);
                int n = lib.importFrom(Path.of(a.positional(0, "vault file to import")));
                lib.save();
                c.println(c.good("Imported " + n + " new seed(s). The vault now holds " + lib.size() + "."));
            }
        }
        return 0;
    }

    private static void print(List<SavedSeed> list, Args a, Console c, String empty) throws IOException {
        if (list.isEmpty() && a.option("format").isEmpty()) {
            c.println(c.dim(empty));
            return;
        }
        SeedCommand.emit(table(list), a, c);
    }

    static Table table(List<SavedSeed> list) {
        List<List<String>> rows = list.stream().map(s -> List.of(Long.toString(s.seed()), s.name(), String.join(", ", s.tags()),
                s.version(), DAY.format(s.added()), s.notes())).toList();
        return new Table(List.of("Seed", "Name", "Tags", "Version", "Saved", "Notes"), rows);
    }
}
