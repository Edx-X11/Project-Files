# RBI Marshintine Seasons

*RBIndustries Terrain Office. Manufacturer of anything and everything, including weather.*

A data pack for **Minecraft 26.3** (data pack format 121). It restyles vanilla biomes into
the seasons of Marshintine and adds a few RBI features. Terrain shape, biome placement, structures and ores
are vanilla, so it works next to most other packs and on existing worlds.

| Biome | Becomes | Adds |
|---|---|---|
| `minecraft:forest` | Marshintine Autumn Woods | `rbi:autumn_leaf_litter`, `rbi:fallen_oak_tree`, `rbi:harvest_pumpkins` |
| `minecraft:flower_forest` | Marshintine Autumn Gardens | `rbi:autumn_leaf_litter` |
| `minecraft:birch_forest` | Seasonal Birchwood | `rbi:autumn_leaf_litter` |
| `minecraft:old_growth_birch_forest` | Old Seasonal Birchwood | `rbi:autumn_leaf_litter` |
| `minecraft:dark_forest` | RedBaa's Rust Woods | `rbi:autumn_leaf_litter`, `rbi:fallen_dark_oak_tree` |
| `minecraft:jungle` | Harbour Rainforest | `rbi:rainforest_ferns` |
| `minecraft:sparse_jungle` | Harbour Rainforest Edge | `rbi:rainforest_ferns` |
| `minecraft:bamboo_jungle` | Harbour Bamboo Rainforest | `rbi:rainforest_ferns` |
| `minecraft:old_growth_spruce_taiga` | Temperate Rainforest | `rbi:moss_boulder`, `rbi:rainforest_ferns` |
| `minecraft:old_growth_pine_taiga` | Temperate Pine Rainforest | `rbi:moss_boulder`, `rbi:rainforest_ferns` |
| `minecraft:plains` | Marshintine Pastures | `rbi:hay_bale_pile` |
| `minecraft:sunflower_plains` | Marshintine Sunflower Pastures | `rbi:hay_bale_pile` |
| `minecraft:meadow` | Marshintine Highland Meadow | `rbi:hay_bale_pile` |

RBI features (`data/rbi/worldgen/`): `hay_bale_pile` (hay with the odd bale of RedBaa red and BlueBaa teal
wool), `fallen_dark_oak_tree` (vanilla has no fallen dark oak), `moss_boulder`, plus placements for leaf litter,
fallen oaks, pumpkin harvests and rainforest ferns.

## Install

Copy this folder (or a zip of it) into `world/datapacks/`, then `/reload` or restart. On a Paper server, the
world folder is the one named in `server.properties` (`level-name`).

- **Colours** (leaves, grass, fog, water) apply everywhere straight away, including chunks you've explored.
- **Features** (leaf litter, fallen trees, hay bales...) only appear in **newly generated** chunks.
- To remove it, delete the folder and `/reload`. Nothing is stored in the world.

## Compatibility

It replaces 13 vanilla biome files. Another pack that also replaces one of these biomes wins or loses
depending on load order (`/datapack list`). Packs that only add features through their own biomes are fine.

## Rebuilding for a new Minecraft version

```bash
git clone --depth 1 --branch <version>-data https://github.com/misode/mcmeta vanilla
python3 tools/build_rbi_datapack.py vanilla datapacks/rbi-marshintine-seasons
python3 tools/check_rbi_datapack.py vanilla datapacks/rbi-marshintine-seasons
```

Update `PACK_FORMAT` in the build script first. The checker makes sure every reference exists and that no
feature-order cycle was introduced (the error that stops world generation).

Made by RBIndustries (EDX). MIT licence, like the rest of the repository. Vanilla biome data is Mojang's.
