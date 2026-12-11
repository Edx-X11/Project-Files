package io.github.edxx11.rbi.archive;

import java.util.Locale;
import java.util.Map;

/** Works out what a file is from its name. */
public final class Language {

    private static final Map<String, String> BY_EXTENSION = Map.ofEntries(
            Map.entry("java", "Java"), Map.entry("kt", "Kotlin"), Map.entry("js", "JavaScript"),
            Map.entry("mjs", "JavaScript"), Map.entry("ts", "TypeScript"), Map.entry("py", "Python"),
            Map.entry("lua", "Lua"), Map.entry("rs", "Rust"), Map.entry("c", "C"), Map.entry("h", "C"),
            Map.entry("cpp", "C++"), Map.entry("cc", "C++"), Map.entry("hpp", "C++"), Map.entry("asm", "Assembly"),
            Map.entry("s", "Assembly"), Map.entry("bas", "BASIC"), Map.entry("html", "HTML"), Map.entry("htm", "HTML"),
            Map.entry("css", "CSS"), Map.entry("json", "JSON"), Map.entry("mcmeta", "Minecraft pack metadata"),
            Map.entry("md", "Markdown"), Map.entry("txt", "Text"), Map.entry("toml", "TOML"), Map.entry("xml", "XML"),
            Map.entry("yml", "YAML"), Map.entry("yaml", "YAML"), Map.entry("sh", "Shell"), Map.entry("bat", "Batch"),
            Map.entry("ps1", "PowerShell"), Map.entry("nix", "Nix"), Map.entry("png", "Image"), Map.entry("jpg", "Image"),
            Map.entry("jpeg", "Image"), Map.entry("gif", "Image"), Map.entry("svg", "SVG"), Map.entry("zip", "Archive"),
            Map.entry("jar", "Java archive"), Map.entry("go", "Go"), Map.entry("rb", "Ruby"), Map.entry("php", "PHP"),
            Map.entry("cs", "C#"), Map.entry("gradle", "Gradle"), Map.entry("properties", "Properties"));

    private Language() {
    }

    public static String of(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.equals("cargo.toml")) return "Rust (Cargo manifest)";
        if (lower.equals("pom.xml")) return "Maven";
        if (lower.equals("makefile")) return "Make";
        if (lower.equals("dockerfile")) return "Docker";
        int dot = lower.lastIndexOf('.');
        if (dot < 0 || dot == lower.length() - 1) {
            return "No extension";
        }
        return BY_EXTENSION.getOrDefault(lower.substring(dot + 1), "Other (." + lower.substring(dot + 1) + ")");
    }
}
