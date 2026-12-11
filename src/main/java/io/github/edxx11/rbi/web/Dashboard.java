package io.github.edxx11.rbi.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.edxx11.rbi.archive.ArchiveDb;
import io.github.edxx11.rbi.archive.ArchiveEntry;
import io.github.edxx11.rbi.archive.ArchiveQuery;
import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import io.github.edxx11.rbi.render.SvgMap;
import io.github.edxx11.rbi.report.BaaBucks;
import io.github.edxx11.rbi.report.StatusReport;
import io.github.edxx11.rbi.seed.WorldSeed;
import io.github.edxx11.rbi.structure.McVersion;
import io.github.edxx11.rbi.structure.StructureAttempt;
import io.github.edxx11.rbi.structure.StructureLocator;
import io.github.edxx11.rbi.structure.StructureType;
import io.github.edxx11.rbi.util.Sizes;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * The RBI Corporate Archive dashboard: a small read-only website for the archive and the Marshintine survey
 * tools, served by the JDK's built-in HTTP server. It listens on 127.0.0.1 unless told otherwise and never
 * changes anything.
 */
public final class Dashboard {

    private final Path root;
    private final HttpServer server;

    public Dashboard(Path root, String host, int port) throws IOException {
        this.root = root;
        this.server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        route("/", this::home);
        route("/files", this::files);
        route("/dupes", this::dupes);
        route("/survey", this::survey);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void route(String path, Function<Map<String, String>, String> page) {
        server.createContext(path, ex -> {
            try (ex) {
                if (!ex.getRequestURI().getPath().equals(path)) {
                    send(ex, 404, html("Not found", "<p>Nothing on this shelf.</p>"));
                    return;
                }
                if (!ex.getRequestMethod().equals("GET") && !ex.getRequestMethod().equals("HEAD")) {
                    ex.getResponseHeaders().set("Allow", "GET, HEAD");
                    send(ex, 405, html("Not allowed", "<p>This dashboard only reads.</p>"));
                    return;
                }
                String body;
                int status = 200;
                try {
                    body = page.apply(query(ex.getRequestURI().getRawQuery()));
                } catch (IllegalArgumentException | IllegalStateException e) {
                    status = 400;
                    body = html("Oops", "<div class=card><p>" + esc(e.getMessage()) + "</p></div>");
                }
                send(ex, status, body);
            } catch (RuntimeException e) {
                // a broken page shouldn't take the server down
                try {
                    send(ex, 500, html("Error", "<p>Something went wrong.</p>"));
                } catch (IOException ignored) {
                    // client went away
                }
            }
        });
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        var h = ex.getResponseHeaders();
        h.set("Content-Type", "text/html; charset=utf-8");
        h.set("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; img-src data:; form-action 'self'; base-uri 'none'; frame-ancestors 'none'");
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Cache-Control", "no-store");
        boolean head = ex.getRequestMethod().equals("HEAD");
        ex.sendResponseHeaders(status, head ? -1 : b.length);
        if (!head) {
            try (OutputStream o = ex.getResponseBody()) {
                o.write(b);
            }
        }
    }

    static Map<String, String> query(String raw) {
        Map<String, String> m = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return m;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String v = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            if (k.length() <= 32 && v.length() <= 500) m.put(k, v.strip());
        }
        return m;
    }

    // ------------------------------------------------------------------ pages

    private ArchiveDb db() {
        if (!ArchiveDb.exists(root)) {
            throw new IllegalStateException("There's no archive in " + root + " yet. Run: rbi archive scan");
        }
        return ArchiveDb.open(root);
    }

