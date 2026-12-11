#!/usr/bin/env python3
"""
Builds "RBI Marshintine Seasons", the RBIndustries terrain data pack, from vanilla Minecraft data.

It never copies third-party content. Every file is either:
  * an RBI original (data/rbi/...): features and placements written here, or
  * a vanilla biome (data/minecraft/worldgen/biome/...) copied from the vanilla data you point it at,
    with RBI colours and RBI features appended.

Vanilla features are never added to vanilla biomes (that can create a "feature order cycle", which stops
world generation). Only RBI placed features are added, always at the end of a step and always in the same
global order, so the order graph stays acyclic. tools/check_rbi_datapack.py verifies this.

Usage:
  git clone --depth 1 --branch 26.3-data https://github.com/misode/mcmeta vanilla-26.3
  python3 tools/build_rbi_datapack.py vanilla-26.3 datapacks/rbi-marshintine-seasons
"""
import json
import shutil
import sys
from pathlib import Path

PACK_FORMAT = 121          # Minecraft 26.3 data pack format
MC_VERSION = "26.3"

VEGETAL = 9                # GenerationStep.Decoration.VEGETAL_DECORATION
LOCAL_MODIFICATIONS = 2    # GenerationStep.Decoration.LOCAL_MODIFICATIONS

# --------------------------------------------------------------------------------------------- RBI features

TRAPEZOID = lambda r: {"type": "minecraft:trapezoid", "max": r, "min": -r, "plateau": 0}
SPREAD = {"type": "minecraft:offset", "x": TRAPEZOID(7), "y": TRAPEZOID(3), "z": TRAPEZOID(7)}
ON_GRASS = {
    "type": "minecraft:block_predicate_filter",
    "predicate": {
        "type": "minecraft:all_of",
        "predicates": [
            {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"},
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:grass_block", "offset": [0, -1, 0]},
        ],
    },
}
IN_AIR = {"type": "minecraft:block_predicate_filter",
          "predicate": {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"}}

FEATURES = {
    # Hay bales with the odd bale of RedBaa red and BlueBaa teal wool: sheep country.
    "hay_bale_pile": {
        "type": "minecraft:block_pile",
        "state_provider": {
            "type": "minecraft:weighted",
            "entries": [
                {"data": "minecraft:hay_block", "weight": 16},
                {"data": "minecraft:white_wool", "weight": 3},
                {"data": "minecraft:red_wool", "weight": 1},
                {"data": "minecraft:cyan_wool", "weight": 1},
            ],
        },
    },
    # A fallen dark oak, mushrooms on top: vanilla has fallen oak, birch, spruce and jungle, not dark oak.
    "fallen_dark_oak_tree": {
        "type": "minecraft:fallen_tree",
        "log_decorators": [
            {
                "type": "minecraft:attached_to_logs",
                "block_provider": {
                    "type": "minecraft:weighted",
                    "entries": [
                        {"data": "minecraft:brown_mushroom", "weight": 3},
                        {"data": "minecraft:red_mushroom", "weight": 1},
                    ],
                },
                "directions": ["up"],
                "probability": 0.15,
            }
        ],
        "log_length": {"type": "minecraft:uniform", "max_inclusive": 8, "min_inclusive": 5},
        "stump_decorators": [{"type": "minecraft:trunk_vine"}],
        "trunk_provider": {"id": "minecraft:dark_oak_log", "properties": {"axis": "y"}},
    },
    # Moss boulders for the temperate rainforest floor.
    "moss_boulder": {
        "type": "minecraft:block_blob",
        "can_place_on": {"type": "minecraft:matching_block_tag", "tag": "minecraft:forest_rock_can_place_on"},
        "state": "minecraft:moss_block",
    },
}

PLACED = {
    # Order matters: every biome gets the subset it uses, in this order (see module docstring).
    "autumn_leaf_litter": {
        "feature": "minecraft:leaf_litter",
        "placement": [
            {"type": "minecraft:count", "count": 3},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:count", "count": 32},
            SPREAD,
            ON_GRASS,
        ],
    },
    "fallen_dark_oak_tree": {
        "feature": "rbi:fallen_dark_oak_tree",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 6},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:block_predicate_filter",
             "predicate": {"type": "minecraft:would_survive", "state": "minecraft:dark_oak_sapling"}},
        ],
    },
    "fallen_oak_tree": {
        "feature": "minecraft:fallen_oak_tree",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 8},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:block_predicate_filter",
             "predicate": {"type": "minecraft:would_survive", "state": "minecraft:oak_sapling"}},
        ],
    },
    "harvest_pumpkins": {
        "feature": "minecraft:pumpkin",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 48},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:count", "count": 64},
            SPREAD,
            ON_GRASS,
        ],
    },
    "rainforest_ferns": {
        "feature": "minecraft:large_fern",
        "placement": [
            {"type": "minecraft:count", "count": 2},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:count", "count": 48},
            SPREAD,
            IN_AIR,
        ],
    },
    "hay_bale_pile": {
        "feature": "rbi:hay_bale_pile",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 160},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
            {"type": "minecraft:biome"},
            {"type": "minecraft:block_predicate_filter",
             "predicate": {"type": "minecraft:matching_blocks", "blocks": "minecraft:grass_block", "offset": [0, -1, 0]}},
        ],
    },
    # Local modifications step (boulders sit before vegetation, like vanilla's forest_rock).
    "moss_boulder": {
        "feature": "rbi:moss_boulder",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 3},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
            {"type": "minecraft:biome"},
        ],
    },
}
GLOBAL_ORDER = list(PLACED)

