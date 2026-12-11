package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.Rbi;
import io.github.edxx11.rbi.fetch.SystemInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/** {@code rbi baafetch}: gromfetch, RBIndustries edition. Your machine's details beside a Baa. */
public final class BaafetchCommand implements Command {

    /** The Baa. Wool, face and legs are painted separately; every line is the same width. */
    private static final String[] SHEEP = {
            "   .-~~~-.-~~~-.     ",
            "  (  ~   ~   ~  )_   ",
            " (  ~   RB    ~ (o o)",
            "  (  ~   ~   ~  )\\_/ ",
            "   `-~~~-'-~~~-'     ",
            "     ||      ||      ",
    };

    private final java.util.function.Supplier<SystemInfo> probe;

    public BaafetchCommand() {
        this(SystemInfo::probe);
    }

    BaafetchCommand(java.util.function.Supplier<SystemInfo> probe) {
        this.probe = probe;
    }

    @Override
    public String name() {
        return "baafetch";
    }

    @Override
    public String summary() {
        return "Show this machine's OS, CPU, memory and GPUs beside a Baa (gromfetch, RBI edition)";
    }

    @Override
    public String help() {
        return """
                rbi baafetch [--baa red|blue] [--plain]

                gromfetch, RBIndustries edition: OS, kernel, uptime, CPU, cores, memory and every GPU,
                read the same way gromfetch reads them, beside a Baa in company colours.

                  --baa red|blue  RedBaa (default) or BlueBaa wool
                  --plain         gromfetch's exact output: no Baa, no colour, easy to paste or parse

                Works on Linux, Windows and macOS. On Linux the GPU names come from lspci (pciutils).
                Show it in every new terminal:  echo 'rbi baafetch' >> ~/.bashrc
                """;
    }

    @Override
    public int run(List<String> raw, Console c) {
        Args a = Args.parse(raw, Set.of("baa"), Set.of("plain"));
        a.maxPositional(0);
        String baa = a.option("baa", "red").toLowerCase(java.util.Locale.ROOT);
        if (!baa.equals("red") && !baa.equals("blue")) {
            throw new UsageException("--baa is red or blue (RedBaa or BlueBaa).");
        }
        SystemInfo s = probe.get();

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"OS", s.os()});
        rows.add(new String[]{"Kernel", s.kernel()});
        rows.add(new String[]{"Uptime", SystemInfo.uptime(s.uptimeSeconds())});
        rows.add(new String[]{"CPU", s.cpu()});
        rows.add(new String[]{"Cores", s.coresLine()});
        rows.add(new String[]{"Memory", s.memoryLine()});
        if (s.gpus().isEmpty()) rows.add(new String[]{"GPU", SystemInfo.UNKNOWN});
        for (String g : s.gpus()) rows.add(new String[]{"GPU", g});

        if (a.flag("plain")) {
            String rule = "-".repeat(48);
            c.println(rule);
            for (String[] r : rows) c.println(r[0] + ": " + r[1]);
            c.println(rule);
            return 0;
        }

        UnaryOperator<String> wool = baa.equals("red") ? c::red : c::teal;
        List<String> info = new ArrayList<>();
        String who = s.user() + "@" + s.host();
        info.add(wool.apply(s.user()) + c.dim("@") + wool.apply(s.host()));
        info.add(c.dim("─".repeat(Math.max(who.length(), 12))));
        for (String[] r : rows) info.add(c.warn(String.format("%-7s", r[0])) + " " + r[1]);
        info.add(c.warn(String.format("%-7s", "rbi")) + " " + Rbi.VERSION + c.dim(" on Java " + Runtime.version().feature()));
        if (c.colour()) {
            info.add("");
            info.add(c.red("███") + c.teal("███") + c.warn("███") + c.accent("███") + c.dim("███"));
        }

        c.println();
        for (int i = 0; i < Math.max(SHEEP.length, info.size()); i++) {
            String art = i < SHEEP.length ? paintSheep(SHEEP[i], c, wool) : " ".repeat(SHEEP[0].length());
            c.println((" " + art + "  " + (i < info.size() ? info.get(i) : "")).stripTrailing());
        }
        c.println();
        return 0;
    }

    /** Wool in the Baa's colour, a cream face, an R-and-B brand on the side and dim legs. */
    private static String paintSheep(String line, Console c, UnaryOperator<String> wool) {
        if (line.contains("||")) return c.dim(line);
        char[] kind = new char[line.length()];
        java.util.Arrays.fill(kind, 'w');
        mark(line, "(o o)", 0, kind, 'f');
        mark(line, "\\_/", 0, kind, 'f');
        mark(line, ")_", 1, kind, 'f');   // the top of the head
        mark(line, "RB", 0, kind, 'r');
        int b = line.indexOf("RB");
        if (b >= 0) kind[b + 1] = 'b';
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < line.length(); ) {
            int j = i;
            while (j < line.length() && kind[j] == kind[i]) j++;
            String run = line.substring(i, j);
            sb.append(switch (kind[i]) {
                case 'f' -> c.accent(run);
                case 'r' -> c.red(run);
                case 'b' -> c.teal(run);
                default -> wool.apply(run);
            });
            i = j;
        }
        return sb.toString();
    }

    private static void mark(String line, String token, int skip, char[] kind, char k) {
        int at = line.indexOf(token);
        if (at < 0) return;
        for (int i = at + skip; i < at + token.length(); i++) kind[i] = k;
    }
}
