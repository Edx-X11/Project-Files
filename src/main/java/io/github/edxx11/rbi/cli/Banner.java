package io.github.edxx11.rbi.cli;

/** The RBIndustries seal, in text. */
final class Banner {
    private Banner() {
    }

    static void print(Console c) {
        c.println("  " + c.red("R") + c.teal("B") + c.accent("INDUSTRIES") + c.dim("  ·  ") + c.warn("Manufacturer of anything and everything"));
        c.println(c.dim("  Est. Edinburgh · Headquartered in Marshintine · Founded by ") + c.red("RedBaa") + c.dim(" & ") + c.teal("BlueBaa"));
        c.println();
    }
}
