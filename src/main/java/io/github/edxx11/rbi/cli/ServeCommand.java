package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.web.Dashboard;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

/** {@code rbi serve}: the archive dashboard in a web browser. */
public final class ServeCommand implements Command {

    @Override
    public String name() {
        return "serve";
    }

    @Override
    public String summary() {
        return "Open the archive and survey tools as a local web dashboard";
    }

    @Override
    public String help() {
        return """
                rbi serve [--port 8080] [--host 127.0.0.1] [--root DIR]

                A read-only dashboard: status report, file search (including inside files), duplicates and
                the Marshintine seed survey with maps. It only listens on this computer unless you pass
                --host 0.0.0.0, which shares it with your whole network: only do that on a network you trust.
                Stop it with Ctrl+C.
                """;
    }

    @Override
    public int run(List<String> raw, Console c) throws IOException, InterruptedException {
        Args a = Args.parse(raw, Set.of("port", "host", "root"), Set.of());
        a.maxPositional(0);
        Path root = ArchiveCommand.root(a);
        String host = a.option("host", "127.0.0.1");
        Dashboard d = new Dashboard(root, host, a.intOption("port", 8080, 0, 65535));
        d.start();
        Banner.print(c);
        c.println(c.good("Dashboard open at http://" + (host.equals("0.0.0.0") ? "localhost" : host) + ":" + d.port() + "/") + c.dim("  (Ctrl+C to stop)"));
        if (!host.equals("127.0.0.1") && !host.equals("localhost")) {
            c.println(c.warn("  Listening on " + host + ": other devices on your network can see your file list."));
        }
        CountDownLatch done = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            d.stop();
            done.countDown();
        }));
        done.await();
        return 0;
    }
}
