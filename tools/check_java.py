#!/usr/bin/env python3
"""Type-checks the 1.20.1 sources locally with plain javac, without Gradle.

Gradle cannot build the 1.20.1 tree in this environment (missing cache), so every 1.20.1 mistake used
to cost a full CI round. The mapped Forge jar plus the mods of the local test server are enough for
javac to resolve every symbol, which turns "missing import / typo / wrong signature" into a few
seconds of local checking.

Two details that are easy to get wrong:
  * the classpath is far longer than the kernel accepts as a single argument, so it goes into a
    javac @argfile (passing it directly makes javac silently see no jars at all);
  * org.jetbrains.annotations is not part of the server libraries and has to be added by hand.

Usage:  python3 tools/check_java.py [--verbose]
"""
import argparse
import glob
import os
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FORGE_MAPPED = ("/root/.gradle/caches/forge_gradle/minecraft_user_repo/net/minecraftforge/forge/"
                "1.20.1-47.3.0_mapped_official_1.20.1/"
                "forge-1.20.1-47.3.0_mapped_official_1.20.1.jar")
MOD_DIRS = ["/root/mcserver/mods", "/root/java-mod-dev/_private/libs/1201"]
LIB_DIR = "/root/mcserver/libraries"
ANNOTATIONS = "/root/.gradle/caches/modules-2/files-2.1/org.jetbrains/annotations/24.1.0"
SKIP_MODS = ("crystal_multiplier",)


def classpath():
    entries = [FORGE_MAPPED]
    for jar in sorted(glob.glob(os.path.join(ANNOTATIONS, "**", "*.jar"), recursive=True)):
        entries.append(jar)
    if os.path.isdir(LIB_DIR):
        for jar in sorted(glob.glob(os.path.join(LIB_DIR, "**", "*.jar"), recursive=True)):
            if jar.endswith(("-sources.jar", "-javadoc.jar")):
                continue
            entries.append(jar)
    for folder in MOD_DIRS:
        if not os.path.isdir(folder):
            continue
        for jar in sorted(glob.glob(os.path.join(folder, "*.jar"))):
            if any(skip in os.path.basename(jar) for skip in SKIP_MODS):
                continue
            entries.append(jar)
    return os.pathsep.join(entries)


def has_kubejs():
    """KubeJS 1.20.1 is only fetched by CI; skip that package when the jar is absent."""
    for folder in MOD_DIRS + [LIB_DIR]:
        if not os.path.isdir(folder):
            continue
        for jar in glob.glob(os.path.join(folder, "**", "*.jar"), recursive=True):
            if "kubejs" in os.path.basename(jar).lower() and "2101" not in jar:
                return True
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()

    if not os.path.isfile(FORGE_MAPPED):
        print("mapped Forge jar not found, skipping the local check:")
        print("  " + FORGE_MAPPED)
        return 0

    sources = sorted(glob.glob(os.path.join(ROOT, "src/main/java/**/*.java"), recursive=True))
    skipped = 0
    if not has_kubejs():
        kept = [path for path in sources if "compat/kubejs" not in path]
        skipped = len(sources) - len(kept)
        sources = kept
    if not sources:
        print("no sources found")
        return 1

    out = tempfile.mkdtemp(prefix="cm_javac_")
    argfile = os.path.join(out, "args.txt")
    with open(argfile, "w", encoding="utf-8") as handle:
        handle.write("-nowarn\n-proc:none\n-d\n%s\n-cp\n%s\n" % (out, classpath()))
        for source in sources:
            handle.write(source + "\n")

    result = subprocess.run(["javac", "@" + argfile], capture_output=True, text=True)
    if result.returncode == 0:
        note = "" if skipped == 0 else " (%d KubeJS files skipped: no 1.20.1 KubeJS jar here)" % skipped
        print("  PASS  javac: %d source files compile against the mapped Forge jar%s" % (len(sources), note))
        return 0
    print("  FAIL  javac reported errors:")
    for line in result.stderr.splitlines():
        text = line.strip()
        if "error:" in text or text.startswith("symbol:") or text.startswith("location:"):
            print("   ", text)
    if args.verbose:
        print(result.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
