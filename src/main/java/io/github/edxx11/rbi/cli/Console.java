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

    /** Whether output is coloured. */
    public boolean colour() {
        return colour;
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