    private String home(Map<String, String> q) {
        StatusReport r = StatusReport.of(db());
        StringBuilder b = new StringBuilder();
        b.append("<div class=memo>");
        r.memo().forEach(line -> b.append("<p>").append(esc(line)).append("</p>"));
        b.append("</div><div class=stats>")
                .append(stat("Files", String.format(Locale.ROOT, "%,d", r.files())))
                .append(stat("Lines", String.format(Locale.ROOT, "%,d", r.lines())))
                .append(stat("Size", Sizes.human(r.bytes())))
                .append(stat("Value", BaaBucks.format(r.value())))
                .append("</div>");
        b.append("<h2>Branches</h2><table><tr><th>Branch</th><th>World</th><th class=n>Files</th><th class=n>Value</th></tr>");
        r.byWorld().forEach((w, l) -> b.append("<tr><td><a href=\"/files?world=").append(w.id()).append("\">").append(esc(w.branch()))
                .append("</a></td><td>").append(esc(w.game())).append("</td><td class=n>").append(l.files())
                .append("</td><td class=n>").append(BaaBucks.format(l.value())).append("</td></tr>"));
        b.append("</table><h2>Departments</h2><table><tr><th>Department</th><th class=n>Files</th><th class=n>Lines</th></tr>");
        r.byDept().forEach((d, l) -> b.append("<tr><td><a href=\"/files?dept=").append(d.id()).append("\">").append(esc(d.displayName()))
                .append("</a></td><td class=n>").append(l.files()).append("</td><td class=n>").append(String.format(Locale.ROOT, "%,d", l.lines())).append("</td></tr>"));
        b.append("</table><h2>The cast</h2><table><tr><th>Baa</th><th>Role</th><th class=n>Files owned</th></tr>");
        for (Baa baa : Baa.values()) {
            StatusReport.Line l = r.byOwner().get(baa);
            b.append("<tr><td class=").append(baa.id()).append("><a href=\"/files?owner=").append(baa.id()).append("\">").append(esc(baa.displayName()))
                    .append("</a></td><td>").append(esc(baa.role())).append("</td><td class=n>").append(l == null ? 0 : l.files()).append("</td></tr>");
        }
        b.append("</table>");
        return html("Status report", b.toString());
    }

    private String files(Map<String, String> q) {
        World w = blank(q.get("world")) ? null : World.parse(q.get("world"));
        Baa o = blank(q.get("owner")) ? null : Baa.parse(q.get("owner"));
        Department d = blank(q.get("dept")) ? null : Department.parse(q.get("dept"));
        boolean content = "1".equals(q.get("content")) || "on".equals(q.get("content"));
        String text = q.getOrDefault("q", "");
        List<ArchiveQuery.Hit> hits = db().search(new ArchiveQuery(blank(text) ? null : text, w, o, d, null, null, content, 500));
        StringBuilder b = new StringBuilder();
        b.append("<form class=search action=\"/files\"><input name=q placeholder=\"Search files, notes, tags\" value=\"").append(esc(text))
                .append("\"> ").append(select("world", Arrays.stream(World.values()).map(World::id).toList(), q.get("world")))
                .append(select("owner", Arrays.stream(Baa.values()).map(Baa::id).toList(), q.get("owner")))
                .append(select("dept", Arrays.stream(Department.values()).map(Department::id).toList(), q.get("dept")))
                .append("<label><input type=checkbox name=content value=1").append(content ? " checked" : "").append("> inside files</label> <button>Search</button></form>");
        b.append("<p class=dim>").append(hits.size()).append(hits.size() == 500 ? "+" : "").append(" files</p><table><tr><th>File</th><th>Type</th><th>Branch</th><th>Owner</th><th>Department</th><th class=n>Value</th></tr>");
        for (ArchiveQuery.Hit h : hits) {
            ArchiveEntry e = h.entry();
            b.append("<tr><td><code>").append(esc(e.path())).append("</code>");
            if (!e.tags().isEmpty()) b.append(" <span class=tag>").append(esc(String.join(" · ", e.tags()))).append("</span>");
            if (!e.notes().isEmpty()) b.append("<div class=dim>").append(esc(e.notes())).append("</div>");
            for (ArchiveQuery.LineHit l : h.lines()) b.append("<div class=line>").append(l.number()).append(": ").append(esc(l.text())).append("</div>");
            b.append("</td><td>").append(esc(e.language())).append("</td><td>").append(e.world() == null ? "" : esc(e.world().branch()))
                    .append("</td><td class=").append(e.owner() == null ? "dim" : e.owner().id()).append(">").append(e.owner() == null ? "unclaimed" : esc(e.owner().displayName()))
                    .append("</td><td>").append(esc(e.department().displayName())).append("</td><td class=n>").append(BaaBucks.format(BaaBucks.value(e))).append("</td></tr>");
        }
        b.append("</table>");
        return html("Files", b.toString());
    }

