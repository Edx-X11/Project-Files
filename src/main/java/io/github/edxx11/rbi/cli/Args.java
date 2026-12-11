package io.github.edxx11.rbi.cli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Command-line arguments: positional words, {@code --option value} (or {@code --option=value}), and
 * {@code --flag}s. Options may be repeated. A word starting with a single {@code -} followed by a digit is a
 * value (a negative seed or coordinate), not an option.
 */
public final class Args {

    private final List<String> positional;
    private final Map<String, List<String>> options;

    private Args(List<String> positional, Map<String, List<String>> options) {
        this.positional = List.copyOf(positional);
        this.options = options;
    }

    /**
     * @param raw     the words after the command name
     * @param valued  options that take a value
     * @param flags   options that don't
     */
    public static Args parse(List<String> raw, Set<String> valued, Set<String> flags) {
        List<String> pos = new ArrayList<>();
        Map<String, List<String>> opts = new LinkedHashMap<>();
        boolean onlyPositional = false;
        for (int i = 0; i < raw.size(); i++) {
            String w = raw.get(i);
            if (onlyPositional || !w.startsWith("--")) {
                if (!onlyPositional && w.startsWith("-") && w.length() > 1 && !Character.isDigit(w.charAt(1))) {
                    throw new UsageException("Unknown option " + w + " (options start with --).");
                }
                pos.add(w);
                continue;
            }
            if (w.equals("--")) {
                onlyPositional = true;
                continue;
            }
            String name = w.substring(2);
            String value = null;
            int eq = name.indexOf('=');
            if (eq >= 0) {
                value = name.substring(eq + 1);
                name = name.substring(0, eq);
            }
            if (flags.contains(name)) {
                if (value != null) {
                    throw new UsageException("--" + name + " doesn't take a value.");
                }
                opts.computeIfAbsent(name, k -> new ArrayList<>()).add("true");
            } else if (valued.contains(name)) {
                if (value == null) {
                    if (i + 1 >= raw.size() || (raw.get(i + 1).startsWith("--") && raw.get(i + 1).length() > 2)) {
                        throw new UsageException("--" + name + " needs a value.");
                    }
                    value = raw.get(++i);
                }
                opts.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
            } else {
                List<String> known = new ArrayList<>(valued);
                known.addAll(flags);
                known.sort(String::compareTo);
                throw new UsageException("Unknown option --" + name + "."
                        + (known.isEmpty() ? " This command has no options." : " Options here: --" + String.join(", --", known)));
            }
        }
        return new Args(pos, opts);
    }

    public List<String> positional() {
        return positional;
    }

    public String positional(int index, String what) {
        if (index >= positional.size()) {
            throw new UsageException("Missing " + what + ".");
        }
        return positional.get(index);
    }

    public Optional<String> positionalOpt(int index) {
        return index < positional.size() ? Optional.of(positional.get(index)) : Optional.empty();
    }

    public void maxPositional(int max) {
        if (positional.size() > max) {
            throw new UsageException("Too many words: " + String.join(" ", positional.subList(max, positional.size()))
                    + (positional.subList(max, positional.size()).stream().anyMatch(s -> s.contains(" ")) ? "" : " (put text in quotes)"));
        }
    }

    public boolean flag(String name) {
        return options.containsKey(name);
    }

    public Optional<String> option(String name) {
        List<String> v = options.get(name);
        return v == null ? Optional.empty() : Optional.of(v.getLast());
    }

    public String option(String name, String fallback) {
        return option(name).orElse(fallback);
    }

    /** Every value of a repeatable option; comma-separated values are split too. */
    public List<String> list(String name) {
        List<String> out = new ArrayList<>();
        for (String v : options.getOrDefault(name, List.of())) {
            for (String part : v.split(",")) {
                if (!part.isBlank()) out.add(part.trim());
            }
        }
        return out;
    }

    /** Every value of a repeatable option, not split on commas. */
    public List<String> all(String name) {
        return List.copyOf(options.getOrDefault(name, List.of()));
    }

    public int intOption(String name, int fallback, int min, int max) {
        return number(name, fallback, Integer::parseInt, min, max);
    }

    public long longOption(String name, long fallback, long min, long max) {
        return number(name, fallback, Long::parseLong, min, max);
    }

    private <T extends Number & Comparable<T>> T number(String name, T fallback, Function<String, T> parse, T min, T max) {
        Optional<String> raw = option(name);
        if (raw.isEmpty()) {
            return fallback;
        }
        T v;
        try {
            v = parse.apply(raw.get().replace("_", "").trim());
        } catch (NumberFormatException e) {
            throw new UsageException("--" + name + " must be a whole number, not \"" + raw.get() + "\".");
        }
        if (v.compareTo(min) < 0 || v.compareTo(max) > 0) {
            throw new UsageException("--" + name + " must be between " + min + " and " + max + ".");
        }
        return v;
    }

    /** {@code --near 100,-250} as block coordinates; 0, 0 when not given. */
    public int[] point(String name) {
        Optional<String> raw = option(name);
        if (raw.isEmpty()) {
            return new int[]{0, 0};
        }
        String[] p = raw.get().split("[,\\s]+");
        if (p.length != 2) {
            throw new UsageException("--" + name + " needs X,Z block coordinates, like --" + name + " 120,-340.");
        }
        try {
            int x = Integer.parseInt(p[0].trim());
            int z = Integer.parseInt(p[1].trim());
            if (Math.abs((long) x) > 30_000_000 || Math.abs((long) z) > 30_000_000) {
                throw new UsageException("--" + name + " is outside the Minecraft world.");
            }
            return new int[]{x, z};
        } catch (NumberFormatException e) {
            throw new UsageException("--" + name + " needs whole-number X,Z coordinates, like 120,-340.");
        }
    }
}
