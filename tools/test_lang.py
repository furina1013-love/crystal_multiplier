#!/usr/bin/env python3
"""Language file test: key parity, version sync and "Chinese is really Chinese".

Checks, for both the 1.20.1 tree and the 1.21.1 tree:

  * en_us.json and zh_cn.json have exactly the same keys (nothing falls back to English);
  * the two trees ship identical en_us / zh_cn files (no fix landing in only one version);
  * no zh_cn value is a copy of the English one;
  * every zh_cn value contains at least one CJK character (pure format strings like "%s" are allowed);
  * reports Latin words that are not on the technical allow-list, so an accidental English sentence
    is easy to spot in review.

usage: python3 tools/test_lang.py
"""
import io
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TREES = [
    os.path.join(ROOT, "src/main/resources/assets/crystal_multiplier/lang"),
    os.path.join(ROOT, "versions/1.21.1/src/main/resources/assets/crystal_multiplier/lang"),
]

CJK = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")
LATIN_WORD = re.compile(r"[A-Za-z][A-Za-z0-9_]{1,}")
# Names that legitimately stay Latin: brand names, units and data pack identifiers.
ALLOWED = {
    "AE", "AE2", "ME", "FE", "JEI", "EMI", "Jade", "Mekanism", "tick",
    "appflux", "redstone_crystal", "dust", "modid", "item", "energy", "ticks",
    "namespace", "type", "json", "id", "output", "time",
}
failures = []


def load(tree, name):
    with io.open(os.path.join(tree, name), encoding="utf-8") as handle:
        return json.load(handle)


def main():
    loaded = []
    for tree in TREES:
        loaded.append((tree, load(tree, "en_us.json"), load(tree, "zh_cn.json")))

    # 1. both trees identical
    first_en = loaded[0][1]
    first_zh = loaded[0][2]
    for tree, en, zh in loaded[1:]:
        if en != first_en:
            failures.append("en_us.json differs between the 1.20.1 and 1.21.1 trees")
        if zh != first_zh:
            failures.append("zh_cn.json differs between the 1.20.1 and 1.21.1 trees")
    print("  PASS  both trees ship the same lang files" if not failures else "  FAIL  language files differ between versions")

    for tree, en, zh in loaded:
        label = "1.20.1" if tree == TREES[0] else "1.21.1"

        # 2. key parity
        missing = sorted(k for k in en if k not in zh)
        extra = sorted(k for k in zh if k not in en)
        if missing or extra:
            failures.append("%s: key mismatch (missing=%s extra=%s)" % (label, missing, extra))
        print(("  PASS  %s key parity (%d keys)" % (label, len(en))) if not (missing or extra)
              else ("  FAIL  %s key mismatch" % label))

        # 3. no English copies / every value has Chinese
        copied = sorted(k for k, v in zh.items() if v == en.get(k))
        if copied:
            failures.append("%s: untranslated values %s" % (label, copied))
        print(("  PASS  %s no untranslated value" % label) if not copied
              else ("  FAIL  %s untranslated values: %s" % (label, copied[:5])))

        no_cjk = []
        for key, value in zh.items():
            stripped = value.replace("%s", "").replace("%d", "").replace("%%", "").strip()
            if stripped and not CJK.search(value):
                no_cjk.append(key)
        if no_cjk:
            failures.append("%s: values without Chinese %s" % (label, no_cjk))
        print(("  PASS  %s every value contains Chinese" % label) if not no_cjk
              else ("  FAIL  %s values without Chinese: %s" % (label, no_cjk[:5])))

        suspicious = []
        for key, value in zh.items():
            for word in LATIN_WORD.findall(value):
                if word in ALLOWED or word.isupper():
                    continue
                suspicious.append((key, word))
        if suspicious:
            print("  WARN  %s latin words to review: %s" % (label, suspicious[:8]))
        else:
            print("  PASS  %s no unexpected latin words" % label)

    if failures:
        print("\nFAILED")
        for failure in failures:
            print("  -", failure)
        sys.exit(1)
    print("\nOK: language files are complete and Chinese only")


if __name__ == "__main__":
    main()
