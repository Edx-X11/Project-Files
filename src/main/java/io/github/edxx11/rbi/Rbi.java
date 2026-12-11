package io.github.edxx11.rbi;

import io.github.edxx11.rbi.cli.ArchiveCommand;
import io.github.edxx11.rbi.cli.Command;
import io.github.edxx11.rbi.cli.Console;
import io.github.edxx11.rbi.cli.CrateCommand;
import io.github.edxx11.rbi.cli.SeedCommand;
import io.github.edxx11.rbi.cli.ServeCommand;
import io.github.edxx11.rbi.cli.StatusCommand;
import io.github.edxx11.rbi.cli.UsageException;
import io.github.edxx11.rbi.cli.VaultCommand;

import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * {@code rbi}: the RBIndustries Corporate Archive. Manufacturer of anything and everything.
 *
 * <p>Exit codes: 0 done, 1 something went wrong, 2 the command was typed wrong.
 */
public final class Rbi {

    public static final String VERSION = "2.0.0";

    private static final List<Command> COMMANDS = List.of(new StatusCommand(), new ArchiveCommand(), new CrateCommand(),
            new SeedCommand(), new VaultCommand(), new ServeCommand());

    private Rbi() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        System.exit(run(Arrays.asList(args), out, err, Console.colourByDefault()));
    }

    /** Runs a command line and returns the exit code (separate from {@link #main} so it can be tested). */
    public static int run(List<String> argList, PrintStream out, PrintStream err, boolean colourDefault) {
        List<String> args = new ArrayList<>(argList);
        boolean colour = colourDefault;
        if (args.remove("--no-color") | args.remove("--no-colour")) colour = false;
        if (args.remove("--color") | args.remove("--colour")) colour = true;
        Console c = new Console(out, err, colour);

        if (args.isEmpty() || args.getFirst().equals("help") || args.getFirst().equals("--help") || args.getFirst().equals("-h")) {
            if (args.size() > 1) {
                return find(args.get(1)).map(cmd -> {
                    c.println(cmd.help());
                    return 0;
                }).orElseGet(() -> {
                    c.error("No command called \"" + args.get(1) + "\".");
                    return 2;
                });
            }
            usage(c);
            return 0;
        }
        if (args.getFirst().equals("version") || args.getFirst().equals("--version")) {
            c.println("rbi " + VERSION + " (RBIndustries Corporate Archive, Java " + Runtime.version().feature() + ")");
            return 0;
        }
        Optional<Command> cmd = find(args.getFirst());
        if (cmd.isEmpty()) {
            c.error("Unknown command \"" + args.getFirst() + "\". Run: rbi help");
            return 2;
        }
        List<String> rest = args.subList(1, args.size());
        if (rest.contains("--help") || rest.contains("-h")) {
            c.println(cmd.get().help());
            return 0;
        }
        try {
            return cmd.get().run(rest, c);
        } catch (UsageException e) {
            c.error(e.getMessage());
            return 2;
        } catch (IllegalArgumentException | IllegalStateException | UncheckedIOException e) {
            c.error(e.getMessage());
            return 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 130;
        } catch (Exception e) {
            c.error("Something went wrong: " + e);
            return 1;
        }
    }

    private static Optional<Command> find(String name) {
        return COMMANDS.stream().filter(c -> c.name().equals(name)).findFirst();
    }

    private static void usage(Console c) {
        c.println("  " + c.red("R") + c.teal("B") + c.accent("INDUSTRIES") + c.dim(" Corporate Archive " + VERSION + "  ·  Manufacturer of anything and everything"));
        c.println();
        c.println("Usage: rbi <command> [options]");
        c.println();
        for (Command cmd : COMMANDS) {
            c.println("  " + c.accent(String.format("%-8s", cmd.name())) + cmd.summary());
        }
        c.println("  " + c.accent(String.format("%-8s", "help")) + "rbi help <command> for details");
        c.println("  " + c.accent(String.format("%-8s", "version")) + "show the version");
        c.println();
        c.println(c.dim("Start here:  rbi archive scan   then   rbi status"));
        c.println(c.dim("Seeds:       rbi seed info \"Marshintine\"   or   rbi seed search --require group:swamp_hut:3000:4"));
        c.println(c.dim("Colours follow your terminal; force them with --color or turn them off with --no-color (or NO_COLOR=1)."));
    }
}
