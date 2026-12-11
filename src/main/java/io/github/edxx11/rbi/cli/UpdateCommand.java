package io.github.edxx11.rbi.cli;

import io.github.edxx11.rbi.Rbi;
import io.github.edxx11.rbi.update.Release;
import io.github.edxx11.rbi.update.UpdateNotice;
import io.github.edxx11.rbi.update.Updater;
import io.github.edxx11.rbi.update.Version;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** {@code rbi update}: fetch the newest release from GitHub and install it over this jar. */
public final class UpdateCommand implements Command {

    @Override
    public String name() {
        return "update";
    }

    @Override
    public String summary() {
        return "Check for a newer rbi and install it (downloads from GitHub, checks the SHA-256)";
    }

    @Override
    public String help() {
        return """
                rbi update [--check] [--jar PATH]

                Asks GitHub for the newest release of Edx-X11/Project-Files. If it's newer than this one,
                downloads rbi.jar, checks it against the release's SHA-256, and replaces this jar (the old
                one is kept as rbi.jar.old). On Windows the running jar is locked, so the new one waits as
                rbi.jar.next and the rbi.cmd launcher swaps it in next time.

                  --check     only say whether there's a newer version
                  --jar PATH  update a different rbi.jar (default: the one running)

                rbi also checks once a day in the background and mentions new versions after a command.
                Turn that off with RBI_NO_UPDATE_CHECK=1. Nothing is ever installed without rbi update.
                """;
    }

    @Override
    public int run(List<String> raw, Console c) throws Exception {
        Args a = Args.parse(raw, Set.of("jar"), Set.of("check"));
        a.maxPositional(0);
        Version current = Version.parse(Rbi.VERSION);
        Updater updater = Updater.github(Rbi.VERSION);
        c.println(c.dim("Asking OW2 Logistics (GitHub) for the latest shipment..."));
        Optional<Release> latest = updater.latest();
        UpdateNotice notice = new UpdateNotice(UpdateNotice.defaultCache(), current);
        notice.record(Instant.now(), latest.map(Release::tag).orElse(""));
        if (latest.isEmpty()) {
            c.println("No releases with an rbi.jar yet. You're on " + current + ".");
            return 0;
        }
        Release r = latest.get();
        if (!r.version().newerThan(current)) {
            c.println(c.good("You're up to date") + c.dim(" (rbi " + current + "; newest is " + r.tag() + ")."));
            return 0;
        }
        c.println("New version: " + c.accent(r.tag()) + c.dim("  (you have " + current + ")  " + r.page()));
        if (a.flag("check")) {
            c.println(c.dim("Install it with: rbi update"));
            return 0;
        }
        Path jar = a.option("jar").map(Path::of).or(Updater::runningJar).orElseThrow(() -> new IllegalStateException(
                "This rbi isn't running from a jar (a development build?). Download " + r.jar() + " instead."));
        Updater.Outcome done = updater.install(r, jar);
        if (done == Updater.Outcome.REPLACED) {
            c.println(c.good("Updated to " + r.tag() + ".") + c.dim(" The old jar is kept as " + jar.getFileName() + ".old."));
        } else {
            c.println(c.good("Downloaded and checked " + r.tag() + ".") + " It's waiting as " + jar.getFileName() + ".next: "
                    + "the rbi launcher installs it next time you run rbi, or replace " + jar.getFileName() + " with it yourself.");
        }
        return 0;
    }
}
