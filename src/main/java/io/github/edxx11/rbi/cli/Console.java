package io.github.edxx11.rbi.cli;

import java.io.PrintStream;
import java.util.List;

/** Terminal output in the RBIndustries dusk palette (amber headings, RedBaa red, BlueBaa teal, cream). */
public final class Console {

    private static final String RESET = "\u001b[0m";
    private final PrintStream out;
    private final PrintStream err;
    private final boolean colour;

    public Console(PrintStream out, PrintStream err, boolean colour) {
        this.out = out;
        this.err = err;
        this.colour = colour;
    }

    /** Colours on for a real terminal, off when piped, when NO_COLOR is set, or for TERM=dumb. */
    public static boolean colourByDefault() {
        return System.console() != null && System.getenv("NO_COLOR") == null && !"dumb".equals(System.getenv("TERM"));
    }

    /** Where answers to questions come from (System.in; tests swap it). */
    private static java.io.BufferedReader input = new java.io.BufferedReader(
            new java.io.InputStreamReader(System.in, java.nio.charset.StandardCharsets.UTF_8));

    static void useInput(java.io.Reader r) {
        input = new java.io.BufferedReader(r);
    }

    /** Asks a question and reads one line; empty when there's nobody to answer (end of input). */
    public String ask(String question) {
        out.print(question);
        out.flush();
        try {
            String line = input.readLine();
            return line == null ? "" : line.strip();
        } catch (java.io.IOException e) {
            return "";
        }
    }

    /** A yes/no question where only an explicit yes counts. */
    public boolean confirm(String question) {
        String a = ask(question + " [y/N] ").toLowerCase(java.util.Locale.ROOT);
        return a.equals("y") || a.equals("yes");
    }

    public PrintStream err() {
        return err;
    }

    public PrintStream out() {
        return out;
    }

    public void println(String s) {
        out.println(s);
    }

    public void println() {
        out.println();
    }

    /** Whether output is coloured. */
    public boolean colour() {
        return colour;
    }

    public void heading(String s) {
        out.println(paint("1;38;2;224;164;88", s));
    }

    public String accent(String s) {
        return paint("38;2;243;230;211", s);
    }

    /** RedBaa red. */
    public String red(String s) {
        return paint("38;2;200;65;75", s);
    }

    /** BlueBaa teal. */
    public String teal(String s) {
        return paint("38;2;79;163;168", s);
    }

    public String good(String s) {
        return paint("38;2;79;163;168", s);
    }

    public String warn(String s) {
        return paint("38;2;224;164;88", s);
    }

    public String dim(String s) {
        return paint("38;2;168;149;127", s);
    }

    /** A bold title in the main text colour. */
    public String heading2(String s) {
        return paint("1;38;2;241;223;227", s);
    }

    public String bold(String s) {
        return paint("1", s);
    }

    /** Any colour, as six hex digits (rrggbb). */
    public String hex(String rrggbb, String s) {
        int v = Integer.parseInt(rrggbb, 16);
        return paint("38;2;" + (v >> 16 & 255) + ";" + (v >> 8 & 255) + ";" + (v & 255), s);
    }

    public void error(String s) {
        err.println(colour ? "\u001b[38;2;200;65;75m" + s + RESET : s);
    }

    private String paint(String code, String s) {
        return colour ? "\u001b[" + code + "m" + s + RESET : s;
    }

    /**
     * Prints a table with aligned columns.
     *
     * @param rightAligned column indexes to right-align (numbers)
     */
    public void table(List<String> headers, List<List<String>> rows, int... rightAligned) {
        int[] w = new int[headers.size()];
        for (int i = 0; i < headers.size(); i++) w[i] = headers.get(i).length();
        for (List<String> r : rows) {
            for (int i = 0; i < r.size() && i < w.length; i++) w[i] = Math.max(w[i], r.get(i).length());
        }
        out.println(paint("1", format(headers, w, rightAligned)));
        StringBuilder rule = new StringBuilder();
        for (int i = 0; i < w.length; i++) rule.append(i > 0 ? "  " : "").append("─".repeat(w[i]));
        out.println(dim(rule.toString()));
        for (List<String> r : rows) out.println(format(r, w, rightAligned));
    }

    private static String format(List<String> cells, int[] w, int[] right) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            String c = i < cells.size() ? cells.get(i) : "";
            boolean r = false;
            for (int x : right) r |= x == i;
            if (i > 0) sb.append("  ");
            String pad = " ".repeat(Math.max(0, w[i] - c.length()));
            sb.append(r ? pad + c : (i == w.length - 1 ? c : c + pad));
        }
        return sb.toString();
    }
}