# ------------------------------------------------------------------------------------------ biome restyles
# name: (RBI name, effects to set, attributes to set, {step: [rbi placed features]})

AMBER = "#e0a458"
BIOMES = {
    "forest": ("Marshintine Autumn Woods",
               {"foliage_color": "#d9822b", "grass_color": "#a8a04a", "dry_foliage_color": "#8c4a1c"},
               {"minecraft:visual/fog_color": "#d8c7b0"},
               {VEGETAL: ["autumn_leaf_litter", "fallen_oak_tree", "harvest_pumpkins"]}),
    "flower_forest": ("Marshintine Autumn Gardens",
                      {"foliage_color": "#e0a458", "grass_color": "#b0a656"},
                      {},
                      {VEGETAL: ["autumn_leaf_litter"]}),
    "birch_forest": ("Seasonal Birchwood",
                     {"grass_color": "#b8ac58"},
                     {},
                     {VEGETAL: ["autumn_leaf_litter"]}),
    "old_growth_birch_forest": ("Old Seasonal Birchwood",
                                {"grass_color": "#b8ac58"},
                                {},
                                {VEGETAL: ["autumn_leaf_litter"]}),
    "dark_forest": ("RedBaa's Rust Woods",
                    {"foliage_color": "#9c3b2a", "dry_foliage_color": "#6e3020"},
                    {"minecraft:visual/fog_color": "#b9a08c"},
                    {VEGETAL: ["autumn_leaf_litter", "fallen_dark_oak_tree"]}),
    "jungle": ("Harbour Rainforest",
               {"water_color": "#4fa3a8"},
               {"minecraft:visual/fog_color": "#c8dcd6", "minecraft:visual/water_fog_color": "#2f6f73"},
               {VEGETAL: ["rainforest_ferns"]}),
    "sparse_jungle": ("Harbour Rainforest Edge",
                      {"water_color": "#4fa3a8"},
                      {"minecraft:visual/fog_color": "#c8dcd6", "minecraft:visual/water_fog_color": "#2f6f73"},
                      {VEGETAL: ["rainforest_ferns"]}),
    "bamboo_jungle": ("Harbour Bamboo Rainforest",
                      {"water_color": "#4fa3a8"},
                      {"minecraft:visual/fog_color": "#c8dcd6", "minecraft:visual/water_fog_color": "#2f6f73"},
                      {VEGETAL: ["rainforest_ferns"]}),
    "old_growth_spruce_taiga": ("Temperate Rainforest",
                                {"grass_color": "#5f8f4a", "foliage_color": "#4f7f3a"},
                                {"minecraft:visual/fog_color": "#b8c8c0"},
                                {LOCAL_MODIFICATIONS: ["moss_boulder"], VEGETAL: ["rainforest_ferns"]}),
    "old_growth_pine_taiga": ("Temperate Pine Rainforest",
                              {"grass_color": "#5f8f4a", "foliage_color": "#4f7f3a"},
                              {"minecraft:visual/fog_color": "#b8c8c0"},
                              {LOCAL_MODIFICATIONS: ["moss_boulder"], VEGETAL: ["rainforest_ferns"]}),
    "plains": ("Marshintine Pastures", {}, {}, {VEGETAL: ["hay_bale_pile"]}),
    "sunflower_plains": ("Marshintine Sunflower Pastures", {}, {}, {VEGETAL: ["hay_bale_pile"]}),
    "meadow": ("Marshintine Highland Meadow", {}, {}, {VEGETAL: ["hay_bale_pile"]}),
}


