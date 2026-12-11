#!/usr/bin/env python3
"""
Checks a data pack against vanilla data without starting Minecraft:

  1. every JSON file parses, and pack.mcmeta has the expected format;
  2. every biome has 11 feature steps and only refers to placed features that exist (pack or vanilla);
  3. every placed feature refers to a feature that exists, and every RBI feature uses a feature type that
     vanilla uses too;
  4. block and block-tag ids used by RBI features exist in vanilla (via vanilla data);
  5. there is no feature order cycle across ALL overworld/nether/end biomes (pack overrides + vanilla).
     Minecraft refuses to generate the world when two biomes order the same features differently.

Usage: python3 tools/check_rbi_datapack.py <vanilla mcmeta data checkout> <pack folder>
Exit code 0 when everything passes.
"""
import json
import re
import sys
from pathlib import Path


def load(p: Path):
    return json.loads(p.read_text(encoding="utf-8"))


def registry(root: Path, kind: str) -> dict:
    """id -> path for every <ns>/worldgen/<kind>/... file under root/data."""
    out = {}
    for f in (root / "data").glob(f"*/worldgen/{kind}/**/*.json"):
        ns = f.relative_to(root / "data").parts[0]
        rel = f.relative_to(root / "data" / ns / "worldgen" / kind).with_suffix("")
        out[f"{ns}:{rel.as_posix()}"] = f
    return out


def main(vanilla: Path, pack: Path) -> int:
    errors = []
    meta = load(pack / "pack.mcmeta")
    fmt = load(vanilla / "version.json")["data_pack_version"] if (vanilla / "version.json").exists() else None
    if fmt is not None and meta["pack"].get("pack_format") != fmt:
        errors.append(f"pack_format {meta['pack'].get('pack_format')} but vanilla is {fmt}")

    for f in pack.rglob("*.json"):
        try:
            load(f)
        except ValueError as e:
            errors.append(f"{f}: not valid JSON ({e})")

    v_placed, p_placed = registry(vanilla, "placed_feature"), registry(pack, "placed_feature")
    v_feat, p_feat = registry(vanilla, "feature"), registry(pack, "feature")
    v_biome, p_biome = registry(vanilla, "biome"), registry(pack, "biome")
    placed = {**v_placed, **p_placed}
    feats = {**v_feat, **p_feat}
    biomes = {**v_biome, **p_biome}

    vanilla_types = {load(f).get("type") for f in v_feat.values()}
    vanilla_text = "\n".join(f.read_text() for f in list(v_feat.values()) + list(v_placed.values()))
    known_ids = set(re.findall(r'"(minecraft:[a-z0-9_/]+)"', vanilla_text))
    for tagdir in (vanilla / "data/minecraft/tags").glob("*"):
        for t in tagdir.rglob("*.json"):
            known_ids.add("minecraft:" + t.relative_to(tagdir).with_suffix("").as_posix())
            for v in load(t).get("values", []):
                if isinstance(v, str) and not v.startswith("#"):
                    known_ids.add(v)

    for bid, f in p_biome.items():
        b = load(f)
        if bid in v_biome:
            vb = load(v_biome[bid])
            if set(b) != set(vb):
                errors.append(f"{bid}: top-level keys {sorted(set(b) ^ set(vb))} differ from vanilla")
        if len(b.get("features", [])) != 11:
            errors.append(f"{bid}: {len(b.get('features', []))} feature steps, expected 11")
        for step in b.get("features", []):
            for pf in step:
                if pf not in placed:
                    errors.append(f"{bid}: unknown placed feature {pf}")
            if len(step) != len(set(step)):
                errors.append(f"{bid}: a placed feature is listed twice in one step")

    for pid, f in p_placed.items():
        feat = load(f).get("feature")
        if isinstance(feat, str) and feat not in feats:
            errors.append(f"{pid}: unknown feature {feat}")
    for fid, f in p_feat.items():
        body = load(f)
        if body.get("type") not in vanilla_types:
            errors.append(f"{fid}: feature type {body.get('type')} isn't used by any vanilla feature")
        for ref in re.findall(r'"(minecraft:[a-z0-9_/]+)"', json.dumps(body)):
            if ref not in known_ids and ref != body.get("type"):
                errors.append(f"{fid}: {ref} doesn't appear anywhere in vanilla data (typo?)")

    # Feature order cycles: per step, edge a -> b when a comes before b in some biome.
    for step in range(11):
        edges = {}
        for bid, f in biomes.items():
            feats_in_step = load(f).get("features", [])
            if step >= len(feats_in_step):
                continue
            seq = feats_in_step[step]
            for i, a in enumerate(seq):
                for b2 in seq[i + 1:]:
                    edges.setdefault(a, set()).add(b2)
        state = {}

        def visit(n, path):
            state[n] = 1
            for m in edges.get(n, ()):
                if state.get(m) == 1:
                    errors.append(f"feature order cycle in step {step}: {' -> '.join(path + [n, m])}")
                    return True
                if state.get(m) is None and visit(m, path + [n]):
                    return True
            state[n] = 2
            return False

        for n in list(edges):
            if state.get(n) is None and visit(n, []):
                break

    print(f"Checked {len(p_biome)} biome overrides, {len(p_feat)} features, {len(p_placed)} placed features "
          f"against {len(v_biome)} vanilla biomes.")
    for e in errors:
        print("  ERROR", e)
    print("OK" if not errors else f"{len(errors)} problem(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    sys.exit(main(Path(sys.argv[1]), Path(sys.argv[2])))
