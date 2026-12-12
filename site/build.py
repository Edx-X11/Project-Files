#!/usr/bin/env python3
"""
Builds the RBI Archive website (GitHub Pages) into _site/.

  python3 site/build.py --map marshintine.svg --status status.txt [--release release.json] [--out _site]

--map      an SVG from `rbi seed map` (the survey plate on the home page)
--status   the output of `rbi --no-color status` (the memo on the home page)
--release  GitHub's JSON for the latest release (optional; the page says "first release soon" without it)

The guide pages come from wiki/*.md, so the site and the wiki never disagree.
Needs: Python 3.10+ and the `markdown` package.
"""
import argparse
import datetime as dt
import html
import json
import re
import shutil
from pathlib import Path

import markdown

ROOT = Path(__file__).resolve().parent.parent
REPO = "Edx-X11/rbi"
SITE_URL = "https://edx-x11.github.io/rbi/"
RELEASES = f"https://github.com/{REPO}/releases"

GUIDE = [  # (wiki file, page, nav title)
    ("Getting-Started.md", "getting-started.html", "Getting started"),
    ("User-Guide-and-Commands.md", "guide.html", "Commands"),
    ("Architecture-and-Data-Model.md", "architecture.html", "How it works"),
    ("Lore-and-Multiverse-Integration.md", "lore.html", "The lore"),
    ("Future-Roadmap-and-Contributing.md", "roadmap.html", "Roadmap"),
]
WIKI_LINKS = {Path(f).stem.replace("-", " "): page for f, page, _ in GUIDE}
WIKI_LINKS["Home"] = "index.html"

# Map legend: the colours `rbi seed map` uses (render/SvgMap.java).
LEGEND = [("Village", "#E0A458"), ("Pillager outpost", "#C8414B"), ("Desert pyramid", "#D9B98C"),
          ("Jungle temple", "#6FA36B"), ("Swamp hut", "#9A7FB8"), ("Igloo", "#F3E6D3"),
          ("Ocean monument", "#4FA3A8"), ("Woodland mansion", "#8E3B3F"), ("Ocean ruin", "#7FC4C8"),
          ("Shipwreck", "#B08A6A"), ("Ruined portal", "#7A5C9E"), ("Ancient city", "#2F6F73"),
          ("Trail ruins", "#C9825A"), ("Trial chambers", "#E8C27F"), ("Slime chunk", "#8FAE7A")]

FLOORS = [
    ("G", "Finance", "rbi status", "The quarterly memo: every file counted and valued in BaaBucks, by world, department and Baa. "
     "OW2 takes 13% for logistics."),
    ("1", "The Corporate Archive", "rbi archive", "Index any folder of projects. File things by world, owner and department, "
     "search inside files, find duplicates, take snapshots and restore them with every hash checked."),
    ("2", "Marshintine Surveying", "rbi seed", "Minecraft's real structure placement for 15 structure types, slime chunks, "
     "quad witch huts and multi-filter seed search, drawn as maps like the one above."),
    ("3", "The Seed Vault", "rbi vault", "Keep the seeds worth keeping, with names, notes and tags. Export them as CSV, JSON or Markdown."),
    ("4", "Harborlight Building Inspection", "rbi archive udon", "For VRChat and Unity worlds: UdonSharp methods any player can "
     "trigger, editor tools that set fields that don't exist, texture sets, OBJ meshes and broken .meta GUIDs."),
    ("6", "The Baa Pen", "rbi baafetch", "gromfetch, RBI edition: your machine's OS, CPU, memory and every GPU, "
     "beside a RedBaa or a BlueBaa. Linux, Windows and macOS."),
    ("5", "The Terrain Office", "datapacks/", "RBI Marshintine Seasons, a Minecraft 26.3 data pack: autumn woods, "
     "harbour rainforests and sheep country."),
    ("B", "OW2 Import/Export", "rbi crate", "Pack files into a .rbicrate, RBI's own file type with a SHA-256 for every file. Double-click "
     "one to look inside; unpacking refuses anything counterfeit. OW2 always delivers. Eventually."),
]

SEASONS = [  # name, colour, ink, vanilla biome  (colours from tools/build_rbi_datapack.py)
    ("Autumn Woods", "#d9822b", "#160c12", "forest"),
    ("RedBaa's Rust Woods", "#9c3b2a", "#f1dfe3", "dark forest"),
    ("Seasonal Birchwood", "#b8ac58", "#160c12", "birch forest"),
    ("Harbour Rainforest", "#4fa3a8", "#160c12", "jungle"),
    ("Temperate Rainforest", "#4f7f3a", "#f1dfe3", "old-growth taiga"),
    ("Marshintine Pastures", "#e8c27f", "#160c12", "plains and meadow"),
]


