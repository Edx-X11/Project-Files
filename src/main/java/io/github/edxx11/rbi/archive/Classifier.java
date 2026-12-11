package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Files new arrivals automatically: guesses the world and department from the path and file type. The guess
 * is only a starting point: anything filed by hand ({@code rbi archive file ...}) is never changed by a
 * re-scan.
 */
public final class Classifier {

    private static final Pattern WORD_SPLIT = Pattern.compile("[^a-z0-9&]+");

    private Classifier() {
    }

    /** Where a file is filed. */
    public record Filing(World world, Department department) {
    }

    public static Filing guess(String path, String language) {
        String lower = path.toLowerCase(Locale.ROOT);
        return new Filing(guessWorld(lower, language), guessDepartment(lower, language));
    }

    static World guessWorld(String lowerPath, String language) {
        if ("Minecraft pack metadata".equals(language)) {
            return World.MARSHINTINE;
        }
        String[] words = WORD_SPLIT.split(lowerPath);
        for (World w : World.values()) {
            for (String k : w.keywords()) {
                for (String word : words) {
                    if (word.equals(k) || (k.length() >= 4 && word.contains(k))) {
                        return w;
                    }
                }
            }
        }
        return World.HQ;
    }

    static Department guessDepartment(String lowerPath, String language) {
        if (lowerPath.startsWith("archive/") || lowerPath.contains("/archive/") || lowerPath.startsWith("unused/")) {
            return Department.ARCHIVE;
        }
        if (lowerPath.startsWith("src/test/") || lowerPath.contains("/test/") || lowerPath.contains("tests/")) {
            return Department.QA;
        }
        if (lowerPath.contains("seed") || lowerPath.contains("worldgen") || lowerPath.contains("datapack")
                || "Minecraft pack metadata".equals(language)) {
            return Department.SURVEYING;
        }
        if (lowerPath.endsWith(".rbicrate") || lowerPath.endsWith(".crate.zip") || lowerPath.contains("crates/")) {
            return Department.IMPORT_EXPORT;
        }
        return switch (language) {
            case "HTML", "CSS", "SVG", "Image" -> Department.WEB;
            case "Nix", "Docker", "Shell", "Batch", "PowerShell", "YAML" -> Department.INFRA;
            case "Java", "Maven", "Kotlin", "Gradle" -> lowerPath.startsWith("src/main/") ? Department.BAABOOST : Department.RND;
            default -> lowerPath.contains("kernel") || lowerPath.contains("module") || lowerPath.contains("firewall")
                    || lowerPath.contains("tcp") || lowerPath.contains("net") ? Department.INFRA : Department.RND;
        };
    }
}
