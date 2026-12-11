package io.github.edxx11.rbi.fetch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** baafetch reads machines the way gromfetch does; these feed it fake ones. */
class SystemInfoTest {

    @TempDir
    Path root;

    private void file(String path, String text) throws Exception {
        Path p = root.resolve(path);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }

    private static SystemInfo.Runner fake(Map<String, List<String>> answers) {
        return cmd -> answers.getOrDefault(String.join(" ", cmd), List.of());
    }

    @Test
    void readsALinuxMachine() throws Exception {
        file("etc/os-release", "NAME=\"Arch Linux\"\nPRETTY_NAME=\"Arch Linux\"\nID=arch\n");
        file("etc/hostname", "marshintine\n");
        file("proc/sys/kernel/osrelease", "6.18.4-arch1-1\n");
        file("proc/uptime", "199980.55 300000.00\n");
        StringBuilder cpu = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            cpu.append("processor\t: ").append(i).append("\nmodel name\t: AMD Ryzen 7 7800X3D 8-Core Processor\ncpu cores\t: 8\n\n");
        }
        file("proc/cpuinfo", cpu.toString());
        file("proc/meminfo", "MemTotal:       32711120 kB\nMemFree:  100 kB\n");
        SystemInfo s = SystemInfo.linux(root, fake(Map.of("lspci", List.of(
                "00:00.0 Host bridge: Advanced Micro Devices, Inc. [AMD] Root Complex",
                "01:00.0 VGA compatible controller: NVIDIA Corporation AD107 [GeForce RTX 4060] (rev a1)",
                "13:00.0 Display controller: Advanced Micro Devices, Inc. [AMD/ATI] Raphael (rev c1)",
                "14:00.0 Audio device: NVIDIA Corporation AD107 High Definition Audio Controller"))));
        assertTrue(s.os().startsWith("Arch Linux "), s.os());
        assertEquals("6.18.4-arch1-1", s.kernel());
        assertEquals("2 days 7 hours 33 minutes", SystemInfo.uptime(s.uptimeSeconds()));
        assertEquals("AMD Ryzen 7 7800X3D 8-Core Processor", s.cpu());
        assertEquals("8 (16 threads)", s.coresLine());
        assertEquals("31944 MB", s.memoryLine());
        assertEquals(List.of("NVIDIA Corporation AD107 [GeForce RTX 4060] (rev a1)",
                "Advanced Micro Devices, Inc. [AMD/ATI] Raphael (rev c1)"), s.gpus());
    }

    @Test
    void aBareLinuxStillAnswers() {
        SystemInfo s = SystemInfo.linux(root, fake(Map.of()));
        assertTrue(s.os().startsWith("Linux "), s.os());
        assertEquals(-1, s.uptimeSeconds());
        assertEquals("Unknown", SystemInfo.uptime(s.uptimeSeconds()));
        assertEquals("Unknown", s.cpu());
        assertTrue(s.threads() > 0);
        assertTrue(s.gpus().isEmpty());
    }

    @Test
    void windowsElevenIsNotWindowsTen() {
        SystemInfo s = SystemInfo.windows(fake(Map.of(
                "reg query HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion", List.of(
                        "HKEY_LOCAL_MACHINE\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                        "    ProductName    REG_SZ    Windows 10 Pro",
                        "    DisplayVersion    REG_SZ    24H2",
                        "    CurrentBuildNumber    REG_SZ    26100",
                        "    CurrentMajorVersionNumber    REG_DWORD    0xa",
                        "    CurrentMinorVersionNumber    REG_DWORD    0x0"),
                "reg query HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0 /v ProcessorNameString", List.of(
                        "    ProcessorNameString    REG_SZ    AMD Ryzen 7 7800X3D 8-Core Processor         "),
                "powershell -NoProfile -NonInteractive -Command [Environment]::TickCount64; (Get-CimInstance Win32_Processor | Measure-Object NumberOfCores -Sum).Sum; Get-CimInstance Win32_VideoController | ForEach-Object { 'GPU:' + $_.Name }",
                List.of("3600000", "8", "GPU:NVIDIA GeForce RTX 4060", "GPU:Microsoft Basic Display Adapter"))));
        assertTrue(s.os().startsWith("Windows 11 Pro 24H2 "), s.os());
        assertEquals("NT 10.0.26100", s.kernel());
        assertEquals("AMD Ryzen 7 7800X3D 8-Core Processor", s.cpu());
        assertEquals(3600, s.uptimeSeconds());
        assertEquals(8, s.cores());
        assertEquals(List.of("NVIDIA GeForce RTX 4060"), s.gpus());
    }

    @Test
    void aWindowsVmShowsTheSoftwareRenderer() {
        SystemInfo s = SystemInfo.windows(fake(Map.of(
                "powershell -NoProfile -NonInteractive -Command [Environment]::TickCount64; (Get-CimInstance Win32_Processor | Measure-Object NumberOfCores -Sum).Sum; Get-CimInstance Win32_VideoController | ForEach-Object { 'GPU:' + $_.Name }",
                List.of("0", "", "GPU:Microsoft Basic Display Adapter"))));
        assertEquals(List.of("Microsoft Basic Display Adapter"), s.gpus());
        assertEquals(-1, s.uptimeSeconds());
        assertTrue(s.os().startsWith("Windows "));
    }

    @Test
    void readsAMac() {
        long boot = System.currentTimeMillis() / 1000 - 90061;
        SystemInfo s = SystemInfo.mac(fake(Map.of(
                "sw_vers -productName", List.of("macOS"),
                "sw_vers -productVersion", List.of("26.1"),
                "uname -r", List.of("25.1.0"),
                "sysctl -n kern.boottime", List.of("{ sec = " + boot + ", usec = 0 } Mon Dec  1 09:00:00 2026"),
                "sysctl -n machdep.cpu.brand_string", List.of("Apple M4"),
                "sysctl -n hw.physicalcpu", List.of("10"),
                "system_profiler SPDisplaysDataType", List.of("Graphics/Displays:", "", "    Apple M4:", "      Chipset Model: Apple M4"))));
        assertTrue(s.os().startsWith("macOS 26.1 "), s.os());
        assertEquals("Darwin 25.1.0", s.kernel());
        assertTrue(SystemInfo.uptime(s.uptimeSeconds()).startsWith("1 day 1 hours"), SystemInfo.uptime(s.uptimeSeconds()));
        assertEquals(List.of("Apple M4"), s.gpus());
        assertEquals(10, s.cores());
    }

    @Test
    void uptimeWordsMatchGromfetch() {
        assertEquals("0 hours 0 minutes", SystemInfo.uptime(59));
        assertEquals("1 day 0 hours 1 minutes", SystemInfo.uptime(86460));
        assertEquals("Unknown", SystemInfo.uptime(-1));
    }
}
