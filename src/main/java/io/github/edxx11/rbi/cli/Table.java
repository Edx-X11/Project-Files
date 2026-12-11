package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.util.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Rows of results that can be printed or saved as CSV, JSON or Markdown. */
public record Table(List<String> headers, List<List<String>> rows, int... rightAligned) {

    public enum Format {
        TEXT, CSV, JSON, MARKDOWN;

        public static Format parse(String s) {
            return switch (s.toLowerCase(Locale.ROOT)) {
                case "text", "txt", "table" -> TEXT;
                case "csv" -> CSV;
                case "json" -> JSON;
                case "md", "markdown" -> MARKDOWN;
                default -> throw new UsageException("--format must be text, csv, json or md, not \"" + s + "\".");
            };
        }
    }

    public Table {
        headers = List.copyOf(headers);
        rows = rows.stream().map(List::copyOf).toList();
    }

    public String csv() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", headers.stream().map(Table::csvCell).toList())).append('\n');
        for (List<String> r : rows) sb.append(String.join(",", r.stream().map(Table::csvCell).toList())).append('\n');
        return sb.toString();
    }

    /** RFC 4180 quoting; cells starting with = + - @ get a leading ' so spreadsheets don't run them as formulas. */
    static String csvCell(String s) {
        String v = s == null ? "" : s;
        if (!v.isEmpty() && "=+@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    public String json() {
        List<Map<String, String>> list = rows.stream().map(r -> {
            Map<String, String> m = new LinkedHashMap<>();
            for (int i = 0; i < headers.size(); i++) m.put(key(headers.get(i)), i < r.size() ? r.get(i) : "");
            return m;
        }).toList();
        return Json.write(list);
    }

    public String markdown() {
        StringBuilder sb = new StringBuilder();
        sb.append("| ").append(String.join(" | ", headers)).append(" |\n|");
        for (int i = 0; i < headers.size(); i++) {
            boolean right = false;
            for (int x : rightAligned) right |= x == i;
            sb.append(right ? " ---: |" : " --- |");
        }
        sb.append('\n');
        for (List<String> r : rows) sb.append("| ").append(String.join(" | ", r.stream().map(c -> c.replace("|", "\\|")).toList())).append(" |\n");
        return sb.toString();
    }

    public void print(Console console, Format format) {
        switch (format) {
            case TEXT -> console.table(headers, rows, rightAligned);
            case CSV -> console.out().print(csv());
            case JSON -> console.out().print(json());
            case MARKDOWN -> console.out().print(markdown());
        }
    }

    public String render(Format format) {
        return switch (format) {
            case CSV -> csv();
            case JSON -> json();
            case MARKDOWN, TEXT -> markdown();
        };
    }

    private static String key(String header) {
        String[] words = header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim().split("\\s+");
        StringBuilder sb = new StringBuilder(words[0]);
        for (int i = 1; i < words.length; i++) {
            if (!words[i].isEmpty()) sb.append(Character.toUpperCase(words[i].charAt(0))).append(words[i].substring(1));
        }
        return sb.toString();
    }
}