def esc(s: str) -> str:
    return html.escape(s, quote=True)


def page(title: str, body: str, current: str, description: str) -> str:
    nav = [("index.html", "Home"), ("getting-started.html", "Get started"), ("guide.html", "Commands"),
           ("lore.html", "Lore"), (RELEASES, "Releases"), (f"https://github.com/{REPO}", "GitHub")]
    links = "".join(
        f'<a href="{href}"{" aria-current=\"page\"" if href == current else ""}>{label}</a>' for href, label in nav)
    full_title = "RBI Archive" if current == "index.html" else f"{title} · RBI Archive"
    return f"""<!doctype html>
<html lang="en-GB">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{esc(full_title)}</title>
<meta name="description" content="{esc(description)}">
<meta name="theme-color" content="#160c12">
<meta property="og:title" content="{esc(full_title)}">
<meta property="og:description" content="{esc(description)}">
<meta property="og:image" content="{SITE_URL}rbi-banner.png">
<meta property="og:url" content="{SITE_URL}{'' if current == 'index.html' else current}">
<meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="rbi-seal.png">
<link rel="preload" href="fonts/SourceSans3.woff" as="font" type="font/woff" crossorigin>
<link rel="preload" href="fonts/Gelasio.woff" as="font" type="font/woff" crossorigin>
<link rel="stylesheet" href="rbi.css">
<script src="rbi.js" defer></script>
</head>
<body>
<a class="skip" href="#main">Skip to content</a>
<header class="masthead">
  <a class="brand" href="index.html"><img src="rbi-seal.png" alt="" width="40" height="40"><span><span class="r">R</span><span class="b">B</span>INDUSTRIES</span></a>
  <nav aria-label="Site">{links}</nav>
</header>
<main id="main">
{body}
</main>
<footer class="foot">
  <img src="rbi-seal.png" alt="The RB Industries seal" width="56" height="56" loading="lazy">
  <p>Manufacturer of anything and everything.<br>Est. Edinburgh, founded by RedBaa and BlueBaa. MIT licence.</p>
  <div class="links"><a href="{RELEASES}">Releases</a><a href="https://github.com/{REPO}/wiki">Wiki</a><a href="https://github.com/{REPO}/issues">Report a problem</a></div>
</footer>
</body>
</html>
"""


def survey_plate(svg_text: str) -> tuple[str, int]:
    """Crops the map to the survey area, drops its own title and legend, and tags dots for the landing animation."""
    m = re.search(r'viewBox="0 0 (\d+) (\d+)"', svg_text)
    if not m:
        raise SystemExit("The map isn't an `rbi seed map` SVG.")
    width = int(m.group(1))
    lines = svg_text.splitlines()
    out, sites = [], 0
    cx0 = cy0 = width / 2
    for ln in lines:
        if ln.startswith("<svg") or ln.startswith("</svg"):
            continue
        y = re.search(r'\by="([\d.]+)"', ln) or re.search(r'\bcy="([\d.]+)"', ln)
        if y and float(y.group(1)) > width - 30 and "<line" not in ln:
            continue  # the legend and footnote below the map
        if ln.startswith("<text") and 'y="24"' in ln:
            continue  # the map's own title
        if ln.startswith("<rect") and 'opacity="0.35"' in ln:
            ln = ln.replace("<rect", '<rect class="slime"', 1)
        if ln.startswith("<circle") and "<title>" in ln:
            c = re.search(r'cx="([\d.]+)" cy="([\d.]+)"', ln)
            d = ((float(c.group(1)) - cx0) ** 2 + (float(c.group(2)) - cy0) ** 2) ** 0.5 / (width / 2)
            ln = ln.replace("<circle", f'<circle class="site" style="--d:{min(d, 1):.3f}"', 1)
            sites += 1
        out.append(ln)
    # One amber sweep from spawn: the survey going out.
    ring = f'<circle class="ring" cx="{cx0}" cy="{cy0}" r="{width / 2 - 20}"/>'
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="30 30 {width - 60} {width - 60}" role="img" '
           f'aria-labelledby="plate-title"><title id="plate-title">Structure map around spawn for the seed Marshintine</title>'
           + "\n".join(out) + ring + "</svg>")
    return svg, sites