    private String dupes(Map<String, String> q) {
        List<List<ArchiveEntry>> groups = db().duplicates();
        StringBuilder b = new StringBuilder("<p>Identical files (same SHA-256). The first copy is fine; the rest are taking up shelf space.</p>");
        if (groups.isEmpty()) b.append("<div class=card><p>No duplicates. The Archive department is thrilled.</p></div>");
        for (List<ArchiveEntry> g : groups) {
            b.append("<div class=card><strong>").append(Sizes.human(g.getFirst().bytes())).append(" × ").append(g.size()).append("</strong><ul>");
            g.forEach(e -> b.append("<li><code>").append(esc(e.path())).append("</code></li>"));
            b.append("</ul></div>");
        }
        return html("Duplicates", b.toString());
    }

    private String survey(Map<String, String> q) {
        StringBuilder b = new StringBuilder("<form class=search action=\"/survey\"><input name=seed placeholder=\"Seed (number or text)\" value=\"")
                .append(esc(q.getOrDefault("seed", ""))).append("\"> <input name=radius size=6 placeholder=\"radius\" value=\"")
                .append(esc(q.getOrDefault("radius", "1500"))).append("\"> <input name=version size=6 placeholder=\"1.21\" value=\"")
                .append(esc(q.getOrDefault("version", ""))).append("\"> <button>Survey</button></form>");
        if (blank(q.get("seed"))) {
            b.append("<p class=dim>The Marshintine Surveying department maps where Minecraft will try to place structures, and the slime chunks, for any seed.</p>");
            return html("Marshintine Survey", b.toString());
        }
        WorldSeed seed = WorldSeed.parse(q.get("seed"));
        McVersion v = McVersion.parse(q.get("version"));
        int radius;
        try {
            radius = Integer.parseInt(q.getOrDefault("radius", "1500"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Radius must be a whole number of blocks.");
        }
        radius = Math.max(64, Math.min(radius, 3000));
        List<StructureType> types = StructureType.in(v).stream().filter(StructureType::usesRegions).toList();
        String svg = SvgMap.render(new SvgMap.Options(seed.value(), v, 0, 0, radius, types, true, 900));
        b.append("<p>Seed <strong>").append(esc(seed.describe())).append("</strong>, Minecraft ").append(v.label()).append("</p>");
        b.append("<div class=map><img alt=\"Map of structures\" src=\"data:image/svg+xml;base64,")
                .append(java.util.Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8))).append("\"></div>");
        b.append("<h2>Nearest</h2><table><tr><th>Structure</th><th class=n>X</th><th class=n>Z</th><th class=n>Distance</th><th>Needs</th></tr>");
        StructureLocator loc = new StructureLocator(seed.value(), v);
        for (StructureType t : types) {
            loc.nearest(t, 0, 0, 10_000).ifPresent((StructureAttempt a) -> b.append("<tr><td>").append(esc(t.displayName())).append("</td><td class=n>").append(a.blockX())
                    .append("</td><td class=n>").append(a.blockZ()).append("</td><td class=n>").append(Math.round(a.distance()))
                    .append("</td><td class=dim>").append(esc(t.biomes())).append("</td></tr>"));
        }
        b.append("</table><p class=dim>Positions are where the game tries to place each structure; it appears if the biome allows.</p>");
        return html("Marshintine Survey", b.toString());
    }

    // ------------------------------------------------------------------ html

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String stat(String label, String value) {
        return "<div class=stat><div class=dim>" + label + "</div><div class=big>" + esc(value) + "</div></div>";
    }

