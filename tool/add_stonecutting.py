#!/usr/bin/env python3
"""Writes a stonecutter recipe for every chisel block, with its whole chisel group as input."""
import json, re
from collections import defaultdict
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "common/src/main/resources"
REGISTER = RES.parent / "java/com/periut/chisel/block/GeneratedRegister.java"
# Groups whose vanilla block is not named after the group.
BASE = {"nether_brick": "nether_bricks"}

groups = defaultdict(list)
for group, name in re.findall(r'Reg\("([^"]+)", "([^"]+)"\)', REGISTER.read_text()):
    groups[group].append(name)


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


for group, names in groups.items():
    base = "minecraft:" + BASE.get(group, group)
    write(RES / f"data/chisel/tags/item/chiseling/{group}.json", {"values": [base] + [f"chisel:{n}" for n in names]})
    for name in names:
        write(RES / f"data/chisel/recipe/stonecutting/{name}.json", {
            "type": "minecraft:stonecutting",
            "ingredient": f"#chisel:chiseling/{group}",
            "result": {"id": f"chisel:{name}"},
        })
print(len(groups), "groups,", sum(map(len, groups.values())), "recipes")