def release_line(rel: dict | None) -> str:
    if not rel or not rel.get("tag_name") or not any(a.get("name") == "rbi.jar" for a in rel.get("assets", [])):
        return f'The first automatic release is on its way. Until then, build it with Maven or see <a href="{RELEASES}">Releases</a>.'
    tag = esc(rel["tag_name"])
    when = ""
    try:
        d = dt.datetime.fromisoformat(rel["published_at"].replace("Z", "+00:00"))
        when = f", released {d.day} {d:%B %Y}"
    except (KeyError, ValueError):
        pass
    return (f'Latest: <a href="{esc(rel.get("html_url", RELEASES))}">{tag}</a>{when}. '
            f'Or <a href="{RELEASES}/latest/download/rbi.jar">download rbi.jar</a> and run it with Java 21.')


def home(svg: str, sites: int, status: str, rel: dict | None) -> str:
    legend = "".join(f'<li><i style="background:{c}"></i>{esc(n)}</li>' for n, c in LEGEND)
    floors = "".join(
        f'<li><span class="floor" aria-label="Floor {f}">{f}</span><div class="dept">{esc(name)}<code>{esc(cmd)}</code></div><p>{esc(text)}</p></li>'
        for f, name, cmd, text in FLOORS)
    swatches = "".join(
        f'<div class="swatch" style="background:{bg};color:{ink}">{esc(n)}<small>was: {esc(b)}</small></div>'
        for n, bg, ink, b in SEASONS)
    commands = {
        "unix": ("Mac and Linux", "curl -fsSL https://edx-x11.github.io/rbi/install.sh | sh"),
        "windows": ("Windows", "irm https://edx-x11.github.io/rbi/install.ps1 | iex"),
        "update": ("Update", "rbi update"),
    }
    tabs = "".join(
        f'<button role="tab" id="tab-{k}" data-os="{k}" aria-controls="cmd-{k}" aria-selected="{str(i == 0).lower()}" tabindex="{0 if i == 0 else -1}">{label}</button>'
        for i, (k, (label, _)) in enumerate(commands.items()))
    panels = "".join(
        f'<div class="command" role="tabpanel" id="cmd-{k}" aria-labelledby="tab-{k}"{"" if i == 0 else " hidden"}>'
        f'<code id="code-{k}">{esc(cmd)}</code><button class="copy" type="button" data-copy="code-{k}">Copy</button></div>'
        for i, (k, (_, cmd)) in enumerate(commands.items()))
    return f"""
<section class="hero">
  <div>
    <h1 class="wordmark"><span class="r">R</span><span class="b">B</span>INDUSTRIES</h1>
    <p class="tagline">Manufacturer of anything and everything.</p>
    <p class="lede">RBI Archive files your projects, surveys your Minecraft seeds, inspects your VRChat worlds and
      values the lot in BaaBucks. One small program, nothing else to install but Java.</p>
    <div class="get">
      <div class="tabs" role="tablist" aria-label="How to install">{tabs}</div>
      {panels}
      <p class="release">{release_line(rel)}</p>
    </div>
  </div>
  <figure class="plate">
    {svg}
    <figcaption><span><strong>Marshintine</strong>, surveyed by <code>rbi seed map</code></span><span>{sites} structure sites within 700 blocks of spawn</span></figcaption>
    <ul class="legend" aria-label="Map key">{legend}</ul>
  </figure>
</section>

<section class="band" aria-labelledby="directory">
  <h2 id="directory">Building directory</h2>
  <p class="intro">Every department is a command. Each one prints its own help: <code>rbi help archive</code>.</p>
  <ol class="directory">{floors}</ol>
</section>

<section class="band" aria-labelledby="memo">
  <div class="memo">
    <div>
      <h2 id="memo">Today's memo</h2>
      <p class="note">This is <code>rbi status</code> run on this repository when the site was built. The numbers are
        real; the currency is not.</p>
    </div>
    <pre aria-label="Output of rbi status">{esc(status.rstrip())}</pre>
  </div>
</section>

<section class="band" aria-labelledby="seasons">
  <div class="seasons">
    <div>
      <h2 id="seasons">Marshintine Seasons</h2>
      <p class="intro">A data pack for Minecraft 26.3 that turns vanilla forests, jungles and plains into the seasons of
        Marshintine, with leaf litter, fallen trees and hay bales. Colours change straight away, even in chunks you've
        explored; new features grow in new chunks.</p>
      <div class="actions">
        <a class="button" href="{RELEASES}/latest/download/rbi-marshintine-seasons.zip">Download the data pack</a>
        <a class="button quiet" href="https://github.com/{REPO}/tree/main/datapacks/rbi-marshintine-seasons">Read about it</a>
      </div>
    </div>
    <div class="swatches" role="list">{swatches.replace('<div class="swatch"', '<div role="listitem" class="swatch"')}</div>
  </div>
</section>
"""


