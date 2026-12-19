#!/usr/bin/env python3
"""2.1.0 (assets, both trees): blockstate, models, textures, loot table, crafting recipe, advancement, lang."""
import io
import json
import os
import shutil

ROOT = "/root/java-mod-dev/crystal_multiplier"
TREES = {
    "": {"recipes": "recipes", "loot": "loot_tables", "adv": "advancements"},
    "versions/1.21.1/": {"recipes": "recipe", "loot": "loot_table", "adv": "advancement"},
}

def w(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    io.open(path, "w", encoding="utf-8").write(text)

def copy(src, dst):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    shutil.copyfile(src, dst)

for tree, dirs in TREES.items():
    base = os.path.join(ROOT, tree, "src/main/resources")
    assets = os.path.join(base, "assets/crystal_multiplier")

    # blockstate: same facing/active variants as the processing machine
    blockstate = {
        "variants": {}
    }
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for active, model in ((False, "crystal_multiplier:block/crafting_machine"),
                              (True, "crystal_multiplier:block/crafting_machine_active")):
            blockstate["variants"]["facing=%s,active=%s" % (facing, str(active).lower())] = {"model": model, "y": y}
    w(os.path.join(assets, "blockstates/crafting_machine.json"), json.dumps(blockstate, indent=2) + "\n")

    w(os.path.join(assets, "models/block/crafting_machine.json"), json.dumps({
        "parent": "crystal_multiplier:block/machine_base",
        "textures": {
            "sides": "crystal_multiplier:block/machine/crafting_side",
            "up": "crystal_multiplier:block/machine/crafting_top",
            "down": "crystal_multiplier:block/machine/crafting_top",
            "front": "crystal_multiplier:block/machine/crafting_front",
        }
    }, indent=2) + "\n")
    w(os.path.join(assets, "models/block/crafting_machine_active.json"), json.dumps({
        "parent": "crystal_multiplier:block/crafting_machine",
        "textures": {"front": "crystal_multiplier:block/machine/crafting_front_active"}
    }, indent=2) + "\n")
    w(os.path.join(assets, "models/item/crafting_machine.json"), json.dumps({
        "parent": "crystal_multiplier:block/crafting_machine"
    }, indent=2) + "\n")

    # textures: start from the processing machine's, a distinct name so they can be repainted later
    tex = os.path.join(assets, "textures/block/machine")
    for name in ("front", "front_active", "side", "top"):
        copy(os.path.join(tex, "processing_%s.png" % name), os.path.join(tex, "crafting_%s.png" % name))

    # loot table
    loot = {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "bonus_rolls": 0,
            "entries": [{"type": "minecraft:item", "name": "crystal_multiplier:crafting_machine"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]
        }]
    }
    w(os.path.join(base, "data/crystal_multiplier", dirs["loot"], "blocks/crafting_machine.json"),
      json.dumps(loot, indent=2) + "\n")

    # the machine's own crafting recipe (vanilla items only, so it works without AE2)
    result = {"item": "crystal_multiplier:crafting_machine"} if not tree else {
        "id": "crystal_multiplier:crafting_machine", "count": 1}
    recipe = {
        "type": "minecraft:crafting_shaped",
        "pattern": [" I ", "ICI", " R "],
        "key": {
            "I": {"item": "minecraft:iron_ingot"},
            "C": {"item": "minecraft:crafting_table"},
            "R": {"item": "minecraft:redstone"}
        },
        "result": result
    }
    w(os.path.join(base, "data/crystal_multiplier", dirs["recipes"], "crafting_machine.json"),
      json.dumps(recipe, indent=2) + "\n")

    adv = {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_item": {
                "trigger": "minecraft:inventory_changed",
                "conditions": {"items": [{"items": ["minecraft:crafting_table"]}]}
            }
        },
        "requirements": [["has_item"]],
        "rewards": {"recipes": ["crystal_multiplier:crafting_machine"]}
    }
    w(os.path.join(base, "data/crystal_multiplier", dirs["adv"], "recipes/crafting_machine.json"),
      json.dumps(adv, indent=2) + "\n")

    # lang keys
    for lang, entries in (
        ("zh_cn", {
            "block.crystal_multiplier.crafting_machine": "合成机",
            "crystal_multiplier.gui.crafting_lock.locked": "锁",
            "crystal_multiplier.gui.crafting_lock.unlocked": "解",
            "crystal_multiplier.gui.crafting_lock.tooltip.locked": "配方锁定：开（只合成锁定时的配方）",
            "crystal_multiplier.gui.crafting_lock.tooltip.unlocked": "配方锁定：关（跟随合成格当前配方）",
            "crystal_multiplier.gui.crafting_limit.tooltip": "合成格数量上限：%s（点击循环 1/4/16/64）",
        }),
        ("en_us", {
            "block.crystal_multiplier.crafting_machine": "Crafting Machine",
            "crystal_multiplier.gui.crafting_lock.locked": "L",
            "crystal_multiplier.gui.crafting_lock.unlocked": "U",
            "crystal_multiplier.gui.crafting_lock.tooltip.locked": "Recipe lock: ON (only the locked recipe is crafted)",
            "crystal_multiplier.gui.crafting_lock.tooltip.unlocked": "Recipe lock: OFF (follows the grid)",
            "crystal_multiplier.gui.crafting_limit.tooltip": "Grid slot limit: %s (click to cycle 1/4/16/64)",
        }),
    ):
        path = os.path.join(assets, "lang/%s.json" % lang)
        data = json.loads(io.open(path, encoding="utf-8").read())
        data.update(entries)
        io.open(path, "w", encoding="utf-8").write(json.dumps(data, ensure_ascii=False, indent=2) + "\n")

print("assets written")