def write(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(data, str):
        path.write_text(data, encoding="utf-8")
    else:
        path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def build(vanilla: Path, out: Path) -> None:
    vbiomes = vanilla / "data/minecraft/worldgen/biome"
    if not vbiomes.is_dir():
        sys.exit(f"No vanilla biomes in {vbiomes}. Point this at a misode/mcmeta '{MC_VERSION}-data' checkout.")
    version = json.loads((vanilla / "version.json").read_text()) if (vanilla / "version.json").exists() else {}
    if version and version.get("data_pack_version") != PACK_FORMAT:
        sys.exit(f"Vanilla data is for {version.get('id')} (format {version.get('data_pack_version')}); this build targets {PACK_FORMAT}.")

    if out.exists():
        shutil.rmtree(out)
    data = out / "data"

    for name, body in FEATURES.items():
        write(data / f"rbi/worldgen/feature/{name}.json", body)
    for name, body in PLACED.items():
        write(data / f"rbi/worldgen/placed_feature/{name}.json", body)

    for biome, (title, effects, attributes, additions) in BIOMES.items():
        src = vbiomes / f"{biome}.json"
        b = json.loads(src.read_text())
        b.setdefault("effects", {}).update(effects)
        b.setdefault("attributes", {}).update(attributes)
        for step, names in additions.items():
            ordered = [n for n in GLOBAL_ORDER if n in names]
            b["features"][step] = list(b["features"][step]) + [f"rbi:{n}" for n in ordered]
        write(data / f"minecraft/worldgen/biome/{biome}.json", b)

    # A short welcome on load (and on /reload).
    write(data / "rbi/function/load.mcfunction",
          'tellraw @a [{"text":"RB","color":"#C8414B","bold":true},{"text":"INDUSTRIES","color":"#F3E6D3","bold":true},'
          '{"text":"  Marshintine Seasons terrain office is open. New chunks only; please wipe your hooves.","color":"#E0A458"}]\n')
    write(data / "minecraft/tags/function/load.json", {"values": ["rbi:load"]})

    write(out / "pack.mcmeta", {
        "pack": {
            "description": [
                {"text": "RB", "color": "#C8414B", "bold": True},
                {"text": "INDUSTRIES ", "color": "#F3E6D3", "bold": True},
                {"text": "Marshintine Seasons", "color": "#E0A458"},
                {"text": f"\nAutumn woods, rainforests, sheep country  [{MC_VERSION}]", "color": "#F3E6D3"},
            ],
            "pack_format": PACK_FORMAT,
            "min_format": [PACK_FORMAT, 0],
            "max_format": [PACK_FORMAT, 0],
        }
    })

    rows = "\n".join(f"| `minecraft:{b}` | {t} | {', '.join('`rbi:' + n + '`' for s in sorted(a) for n in a[s])} |"
                     for b, (t, _, _, a) in BIOMES.items())
    write(out / "README.md", f"""# RBI Marshintine Seasons

*RBIndustries Terrain Office. Manufacturer of anything and everything, including weather.*

A data pack for **Minecraft {MC_VERSION}** (data pack format {PACK_FORMAT}). It restyles vanilla biomes into
the seasons of Marshintine and adds a few RBI features. Terrain shape, biome placement, structures and ores
are vanilla, so it works next to most other packs and on existing worlds.

| Biome | Becomes | Adds |
|---|---|---|
{rows}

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
""")
    print(f"Built {out} ({len(BIOMES)} biomes, {len(FEATURES)} features, {len(PLACED)} placements)")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    build(Path(sys.argv[1]), Path(sys.argv[2]))
