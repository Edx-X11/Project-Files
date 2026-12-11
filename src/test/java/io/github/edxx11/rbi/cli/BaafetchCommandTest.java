package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.fetch.SystemInfo;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BaafetchCommandTest {

    private static final SystemInfo MACHINE = new SystemInfo("edx", "marshintine", "Arch Linux x86_64", "6.18.4-arch1-1",
            199980, "AMD Ryzen 7 7800X3D 8-Core Processor", 8, 16, 31944,
            List.of("NVIDIA Corporation AD107 [GeForce RTX 4060]", "AMD Raphael"));

    private static String run(boolean colour, String... args) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream ps = new PrintStream(out, true, StandardCharsets.UTF_8);
        assertEquals(0, new BaafetchCommand(() -> MACHINE).run(List.of(args), new Console(ps, ps, colour)));
        return out.toString(StandardCharsets.UTF_8);
    }

    @Test
    void plainIsGromfetchsOutput() throws Exception {
        String rule = "-".repeat(48);
        assertEquals(String.join(System.lineSeparator(), rule,
                "OS: Arch Linux x86_64",
                "Kernel: 6.18.4-arch1-1",
                "Uptime: 2 days 7 hours 33 minutes",
                "CPU: AMD Ryzen 7 7800X3D 8-Core Processor",
                "Cores: 8 (16 threads)",
                "Memory: 31944 MB",
                "GPU: NVIDIA Corporation AD107 [GeForce RTX 4060]",
                "GPU: AMD Raphael",
                rule) + System.lineSeparator(), run(true, "--plain"));
    }

    @Test
    void theBaaSitsBesideTheDetails() throws Exception {
        String out = run(false);
        assertTrue(out.contains("(  ~   RB    ~ (o o)  OS      Arch Linux x86_64"), out);
        assertTrue(out.contains("edx@marshintine"), out);
        assertTrue(out.contains("GPU     AMD Raphael"), out);
        assertFalse(out.contains("\u001b["), "no colour codes when colour is off");
        assertFalse(out.contains("███"), "no swatch without colour");
        for (String line : out.split("\\R")) assertEquals(line.stripTrailing(), line);
    }

    @Test
    void blueBaaIsTeal() throws Exception {
        assertTrue(run(true, "--baa", "blue").contains("\u001b[38;2;79;163;168m   .-~~~-."));
        assertTrue(run(true).contains("\u001b[38;2;200;65;75m   .-~~~-."));
        assertThrows(UsageException.class, () -> run(false, "--baa", "green"));
    }
}