    private static String select(String name, List<String> options, String current) {
        StringBuilder b = new StringBuilder("<select name=").append(name).append("><option value=\"\">any ").append(name).append("</option>");
        for (String o : options) {
            b.append("<option").append(o.equals(current) ? " selected" : "").append(">").append(esc(o)).append("</option>");
        }
        return b.append("</select> ").toString();
    }

    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '&' -> b.append("&amp;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(c);
            }
        }
        return b.toString();
    }

    static String html(String title, String body) {
        return """
                <!doctype html><html lang="en-GB"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
                <title>%s · RBI Corporate Archive</title><style>
                :root{--espresso:#241A17;--cream:#F3E6D3;--amber:#E0A458;--red:#C8414B;--teal:#4FA3A8;--panel:#2f2320;--line:#4a3830;--dim:#A8957F}
                *{box-sizing:border-box}body{margin:0;background:var(--espresso);color:var(--cream);font:16px/1.5 Bitter,Rockwell,"Roboto Slab",Georgia,serif}
                header{display:flex;gap:1.5rem;align-items:center;padding:.9rem 1.5rem;border-bottom:2px solid var(--amber);flex-wrap:wrap}
                .seal{font:700 1.4rem Bitter,Georgia,serif;letter-spacing:.06em}.seal .r{color:var(--red)}.seal .b{color:var(--teal)}
                .tagline{color:var(--amber);font-style:italic}nav{display:flex;gap:1rem;margin-left:auto}nav a{color:var(--cream)}
                main{max-width:1100px;margin:1.5rem auto;padding:0 1rem}h1{font:2.2rem Anton,Impact,"Arial Narrow",sans-serif;letter-spacing:.04em;color:var(--amber);margin:.2rem 0 1rem}
                h2{color:var(--amber)}a{color:var(--amber)}table{width:100%%;border-collapse:collapse;margin:.5rem 0 1.5rem}td,th{padding:.4rem .5rem;border-bottom:1px solid var(--line);text-align:left;vertical-align:top}
                th{color:var(--dim);font-weight:600}.n{text-align:right;font-variant-numeric:tabular-nums}.dim{color:var(--dim)}
                .card,.memo{background:var(--panel);border:1px solid var(--line);border-radius:12px;padding:1rem 1.2rem;margin:1rem 0}.memo{border-left:4px solid var(--amber)}.memo p{margin:.3rem 0}
                .stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(180px,1fr));gap:1rem}.stat{background:var(--panel);border-radius:12px;padding:1rem;border:1px solid var(--line)}.big{font-size:1.8rem;font-weight:700}
                .redbaa,.redbaa a{color:var(--red)}.bluebaa,.bluebaa a{color:var(--teal)}code{color:var(--cream)}.tag{color:var(--teal);font-size:.85rem}.line{font:.85rem ui-monospace,monospace;color:var(--dim)}
                input,select,button{font:inherit;background:var(--panel);color:var(--cream);border:1px solid var(--line);border-radius:8px;padding:.35rem .6rem}button{background:var(--red);border-color:var(--red);cursor:pointer}
                .search{display:flex;gap:.4rem;flex-wrap:wrap;align-items:center}.map img{max-width:100%%;border-radius:12px}footer{text-align:center;color:var(--dim);padding:2rem;font-size:.85rem}
                </style></head><body><header><div class=seal><span class=r>R</span><span class=b>B</span>INDUSTRIES</div><div class=tagline>Manufacturer of anything and everything</div>
                <nav><a href="/">Status</a><a href="/files">Files</a><a href="/dupes">Duplicates</a><a href="/survey">Survey</a></nav></header>
                <main><h1>%s</h1>%s</main><footer>Est. Edinburgh · Headquartered in Marshintine · Founded by RedBaa &amp; BlueBaa · BaaBucks are not legal tender</footer></body></html>
                """.formatted(esc(title), esc(title), body);
    }
}
