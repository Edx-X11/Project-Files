package io.github.edxx11.rbi.report;

import io.github.edxx11.rbi.archive.ArchiveEntry;

/**
 * BaaBucks: RBIndustries' entirely fictional in-house currency, used to put a (silly) value on the archive.
 * The rates are made up and fixed, so the same files are always worth the same.
 */
public final class BaaBucks {

    /** Every file is worth something just for existing. */
    public static final long PER_FILE = 5;
    /** Text files: 1 BaaBuck per 10 lines. */
    public static final long LINES_PER_BUCK = 10;
    /** Binary files: 1 BaaBuck per 10 KB. */
    public static final long BYTES_PER_BUCK = 10 * 1024;
    /** OW2 takes a cut of everything, obviously. */
    public static final double OW2_CUT = 0.13;

    private BaaBucks() {
    }

    public static long value(ArchiveEntry e) {
        long body = e.isText() ? e.lines() / LINES_PER_BUCK : e.bytes() / BYTES_PER_BUCK;
        return PER_FILE + body;
    }

    public static String format(long bucks) {
        return String.format(java.util.Locale.ROOT, "%,d BB", bucks);
    }
}
