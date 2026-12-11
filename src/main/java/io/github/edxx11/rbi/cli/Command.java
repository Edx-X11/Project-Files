package io.github.edxx11.rbi.cli;

import java.util.List;

/** A top-level {@code rbi} command. */
public interface Command {

    /** The word typed after {@code rbi}. */
    String name();

    /** One line for the command list. */
    String summary();

    /** Full help, shown by {@code rbi help <name>}. */
    String help();

    /**
     * Runs the command.
     *
     * @return the exit code (0 for success)
     * @throws UsageException for mistakes in how it was typed
     */
    int run(List<String> args, Console console) throws Exception;

    /** Splits off a sub-command word, with a helpful error when it's missing or unknown. */
    static String sub(List<String> args, List<String> known, String command) {
        if (args.isEmpty() || args.getFirst().startsWith("--")) {
            throw new UsageException("Say what to do: rbi " + command + " <" + String.join("|", known) + ">. See: rbi help " + command);
        }
        String s = args.getFirst();
        if (!known.contains(s)) {
            throw new UsageException("Unknown: rbi " + command + " " + s + ". Choose one of: " + String.join(", ", known));
        }
        return s;
    }
}
