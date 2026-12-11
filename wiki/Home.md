<p align="center"><img src="https://raw.githubusercontent.com/Edx-X11/Project-Files/main/docs/brand/rbi-banner.png" alt="RBIndustries banner" width="640"></p>

# RBI Archive wiki

> *Welcome to RBIndustries, manufacturer of anything and everything. Please take a lanyard. Do not feed OW2.*

**RBI Archive** is a single Java 21 tool, with no runtime dependencies, for people who keep many small
projects across many games. It is two things at once:

- a **real developer tool**: a project-file database with tagging, search, duplicates, snapshots and crates,
  a Minecraft seed surveyor that uses the game's real structure maths, and an inspector for VRChat / Unity
  world files;
- an **in-universe corporate archive** for the RBIndustries multiverse, where every file belongs to a world,
  a Baa and a department, and is valued in BaaBucks.

## Pages

| Page | Read it when |
|---|---|
| [[Getting Started]] | You want it running in five minutes (Windows, macOS, Linux, Replit). |
| [[User Guide and Commands]] | You want every command, option and example. |
| [[Architecture and Data Model]] | You want to know how it works, what's on disk, and how the maths is checked. |
| [[Lore and Multiverse Integration]] | You want to know who the Baas are and why there's a black-market dealer in the zip code. |
| [[Future Roadmap and Contributing]] | You want to help, or to know what's next. |

## The thirty-second version

```bash
mvn -B package
java -jar target/rbi.jar archive scan      # index this folder
java -jar target/rbi.jar status            # the quarterly status report, in BaaBucks
java -jar target/rbi.jar seed info Marshintine
java -jar target/rbi.jar archive udon --problems   # check a VRChat project's UdonSharp scripts
java -jar target/rbi.jar serve             # local dashboard at http://127.0.0.1:8080
```

## Departments at a glance

| Department | Command | What it does |
|---|---|---|
| The Corporate Archive | `rbi archive` | Index, file, search, deduplicate, snapshot and report on a folder |
| Marshintine Surveying | `rbi seed` | Structures, slime chunks, farms, seed search, SVG maps, world files |
| The Seed Vault | `rbi vault` | Save, tag and find seeds you like |
| Harborlight Building Inspection | `rbi archive udon / textures / meshes / unity` | VRChat and Unity checks |
| OW2 Import/Export | `rbi crate` | Verified zips for moving work between machines |
| Terrain Office | `datapacks/rbi-marshintine-seasons` | The RBI Minecraft 26.3 data pack: autumn woods, rainforests, sheep country |
| Finance | `rbi status`, `rbi serve` | BaaBucks valuation, the status memo, the dashboard |

<sub>Est. Edinburgh · Headquartered in Marshintine · Founded by RedBaa & BlueBaa</sub>
