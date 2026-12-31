#!/usr/bin/env python3
"""Architecture guard: keep ARCHITECTURE.md and the package layout in sync.

Checks:
  * every package that holds Java sources is in the allowed module list (a new top-level
    module must be added here and to ARCHITECTURE.md on purpose);
  * every Java file in either tree is listed in ARCHITECTURE.md (by file name);
  * every `Xxx.java` mentioned in ARCHITECTURE.md really exists in at least one tree
    (catches stale entries after moves / deletions);
  * the set of files that differ between the 1.20.1 and 1.21.1 trees is exactly the
    documented, allowed difference list.

usage: python3 tools/test_arch.py
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TREES = {
    "1.20.1": os.path.join(ROOT, "src/main/java/cn/furina/crystalmultiplier"),
    "1.21.1": os.path.join(ROOT, "versions/1.21.1/src/main/java/cn/furina/crystalmultiplier"),
}
DOC = os.path.join(ROOT, "ARCHITECTURE.md")

# 允许存在的包（= 模块）。新增模块要同时改这里和 ARCHITECTURE.md。
ALLOWED_PACKAGES = {
    "", "registry", "config", "machine.common", "machine.multiplier", "machine.processor",
    "machine.crafter", "recipe", "recipe.auto", "debug", "mixin",
    "client.event", "client.screen", "client.gui", "client.tooltip",
    "compat.ae2", "compat.emi", "compat.jade", "compat.jei", "compat.kubejs",
}

# 两版源码树允许的差异（其余文件两边必须一一对应）。
ALLOWED_ONLY_1201 = {
    "client/tooltip/CrystalMultiplierUpgradeTips.java",
    "compat/jade/CrystalMultiplierJadeProvider.java",
    "debug/ProcessingDebugCommand.java",
    "mixin/FriendlyByteBufMixin.java",
    "mixin/ItemStackMixin.java",
}
ALLOWED_ONLY_1211 = {
    "compat/jade/CrystalMultiplierBlockComponentProvider.java",
}

failures = []


def java_files(tree):
    found = set()
    for base, _, names in os.walk(tree):
        for name in names:
            if name.endswith(".java"):
                found.add(os.path.relpath(os.path.join(base, name), tree).replace(os.sep, "/"))
    return found


def main():
    with open(DOC, encoding="utf-8") as handle:
        doc = handle.read()
    files = {version: java_files(tree) for version, tree in TREES.items()}

    for version, items in files.items():
        for rel in sorted(items):
            pkg = os.path.dirname(rel).replace("/", ".")
            if pkg not in ALLOWED_PACKAGES:
                failures.append("未登记的包 [%s]: %s" % (version, pkg))
            if os.path.basename(rel) not in doc:
                failures.append("ARCHITECTURE.md 没收录 [%s]: %s" % (version, rel))

    mentioned = set(re.findall(r"[A-Za-z_][A-Za-z0-9_]*\.java", doc))
    existing = {os.path.basename(rel) for items in files.values() for rel in items}
    for name in sorted(mentioned - existing):
        failures.append("ARCHITECTURE.md 提到的文件不存在: " + name)

    only_1201 = files["1.20.1"] - files["1.21.1"]
    only_1211 = files["1.21.1"] - files["1.20.1"]
    for rel in sorted(only_1201 - ALLOWED_ONLY_1201):
        failures.append("1.20.1 独有但不在差异白名单: " + rel)
    for rel in sorted(ALLOWED_ONLY_1201 - only_1201):
        failures.append("差异白名单里的 1.20.1 独有文件实际不存在: " + rel)
    for rel in sorted(only_1211 - ALLOWED_ONLY_1211):
        failures.append("1.21.1 独有但不在差异白名单: " + rel)
    for rel in sorted(ALLOWED_ONLY_1211 - only_1211):
        failures.append("差异白名单里的 1.21.1 独有文件实际不存在: " + rel)

    if failures:
        for line in failures:
            print("FAIL " + line)
        print("ARCH FAILURES: %d" % len(failures))
        return 1
    print("ARCH OK (1.20.1 %d files, 1.21.1 %d files, %d mentioned classes)"
          % (len(files["1.20.1"]), len(files["1.21.1"]), len(mentioned)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
