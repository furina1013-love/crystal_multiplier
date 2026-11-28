#!/usr/bin/env python3
"""Integration test for the dynamic recipe mirroring.

It drops a small data pack with labelled recipes into a real dedicated server, boots it, and checks
the "mirrored N external crystal recipe(s)" log line the mod prints at reload time.

Cases (all of them are read from data/testpack/recipes/crystal_catalyzer/ unless noted):

  good_a          output minecraft:emerald        -> must be mirrored
  good_b          output minecraft:lapis_lazuli   -> must be mirrored (different namespace, same type path)
  dust/good_dust  output minecraft:gunpowder      -> must be mirrored (powder recipes are kept by default)
  bad_unknown     output testpack:does_not_exist  -> must be skipped (item does not exist)
  bad_no_output   no "output" key                 -> must be skipped
  bad_type        type othermod:not_catalyzer     -> must be skipped (type does not match)
  ../not_catalyzer/ignored  (outside the folder)  -> must never be seen

usage:
  python3 tools/test_recipes.py --jar build/libs/crystal_multiplier-1.10.2-mc1.20.1.jar
  python3 tools/test_recipes.py --server /root/mcserver --jar /path/to.jar
"""
import argparse
import json
import os
import re
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATAPACK_NAME = "cm_selftest"
LOG_PATTERN = re.compile(r"mirrored (\d+) external crystal recipe\(s\) from \[(.*?)\]: \[(.*?)\]")

SHOULD_MIRROR = {
    "minecraft:emerald",
    "minecraft:lapis_lazuli",
    "minecraft:gunpowder",
}
SHOULD_NOT_MIRROR = {
    "testpack:does_not_exist",
    "minecraft:diamond_block",
    "minecraft:coal",
}


def recipe(body):
    return json.dumps(body, indent=2)


def build_datapack(pack_root):
    base = os.path.join(pack_root, "data", "testpack", "recipes", "crystal_catalyzer")
    dust = os.path.join(base, "dust")
    other = os.path.join(pack_root, "data", "testpack", "recipes", "not_catalyzer")
    for folder in (base, dust, other):
        os.makedirs(folder, exist_ok=True)

    os.makedirs(pack_root, exist_ok=True)
    with open(os.path.join(pack_root, "pack.mcmeta"), "w", encoding="utf-8") as handle:
        json.dump({"pack": {"pack_format": 15, "description": "crystal_multiplier recipe test"}}, handle, indent=2)

    files = {
        os.path.join(base, "good_a.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "catalyst": {"item": "minecraft:quartz_block"},
            "output": {"id": "minecraft:emerald", "count": 2},
            "energyPerCycle": 40000,
        }),
        os.path.join(base, "good_b.json"): recipe({
            "type": "testpack:crystal_catalyzer",
            "output": {"id": "minecraft:lapis_lazuli", "count": 5},
            "energyPerCycle": 20000,
            "time": 40,
        }),
        os.path.join(dust, "good_dust.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "output": {"id": "minecraft:gunpowder", "count": 1},
            "energyPerCycle": 8000,
        }),
        os.path.join(base, "bad_unknown.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "output": {"id": "testpack:does_not_exist", "count": 1},
            "energyPerCycle": 10000,
        }),
        os.path.join(base, "bad_no_output.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "energyPerCycle": 10000,
        }),
        os.path.join(base, "bad_type.json"): recipe({
            "type": "othermod:not_catalyzer",
            "output": {"id": "minecraft:diamond_block", "count": 1},
            "energyPerCycle": 10000,
        }),
        os.path.join(other, "ignored.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "output": {"id": "minecraft:coal", "count": 1},
            "energyPerCycle": 10000,
        }),
    }
    for path, text in files.items():
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(text)
    return sorted(os.path.relpath(p, pack_root) for p in files)


