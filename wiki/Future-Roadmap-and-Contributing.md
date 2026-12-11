# Future Roadmap and Contributing

## Done in 2.0.0

- The Corporate Archive: scan with move detection, hand filing, globbing, search inside files, duplicates,
  snapshots with verified restore, Markdown and JSON reports.
- Marshintine Surveying: 15 structure types across 1.16 to 26.x, slime chunks and farm spots, multi-structure
  groups with AFK spots, a parallel multi-filter seed search, SVG maps, reading world files (including 26.1's
  `world_gen_settings.dat`).
- The Seed Vault, OW2 crates, the status report, the local dashboard.
- Harborlight Building Inspection: UdonSharp, texture sets, OBJ meshes, Unity GUIDs.
- CI with a smoke test, tagged releases, this wiki.

## Next

**Quick wins**
- `rbi archive scan --watch` (re-scan when files change).
- `rbi archive udon --fix-hints`: print the exact rename or `NetworkCalling.InNetworkCall` guard to paste.
- Audio checks for world folders (sample rate, length, mono/stereo for spatial sounds, `.meta` load type).
- A `--since` filter for `list` and `search` (files changed in the last N days).

**Bigger**
- Biome checks for structure attempts, so the surveyor can say "confirmed" instead of "attempt". This needs a
  port of Minecraft's multi-noise biome source; it's the largest single piece of work on the list.
- Structure placement for data packs that change structure sets (read `worldgen/structure_set` JSON).
- Unity scene graph reading: which prefab instances use which materials, unused assets, and the duplicate
  renderers that material dumps sometimes reveal.
- An E_DX Rose theme for the dashboard, next to the dusk palette.

**Moonshots**
- A VRChat in-world Archive board (UdonSharp) that shows the status report from a published JSON file.
- A Minecraft companion mod that writes a world's survey into an in-game map item.
- Archive sync between machines with crates and snapshot diffs ("OW2 Express").

## Contributing

1. Fork, branch, and keep changes focused (one feature or fix per pull request).
2. **No runtime dependencies.** If you need a format, write a small reader in `util/` with limits on size and depth.
3. Add or update tests. Bug fixes need a test that failed before the fix.
4. Run `mvn -B verify`. CI runs the same thing plus a smoke test of the jar.
5. User-facing text: short sentences, plain words, say what to do next. Lore is welcome in memos and
   flavour lines, never in error messages that someone needs to act on.
6. Changing structure maths? Regenerate the vectors with `python3 tools/reference_placement.py` and explain
   in the pull request where the new values come from.

### How releases work

You don't make releases by hand. When a change to the tool lands on `main`, the **Release** workflow builds and
tests it as version `<series>.<build>` and publishes `rbi.jar`, `rbi.jar.sha256`, the launchers, the installers
and the data pack. `rbi update` and the installers pick it up straight away, and the **Pages** workflow rebuilds
the website with the new version.

The series (`2.1`) is `<revision>` in `pom.xml`. Change it for a bigger step (`2.2-dev`, `3.0-dev`).

### Code style

- Java 21: records, sealed interfaces, switch expressions, `var` where the type is obvious.
- Format numbers with `Locale.ROOT`. Write files through `AtomicFiles`.
- Anything that extracts or restores files must resolve the target path and check it stays inside the folder.

### Reporting a problem

Open an issue with the command you ran, what you expected and what happened. For world-building checks,
a small sample file that shows the problem helps a lot. Please don't attach whole projects, server files,
`server.properties`, `usercache.json` or anything with passwords or IP addresses in it.

### Licence

By contributing you agree your work is released under the project's MIT licence.