def guide_page(i: int, md_text: str) -> tuple[str, str]:
    md_text = re.sub(r'<p align="center"><img[^>]*></p>\s*', "", md_text)
    md_text = re.sub(r"\[\[([^\]]+)\]\]", lambda m: f"[{m.group(1)}]({WIKI_LINKS.get(m.group(1), '#')})", md_text)
    body = markdown.markdown(md_text, extensions=["tables", "fenced_code", "toc", "sane_lists"], output_format="html5")
    body = body.replace("\\|", "|")  # GitHub-style escaped pipes inside table cells
    # Links between wiki pages ("Getting-Started") become site pages.
    for f, pg, _ in GUIDE:
        body = body.replace(f'href="https://github.com/{REPO}/wiki/{Path(f).stem}"', f'href="{pg}"')
    title = re.search(r"<h1[^>]*>(.*?)</h1>", body)
    title_text = re.sub("<[^>]+>", "", title.group(1)) if title else GUIDE[i][2]
    side = "".join(
        f'<li><a href="{pg}"{" aria-current=\"page\"" if j == i else ""}>{esc(t)}</a></li>' for j, (_, pg, t) in enumerate(GUIDE))
    prev = f'<a class="prev" href="{GUIDE[i - 1][1]}"><span>Previous</span>{esc(GUIDE[i - 1][2])}</a>' if i > 0 else ""
    nxt = f'<a class="next" href="{GUIDE[i + 1][1]}"><span>Next</span>{esc(GUIDE[i + 1][2])}</a>' if i + 1 < len(GUIDE) else ""
    return title_text, f"""
<div class="doc">
  <aside><h2>Guide</h2><ol>{side}</ol>
    <p><a href="https://github.com/{REPO}/wiki/{Path(GUIDE[i][0]).stem}">This page on the wiki</a></p></aside>
  <article class="prose">{body}<nav class="pager" aria-label="Guide pages">{prev}{nxt}</nav></article>
</div>
"""


def build(args) -> None:
    out = Path(args.out)
    if out.exists():
        shutil.rmtree(out)
    shutil.copytree(ROOT / "site/static", out)
    shutil.copy(ROOT / "docs/brand/rbi-logo.png", out / "rbi-seal.png")
    shutil.copy(ROOT / "docs/brand/rbi-banner.png", out / "rbi-banner.png")
    for f in ("install.sh", "install.ps1"):
        shutil.copy(ROOT / "dist" / f, out / f)

    rel = json.loads(Path(args.release).read_text()) if args.release and Path(args.release).exists() else None
    svg, sites = survey_plate(Path(args.map).read_text(encoding="utf-8"))
    status = Path(args.status).read_text(encoding="utf-8")
    (out / "index.html").write_text(page("Home", home(svg, sites, status, rel), "index.html",
                                         "RBI Archive: a project file database, Minecraft seed surveyor and VRChat world inspector."),
                                    encoding="utf-8")
    for i, (f, pg, t) in enumerate(GUIDE):
        title, body = guide_page(i, (ROOT / "wiki" / f).read_text(encoding="utf-8"))
        (out / pg).write_text(page(title, body, pg if pg in ("getting-started.html", "guide.html", "lore.html") else "",
                                   f"RBI Archive guide: {t}."), encoding="utf-8")
    (out / "404.html").write_text(page("Not found", """
<section class="band"><h2>This page went to OW2</h2>
<p class="intro">It isn't here. It might have been moved, or traded to a dealer between worlds.</p>
<div class="actions"><a class="button" href="index.html">Back to the lobby</a></div></section>""", "", "Page not found.")
                              .replace("<head>", '<head>\n<base href="/rbi/">', 1), encoding="utf-8")
    (out / ".nojekyll").write_text("")
    print(f"Built {out}: home + {len(GUIDE)} guide pages, {sites} map sites")


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--map", required=True)
    ap.add_argument("--status", required=True)
    ap.add_argument("--release")
    ap.add_argument("--out", default=str(ROOT / "_site"))
    build(ap.parse_args())
