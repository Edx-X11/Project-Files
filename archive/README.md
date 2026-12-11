# The Basement (archive/)

> *RBI Records Department, sub-level 2. Mind the dehumidifier.*

Everything in here is EDX's older work, kept for history and for salvage. None of it is built or run by
the RBI Archive (`src/`). It used to live in `Unused/`; it moved here so the repository root stays clean
and the tool can scan, file and report on it like any other collection.

The generated catalogue of the whole repository is in [INDEX.md](INDEX.md) (rebuild it with
`java -jar target/rbi.jar archive report --out archive/INDEX.md --title "RBI Archive: repository catalogue"`).

## What's here

| Folder | What it is | State |
|---|---|---|
| `java-prototype/` | The original `Main.java` + `SeedGenerator.java` seed finder, and the old README | Superseded by `rbi seed`. See the notes below. |
| `javascript/` | Two seed scripts that used to sit in `src/main/java/scripts/` | Their "village check" is a random coin flip, not Minecraft's placement. |
| `lua/` | Two Lua seed generators | Same idea as the JavaScript; no real structure maths. |
| `minecraft-datapack/` | A custom terrain data pack ("beta seeds") | Does not load as-is. See below. |
| `python/` | An OpenAI seed idea generator, a mail sender, a performance logger, a backup script | Credentials were placeholders; read before running. |
| `rust-backup-logger/` | A file backup logger in Rust | Doesn't compile yet (see below). `cargo.toml` was renamed `Cargo.toml`. |
| `c/` | TCP client and server, Linux kernel module experiments, a file downloader | Learning code. The kernel modules need kernel headers and root to load: don't load them on a machine you care about. |
| `cpp/` | A Qt terminal, a process profiler, a toy firewall, two games, a language-processing toy | Learning code. |
| `assembly/` | Two x86 assembly experiments | Learning code. |
| `basic/` | Four BASIC programs | Learning code. |
| `web/` | A Minecraft-themed personal site with nine CSS themes | Static HTML; open `index.html`. |
| `backups/` | Where an old backup script wrote its output | Only a note. |

## Salvage notes

These come from the code review that went with the RBI Archive rewrite.

**`java-prototype/`**
- `SeedGenerator` used `nextLong() & 0xFFFFFFFFL`, so it only ever produced 32-bit seeds: three quarters of a
  billion billion possible worlds were unreachable. `rbi seed random` uses the full 64-bit range.
- "Has a village nearby" was `random.nextBoolean()`. The new `structure/` package reproduces Minecraft's real
  `random_spread` placement and is checked against 10,885 reference values (`tools/reference_placement.py`).
- JUnit 4.12 was a compile-scope dependency and nothing used it.

**`minecraft-datapack/`**
- Files are under `data/dimension/...` and `data/beta-seeds/...`, but the overworld settings have to be in
  `data/minecraft/...` to replace anything.
- 692 references point at a `hybrid_beta:` namespace that isn't in the pack, so the game refuses to load it.
  The names suggest it started from the third-party *Hybrid Beta* pack: check that pack's licence before
  publishing anything derived from it.
- Several files aren't valid JSON; `gravel_beach.json` and `sand_beach.json` are identical (`rbi archive dupes`).
- Minecraft 26.x renamed several data-pack fields, so even a fixed copy needs a pass against the target
  version's vanilla data.

**`python/`**
- `seed-gen-openai.py` and `auto-mail.py` had placeholder secrets in the source. Put real ones in environment
  variables, never in the file. `.gitignore` now blocks `.env` files.
- `seed-gen-openai.py` uses the old `openai.Completion` API, which current versions of the library removed.

**`rust-backup-logger/`**
- `SystemTime` has no `strftime`: use the `chrono` crate (`chrono::Local::now().format(...)`).
- The manifest must be called `Cargo.toml` (capital C); it has been renamed. Cargo also expects the code in
  `src/main.rs`, or a `[[bin]]` entry with `path = "backuplogger.rs"`.

## House rules

- Nothing here runs in CI. If something gets rescued, it moves to its own folder or repository with tests.
- File things with the archive instead of renaming them:
  `java -jar target/rbi.jar archive file "archive/python/**" --dept infra --owner redbaa`.
