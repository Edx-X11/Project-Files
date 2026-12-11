package io.github.edxx11.rbi.fetch;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What {@code rbi baafetch} shows: gromfetch's lines (OS, kernel, uptime, CPU, cores, memory, every GPU),
 * read the same way gromfetch reads them, in plain Java so it runs wherever rbi does.
 *
 * <p>Linux reads {@code /etc/os-release}, {@code /proc} and {@code lspci}; Windows reads the registry and asks
 * PowerShell once for uptime, cores and graphics cards; macOS asks {@code sysctl}, {@code sw_vers} and
 * {@code system_profiler}. Anything it can't find is "Unknown" rather than an error.
 *
 * @param cores physical cores, or 0 when unknown
 * @param uptimeSeconds -1 when unknown
 */
public record SystemInfo(String user, String host, String os, String kernel, long uptimeSeconds, String cpu,
                         int cores, int threads, long memoryMb, List<String> gpus) {

    public static final String UNKNOWN = "Unknown";

    /** Runs a program and returns its output lines, or nothing if it isn't there, fails or takes too long. */
    public interface Runner extends Function<List<String>, List<String>> {
    }

    /** Reads the machine rbi is running on. */
    public static SystemInfo probe() {
        String name = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Runner run = SystemInfo::exec;
        if (name.startsWith("windows")) return windows(run);
        if (name.startsWith("mac")) return mac(run);
        return linux(Path.of("/"), run);
    }

    // ------------------------------------------------------------------------------------------ Linux

    /** Linux, reading files under {@code root} (the real {@code /}, or a fake one in tests). */
    public static SystemInfo linux(Path root, Runner run) {
        String pretty = osRelease(root.resolve("etc/os-release"))
                .or(() -> osRelease(root.resolve("usr/lib/os-release")))
                .orElse("Linux");
        String kernel = read(root.resolve("proc/sys/kernel/osrelease")).map(String::strip)
                .filter(s -> !s.isEmpty()).orElse(System.getProperty("os.version", UNKNOWN));
        long uptime = read(root.resolve("proc/uptime")).map(s -> {
            try {
                return (long) Double.parseDouble(s.strip().split("\\s+")[0]);
            } catch (RuntimeException e) {
                return -1L;
            }
        }).orElse(-1L);

        String cpu = UNKNOWN;
        int cores = 0;
        int threads = 0;
        for (String line : lines(root.resolve("proc/cpuinfo"))) {
            // /proc/cpuinfo repeats every field once per logical CPU: keep the first model and core count, count threads
            if (line.startsWith("processor")) threads++;
            else if (cpu.equals(UNKNOWN) && line.startsWith("model name")) cpu = afterColon(line).orElse(UNKNOWN);
            else if (cores == 0 && line.startsWith("cpu cores")) cores = afterColon(line).map(SystemInfo::toInt).orElse(0);
            else if (cpu.equals(UNKNOWN) && (line.startsWith("Model") || line.startsWith("Hardware"))) {
                cpu = afterColon(line).orElse(UNKNOWN);  // ARM boards (Raspberry Pi) name the board here
            }
        }
        if (threads == 0) threads = Runtime.getRuntime().availableProcessors();

        long memory = 0;
        for (String line : lines(root.resolve("proc/meminfo"))) {
            if (line.startsWith("MemTotal:")) {
                memory = afterColon(line).map(v -> toLong(v.split("\\s+")[0]) / 1024).orElse(0L);
                break;
            }
        }
        if (memory == 0) memory = javaMemoryMb();

        List<String> gpus = new ArrayList<>();
        Pattern display = Pattern.compile("vga|3d|2d|display", Pattern.CASE_INSENSITIVE);
        for (String line : run.apply(List.of("lspci"))) {
            // "01:00.0 VGA compatible controller: NVIDIA ..." -> "NVIDIA ..."
            int colon = line.indexOf(": ");
            String kind = colon > 0 ? line.substring(0, colon) : line;
            if (display.matcher(kind).find()) gpus.add((colon > 0 ? line.substring(colon + 2) : line).strip());
        }

        return new SystemInfo(currentUser(), host(root), pretty + " " + arch(), kernel, uptime, cpu, cores, threads, memory, gpus);
    }

    static Optional<String> osRelease(Path file) {
        for (String line : lines(file)) {
            if (line.startsWith("PRETTY_NAME=")) {
                String v = line.substring(12).strip();
                if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'') && v.charAt(v.length() - 1) == v.charAt(0)) {
                    v = v.substring(1, v.length() - 1);
                }
                return v.isEmpty() ? Optional.empty() : Optional.of(v);
            }
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------------------------------------- Windows

    public static SystemInfo windows(Runner run) {
        String cv = "HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion";
        List<String> reg = run.apply(List.of("reg", "query", cv));
        String product = regValue(reg, "ProductName").orElse("Windows");
        String display = regValue(reg, "DisplayVersion").orElse("");
        int build = regValue(reg, "CurrentBuildNumber").map(SystemInfo::toInt).orElse(0);
        int major = regValue(reg, "CurrentMajorVersionNumber").map(SystemInfo::toInt).orElse(0);
        int minor = regValue(reg, "CurrentMinorVersionNumber").map(SystemInfo::toInt).orElse(0);
        // Windows 11 still says "Windows 10" in ProductName; build 22000 and later is Windows 11
        if (build >= 22000 && product.startsWith("Windows 10")) product = "Windows 11" + product.substring(10);
        String os = (product + " " + display).strip() + " " + arch();
        String kernel = major > 0 ? "NT " + major + "." + minor + "." + build : UNKNOWN;

        String cpu = regValue(run.apply(List.of("reg", "query", "HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0",
                "/v", "ProcessorNameString")), "ProcessorNameString").map(String::strip).orElse(UNKNOWN);

        // One PowerShell call for the three things the registry doesn't have: uptime, physical cores, graphics cards
        List<String> ps = run.apply(List.of("powershell", "-NoProfile", "-NonInteractive", "-Command",
                "[Environment]::TickCount64; (Get-CimInstance Win32_Processor | Measure-Object NumberOfCores -Sum).Sum; "
                        + "Get-CimInstance Win32_VideoController | ForEach-Object { 'GPU:' + $_.Name }"));
        long uptime = ps.size() > 0 ? toLong(ps.get(0)) / 1000 : -1;
        if (ps.isEmpty() || toLong(ps.get(0)) <= 0) uptime = -1;
        int cores = ps.size() > 1 ? toInt(ps.get(1)) : 0;
        List<String> real = new ArrayList<>();
        List<String> software = new ArrayList<>();
        for (String line : ps) {
            if (!line.startsWith("GPU:")) continue;
            String g = line.substring(4).strip();
            // Windows' own software renderer only counts when there's no real card (a VM, say)
            (g.startsWith("Microsoft Basic") || g.startsWith("Microsoft Remote") ? software : real).add(g);
        }
        List<String> gpus = real.isEmpty() ? software.stream().limit(1).toList() : real;

        String host = Optional.ofNullable(System.getenv("COMPUTERNAME")).orElse(UNKNOWN);
        return new SystemInfo(currentUser(), host, os, kernel, uptime, cpu, cores,
                Runtime.getRuntime().availableProcessors(), javaMemoryMb(), gpus);
    }

    /** A value from {@code reg query} output: {@code "    Name    REG_SZ    value"}. */
    static Optional<String> regValue(List<String> reg, String name) {
        Pattern p = Pattern.compile("^\\s*" + Pattern.quote(name) + "\\s+REG_\\w+\\s+(.*)$");
        for (String line : reg) {
            Matcher m = p.matcher(line);
            if (m.matches()) {
                String v = m.group(1).strip();
                if (v.startsWith("0x")) {
                    try {
                        return Optional.of(Long.toString(Long.parseLong(v.substring(2), 16)));
                    } catch (NumberFormatException e) {
                        return Optional.empty();
                    }
                }
                return v.isEmpty() ? Optional.empty() : Optional.of(v);
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------------------------------ macOS

    public static SystemInfo mac(Runner run) {
        String name = first(run.apply(List.of("sw_vers", "-productName"))).orElse("macOS");
        String version = first(run.apply(List.of("sw_vers", "-productVersion"))).orElse("");
        String kernel = first(run.apply(List.of("uname", "-r"))).map(k -> "Darwin " + k).orElse(UNKNOWN);
        long uptime = -1;
        Matcher m = Pattern.compile("sec = (\\d+)").matcher(String.join(" ", run.apply(List.of("sysctl", "-n", "kern.boottime"))));
        if (m.find()) uptime = System.currentTimeMillis() / 1000 - Long.parseLong(m.group(1));
        String cpu = first(run.apply(List.of("sysctl", "-n", "machdep.cpu.brand_string"))).orElse(UNKNOWN);
        int cores = first(run.apply(List.of("sysctl", "-n", "hw.physicalcpu"))).map(SystemInfo::toInt).orElse(0);
        List<String> gpus = new ArrayList<>();
        for (String line : run.apply(List.of("system_profiler", "SPDisplaysDataType"))) {
            String t = line.strip();
            if (t.startsWith("Chipset Model:")) gpus.add(t.substring(14).strip());
        }
        String host = first(run.apply(List.of("scutil", "--get", "ComputerName"))).orElse(UNKNOWN);
        return new SystemInfo(currentUser(), host, (name + " " + version).strip() + " " + arch(), kernel, uptime, cpu, cores,
                Runtime.getRuntime().availableProcessors(), javaMemoryMb(), gpus);
    }

    // ---------------------------------------------------------------------------------------- shared

    /** gromfetch's uptime wording: "2 days 7 hours 33 minutes", or "7 hours 33 minutes". */
    public static String uptime(long total) {
        if (total < 0) return UNKNOWN;
        long days = total / 86400;
        long hours = total % 86400 / 3600;
        long minutes = total % 3600 / 60;
        String hm = hours + " hours " + minutes + " minutes";
        return days > 0 ? days + " day" + (days == 1 ? "" : "s") + " " + hm : hm;
    }

    public String coresLine() {
        return cores > 0 ? cores + " (" + threads + " threads)" : threads + " threads";
    }

    public String memoryLine() {
        return memoryMb > 0 ? memoryMb + " MB" : UNKNOWN;
    }

    static String arch() {
        String a = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return switch (a) {
            case "amd64", "x86_64" -> "x86_64";
            case "aarch64", "arm64" -> "arm64";
            case "x86", "i386", "i686" -> "x86";
            default -> a.isEmpty() ? "unknown" : a;
        };
    }

    private static String currentUser() {
        return System.getProperty("user.name", "baa");
    }

    private static String host(Path root) {
        String env = System.getenv("HOSTNAME");
        if (env != null && !env.isBlank()) return env.strip();
        return read(root.resolve("etc/hostname")).map(String::strip).filter(s -> !s.isEmpty())
                .or(() -> read(root.resolve("proc/sys/kernel/hostname")).map(String::strip).filter(s -> !s.isEmpty()))
                .orElse(UNKNOWN);
    }

    private static long javaMemoryMb() {
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            return os.getTotalMemorySize() / (1024 * 1024);
        }
        return 0;
    }

    private static Optional<String> afterColon(String line) {
        int i = line.indexOf(':');
        if (i < 0) return Optional.empty();
        String v = line.substring(i + 1).strip();
        return v.isEmpty() ? Optional.empty() : Optional.of(v);
    }

    private static Optional<String> first(List<String> lines) {
        return lines.stream().map(String::strip).filter(s -> !s.isEmpty()).findFirst();
    }

    private static Optional<String> read(Path p) {
        try {
            return Optional.of(Files.readString(p, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static List<String> lines(Path p) {
        try {
            return Files.readAllLines(p, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static int toInt(String s) {
        return (int) Math.min(Integer.MAX_VALUE, toLong(s));
    }

    private static long toLong(String s) {
        try {
            return Long.parseLong(s.strip());
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Runs a program with a 6-second limit; its error output is thrown away. */
    static List<String> exec(List<String> command) {
        try {
            Process p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            p.getOutputStream().close();
            // read while it runs, so a chatty program can't fill the pipe and stall
            java.util.concurrent.CompletableFuture<byte[]> out = new java.util.concurrent.CompletableFuture<>();
            Thread.ofVirtual().start(() -> {
                try (InputStream in = p.getInputStream()) {
                    out.complete(in.readAllBytes());
                } catch (IOException e) {
                    out.complete(new byte[0]);
                }
            });
            if (!p.waitFor(6, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return List.of();
            }
            if (p.exitValue() != 0) return List.of();
            return new String(out.get(2, TimeUnit.SECONDS), StandardCharsets.UTF_8).lines().toList();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            return List.of();
        } catch (IOException e) {
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }
}
