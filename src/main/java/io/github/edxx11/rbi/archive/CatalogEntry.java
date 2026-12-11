package io.github.edxx11.rbi.archive;

/**
 * One file in a catalogue.
 *
 * @param path     path relative to the catalogue root, with {@code /} separators
 * @param language what kind of file it is
 * @param bytes    size
 * @param lines    line count for text files, or -1 for binary files
 * @param sha256   content hash (hex), used to spot duplicates
 */
public record CatalogEntry(String path, String language, long bytes, long lines, String sha256) {

    public boolean isText() {
        return lines >= 0;
    }

    /** The folder part of the path ("" at the root). */
    public String folder() {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }
}
