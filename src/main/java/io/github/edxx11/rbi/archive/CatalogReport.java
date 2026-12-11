package io.github.edxx11.rbi.archive;

import java.util.Locale;
import io.github.edxx11.rbi.util.Json;
import io.github.edxx11.rbi.util.Sizes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Writes a catalogue as Markdown (for {@code INDEX.md}) or JSON. */
public final class CatalogReport {

    private CatalogReport() {
    }

    public static String markdown(FileCatalog.Catalog c, String title) {
        return markdown(c, title, Map.of());
    }

    /** With filing from an archive database, the file tables also show each file's branch and owner. */
    public static String markdown(FileCatalog.Catalog c, String title, Map<String, ArchiveEntry> filing) {
        boolean filed = !filing.isEmpty();
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(title).append("\n\n");
        sb.append("_Made by `rbi archive report`. Re-run it after changing files; don't edit this file by hand._\n\n");
        sb.append(c.entries().size()).append(" files · ").append(String.format(Locale.ROOT, "%,d", c.totalLines()))
                .append(" lines · ").append(Sizes.human(c.totalBytes())).append("\n\n");

        sb.append("## By language\n\n| Language | Files | Lines | Size |\n| --- | ---: | ---: | ---: |\n");
        for (FileCatalog.LanguageTotal t : c.byLanguage()) {
            sb.append("| ").append(md(t.language())).append(" | ").append(t.files()).append(" | ")
                    .append(t.lines() > 0 ? String.format(Locale.ROOT, "%,d", t.lines()) : "–").append(" | ")
                    .append(Sizes.human(t.bytes())).append(" |\n");
        }

        List<List<CatalogEntry>> dups = c.duplicates();
        if (!dups.isEmpty()) {
            sb.append("\n## Identical files\n\n");
            for (List<CatalogEntry> group : dups) {
                sb.append("- ").append(group.stream().map(e -> "`" + e.path() + "`").reduce((a, b) -> a + " = " + b).orElse(""))
                        .append(" (").append(Sizes.human(group.getFirst().bytes())).append(")\n");
            }
        }

        sb.append("\n## Files\n");
        for (Map.Entry<String, List<CatalogEntry>> folder : c.byFolder().entrySet()) {
            sb.append("\n### ").append(folder.getKey().isEmpty() ? "(top level)" : md(folder.getKey())).append("\n\n");
            sb.append(filed ? "| File | Type | Lines | Size | Branch | Owner |\n| --- | --- | ---: | ---: | --- | --- |\n"
                    : "| File | Type | Lines | Size |\n| --- | --- | ---: | ---: |\n");
            for (CatalogEntry e : folder.getValue()) {
                String name = e.path().substring(e.folder().isEmpty() ? 0 : e.folder().length() + 1);
                sb.append("| [").append(md(name)).append("](").append(link(e.path())).append(") | ")
                        .append(md(e.language())).append(" | ").append(e.isText() ? String.format(Locale.ROOT, "%,d", e.lines()) : "binary")
                        .append(" | ").append(Sizes.human(e.bytes())).append(" |");
                if (filed) {
                    ArchiveEntry a = filing.get(e.path());
                    sb.append(' ').append(a == null || a.world() == null ? "" : md(a.world().branch())).append(" | ")
                            .append(a == null || a.owner() == null ? "" : a.owner().displayName()).append(" |");
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    public static String json(FileCatalog.Catalog c) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("files", c.entries().size());
        root.put("lines", c.totalLines());
        root.put("bytes", c.totalBytes());
        root.put("languages", c.byLanguage().stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("language", t.language());
            m.put("files", t.files());
            m.put("lines", t.lines());
            m.put("bytes", t.bytes());
            return m;
        }).toList());
        root.put("duplicates", c.duplicates().stream().map(g -> g.stream().map(CatalogEntry::path).toList()).toList());
        root.put("entries", c.entries().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("path", e.path());
            m.put("language", e.language());
            m.put("bytes", e.bytes());
            m.put("lines", e.isText() ? e.lines() : null);
            m.put("sha256", e.sha256());
            return m;
        }).toList());
        return Json.write(root);
    }

    private static String md(String s) {
        return s.replace("|", "\\|");
    }

    /** Markdown link target: spaces and brackets escaped so names like "TCP Client.c" work. */
    private static String link(String path) {
        return path.replace(" ", "%20").replace("(", "%28").replace(")", "%29");
    }
}