def read_server_properties(server):
    props = {}
    path = os.path.join(server, "server.properties")
    if not os.path.isfile(path):
        return props
    with open(path, "r", encoding="utf-8", errors="replace") as handle:
        for line in handle:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip()
    return props


def rcon_send(server, command):
    props = read_server_properties(server)
    if props.get("enable-rcon", "false").lower() != "true":
        return None
    password = props.get("rcon.password", "")
    port = int(props.get("rcon.port", "25575"))
    try:
        sock = socket.create_connection(("127.0.0.1", port), timeout=5)
    except OSError:
        return None

    def packet(request_id, kind, body):
        payload = struct.pack("<ii", request_id, kind) + body.encode("utf-8") + b"\x00\x00"
        return struct.pack("<i", len(payload)) + payload

    try:
        sock.sendall(packet(1, 3, password))
        sock.recv(4096)
        sock.sendall(packet(2, 2, command))
        time.sleep(0.5)
        return True
    except OSError:
        return False
    finally:
        sock.close()


def newest_local_jar():
    folder = os.path.join(ROOT, "build", "libs")
    if not os.path.isdir(folder):
        return None
    jars = [os.path.join(folder, name) for name in os.listdir(folder)
            if name.startswith("crystal_multiplier-") and name.endswith("-mc1.20.1.jar")]
    if not jars:
        return None
    jars.sort(key=os.path.getmtime)
    return jars[-1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--server", default="/root/mcserver", help="dedicated Forge 1.20.1 server folder")
    parser.add_argument("--jar", default=None, help="mod jar to test (default: newest build/libs jar)")
    parser.add_argument("--java-home", default=os.environ.get("JAVA_HOME"))
    parser.add_argument("--timeout", type=int, default=300, help="seconds to wait for the server")
    args = parser.parse_args()

    jar = args.jar or newest_local_jar()
    if not jar or not os.path.isfile(jar):
        sys.exit("no mod jar found; build one first or pass --jar <path>")
    if not os.path.isfile(os.path.join(args.server, "run.sh")):
        sys.exit("not a server folder (run.sh missing): " + args.server)

    java_home = args.java_home
    env = dict(os.environ)
    if java_home:
        env["JAVA_HOME"] = java_home
        env["PATH"] = os.path.join(java_home, "bin") + os.pathsep + env.get("PATH", "")

    backup = tempfile.mkdtemp(prefix="cm_recipes_backup_")
    mods = os.path.join(args.server, "mods")
    config_file = os.path.join(args.server, "config", "crystal_multiplier-common.toml")
    pack_root = os.path.join(args.server, "world", "datapacks", DATAPACK_NAME)
    log_path = os.path.join(tempfile.gettempdir(), "cm_recipe_test.log")
    process = None
    failures = []

    print("jar       :", jar)
    print("server    :", args.server)

    try:
        # --- isolate the mod jar under test
        for name in sorted(os.listdir(mods)):
            if name.startswith("crystal_multiplier-") and name.endswith(".jar"):
                shutil.move(os.path.join(mods, name), os.path.join(backup, name))
        shutil.copy(jar, os.path.join(mods, "crystal_multiplier-selftest.jar"))

        # --- start from clean defaults so the test does not depend on a user config
        if os.path.isfile(config_file):
            shutil.move(config_file, os.path.join(backup, "crystal_multiplier-common.toml"))

        # --- data pack
        shutil.rmtree(pack_root, ignore_errors=True)
        files = build_datapack(pack_root)
        print("data pack :", len(files), "recipe json(s)")
        for name in files:
            print("            ", name)

        # A previous crash can leave the world locked; only clean it up when no server is running.
        lock = os.path.join(args.server, "world", "session.lock")
        if os.path.isfile(lock):
            running = subprocess.run(["pgrep", "-f", "unix_args.txt"], capture_output=True, text=True)
            if running.returncode != 0:
                os.remove(lock)

        # Launch java directly (run.sh would pick up whatever java is first on PATH, which is not
        # necessarily the JDK this test asks for), in its own process group so cleanup is reliable.
        java_bin = os.path.join(args.java_home, "bin", "java") if args.java_home else "java"
        command = [java_bin, "@user_jvm_args.txt",
                   "@libraries/net/minecraftforge/forge/1.20.1-47.2.0/unix_args.txt", "nogui"]
        with open(log_path, "w", encoding="utf-8") as log:
            process = subprocess.Popen(command, cwd=args.server, env=env, stdout=log,
                                       stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                       start_new_session=True)

        mirrored_line = None
        started = False
        deadline = time.time() + args.timeout
        while time.time() < deadline:
            if os.path.isfile(log_path):
                with open(log_path, "r", encoding="utf-8", errors="replace") as log_file:
                    text = log_file.read()
                if "Done (" in text:
                    started = True
                match = LOG_PATTERN.search(text)
                if match:
                    mirrored_line = text
                if started and mirrored_line is not None:
                    break
                if started and "Exception in thread \"main\"" in text:
                    break
            if process.poll() is not None:
                break
            time.sleep(2)

        if not started:
            failures.append("server did not finish starting")
        if mirrored_line is None:
            failures.append("no 'mirrored N external crystal recipe(s)' line in the log")
            with open(log_path, "r", encoding="utf-8", errors="replace") as log_file:
                tail = log_file.read().splitlines()[-40:]
            print("\n".join(tail))
        else:
            match = LOG_PATTERN.search(mirrored_line)
            count = int(match.group(1))
            ids = [item.strip() for item in match.group(3).split(",") if item.strip()]
            print("mirrored  :", count, ids)

            if count != len(SHOULD_MIRROR):
                failures.append("expected %d mirrored recipe(s), got %d" % (len(SHOULD_MIRROR), count))
            missing = sorted(SHOULD_MIRROR - set(ids))
            unexpected = sorted(set(ids) - SHOULD_MIRROR)
            if missing:
                failures.append("missing recipes: " + ", ".join(missing))
            if unexpected:
                failures.append("unexpected recipes: " + ", ".join(unexpected))
            leaked = sorted(SHOULD_NOT_MIRROR & set(ids))
            if leaked:
                failures.append("recipes that should have been skipped: " + ", ".join(leaked))
    finally:
        if process is not None and process.poll() is None:
            stopped = False
            # RCON may need a moment after "Done"; retry for a bit before falling back to signals.
            for _ in range(15):
                if rcon_send(args.server, "stop"):
                    stopped = True
                    break
                time.sleep(2)
            try:
                process.wait(timeout=90)
            except subprocess.TimeoutExpired:
                stopped = False
            if not stopped or process.poll() is None:
                try:
                    os.killpg(os.getpgid(process.pid), 15)
                except (ProcessLookupError, PermissionError):
                    process.terminate()
                try:
                    process.wait(timeout=30)
                except subprocess.TimeoutExpired:
                    try:
                        os.killpg(os.getpgid(process.pid), 9)
                    except (ProcessLookupError, PermissionError):
                        process.kill()
        # restore mods + config, drop the data pack
        if os.path.isdir(backup):
            for name in sorted(os.listdir(backup)):
                shutil.move(os.path.join(backup, name),
                            os.path.join(mods if name.endswith(".jar") else os.path.dirname(config_file), name))
            shutil.rmtree(backup, ignore_errors=True)
        test_jar = os.path.join(mods, "crystal_multiplier-selftest.jar")
        if os.path.isfile(test_jar):
            os.remove(test_jar)
        shutil.rmtree(pack_root, ignore_errors=True)

    if failures:
        print("\nFAILED")
        for failure in failures:
            print("  -", failure)
        sys.exit(1)
    print("\nOK: mirrored exactly the recipes that should be mirrored")
    print("log:", log_path)


if __name__ == "__main__":
    main()
