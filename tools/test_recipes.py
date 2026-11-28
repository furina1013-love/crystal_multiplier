#!/usr/bin/env python3
"""Integration test for the dynamic recipe mirroring and the recipe blacklist.

Phase 1 drops a data pack with labelled recipes into a real dedicated server and checks the
"mirrored N external crystal recipe(s)" log line:

  good_a          output ae2:logic_processor     -> must be mirrored
  good_b          output ae2:calculation_processor -> must be mirrored (different namespace, same type path)
  dust/good_dust  output ae2:certus_quartz_dust   -> must be mirrored (powder recipes are kept by default)
  bad_unknown     output testpack:does_not_exist  -> must be skipped (item does not exist)
  bad_no_output   no "output" key                 -> must be skipped
  bad_type        type othermod:not_catalyzer     -> must be skipped (type does not match)
  ../not_catalyzer/ignored  (outside the folder)  -> must never be seen

Phase 2 repeats the run with "autoRecipeBlacklist = [ae2:logic_processor]" in the config and expects the
logic processor recipe to disappear: one hit on any blacklist rule is enough to exclude an item.

usage:
  python3 tools/test_recipes.py --jar build/libs/crystal_multiplier-1.10.4-mc1.20.1.jar
  python3 tools/test_recipes.py --server /root/mcserver --jar /path/to.jar --skip-blacklist-phase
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

PHASE1 = {"ae2:logic_processor", "ae2:calculation_processor", "ae2:certus_quartz_dust"}
PHASE2 = {"ae2:calculation_processor", "ae2:certus_quartz_dust"}


def recipe(body):
    return json.dumps(body, indent=2)


def build_datapack(pack_root):
    base = os.path.join(pack_root, "data", "testpack", "recipes", "crystal_catalyzer")
    dust = os.path.join(base, "dust")
    other = os.path.join(pack_root, "data", "testpack", "recipes", "not_catalyzer")
    for folder in (base, dust, other):
        os.makedirs(folder, exist_ok=True)

    with open(os.path.join(pack_root, "pack.mcmeta"), "w", encoding="utf-8") as handle:
        json.dump({"pack": {"pack_format": 15, "description": "crystal_multiplier recipe test"}}, handle, indent=2)

    files = {
        os.path.join(base, "good_a.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "catalyst": {"item": "minecraft:quartz_block"},
            "output": {"id": "ae2:logic_processor", "count": 2},
            "energyPerCycle": 40000,
        }),
        os.path.join(base, "good_b.json"): recipe({
            "type": "testpack:crystal_catalyzer",
            "output": {"id": "ae2:calculation_processor", "count": 5},
            "energyPerCycle": 20000,
            "time": 40,
        }),
        os.path.join(dust, "good_dust.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "output": {"id": "ae2:certus_quartz_dust", "count": 1},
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
            "output": {"id": "ae2:engineering_processor", "count": 1},
            "energyPerCycle": 10000,
        }),
        os.path.join(other, "ignored.json"): recipe({
            "type": "ae2lt:crystal_catalyzer",
            "output": {"id": "ae2:silicon", "count": 1},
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


def run_case(jar, server, java_home, timeout, config_text, expect, log_path):
    """Boots the server once with the given config and returns (mirrored ids, failures)."""
    failures = []
    mods = os.path.join(server, "mods")
    config_file = os.path.join(server, "config", "crystal_multiplier-common.toml")
    pack_root = os.path.join(server, "world", "datapacks", DATAPACK_NAME)
    backup = tempfile.mkdtemp(prefix="cm_recipes_backup_")
    process = None

    env = dict(os.environ)
    if java_home:
        env["JAVA_HOME"] = java_home
        env["PATH"] = os.path.join(java_home, "bin") + os.pathsep + env.get("PATH", "")

    try:
        for name in sorted(os.listdir(mods)):
            if name.startswith("crystal_multiplier-") and name.endswith(".jar"):
                shutil.move(os.path.join(mods, name), os.path.join(backup, name))
        shutil.copy(jar, os.path.join(mods, "crystal_multiplier-selftest.jar"))

        had_original_config = os.path.isfile(config_file)
        if had_original_config:
            shutil.move(config_file, os.path.join(backup, "crystal_multiplier-common.toml"))
        if config_text is not None:
            os.makedirs(os.path.dirname(config_file), exist_ok=True)
            with open(config_file, "w", encoding="utf-8") as handle:
                handle.write(config_text)

        shutil.rmtree(pack_root, ignore_errors=True)
        build_datapack(pack_root)

        lock = os.path.join(server, "world", "session.lock")
        if os.path.isfile(lock):
            running = subprocess.run(["pgrep", "-f", "unix_args.txt"], capture_output=True, text=True)
            if running.returncode != 0:
                os.remove(lock)

        java_bin = os.path.join(java_home, "bin", "java") if java_home else "java"
        command = [java_bin, "@user_jvm_args.txt",
                   "@libraries/net/minecraftforge/forge/1.20.1-47.2.0/unix_args.txt", "nogui"]
        with open(log_path, "w", encoding="utf-8") as log:
            process = subprocess.Popen(command, cwd=server, env=env, stdout=log,
                                       stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                       start_new_session=True)

        mirrored_line = None
        started = False
        deadline = time.time() + timeout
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
        else:
            match = LOG_PATTERN.search(mirrored_line)
            count = int(match.group(1))
            ids = [item.strip() for item in match.group(3).split(",") if item.strip()]
            if count != len(expect):
                failures.append("expected %d mirrored recipe(s), got %d" % (len(expect), count))
            missing = sorted(expect - set(ids))
            unexpected = sorted(set(ids) - expect)
            if missing:
                failures.append("missing recipes: " + ", ".join(missing))
            if unexpected:
                failures.append("unexpected recipes: " + ", ".join(unexpected))
            return ids, failures
        return [], failures
    finally:
        if process is not None and process.poll() is None:
            stopped = False
            for _ in range(15):
                if rcon_send(server, "stop"):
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
        if os.path.isdir(backup):
            for name in sorted(os.listdir(backup)):
                target = mods if name.endswith(".jar") else os.path.dirname(config_file)
                shutil.move(os.path.join(backup, name), os.path.join(target, name))
            shutil.rmtree(backup, ignore_errors=True)
        test_jar = os.path.join(mods, "crystal_multiplier-selftest.jar")
        if os.path.isfile(test_jar):
            os.remove(test_jar)
        shutil.rmtree(pack_root, ignore_errors=True)
        if config_text is not None and not had_original_config and os.path.isfile(config_file):
            # The synthetic config was only for this run and there was nothing to restore.
            os.remove(config_file)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--server", default="/root/mcserver", help="dedicated Forge 1.20.1 server folder")
    parser.add_argument("--jar", default=None, help="mod jar to test (default: newest build/libs jar)")
    parser.add_argument("--java-home", default=os.environ.get("JAVA_HOME"))
    parser.add_argument("--timeout", type=int, default=300, help="seconds to wait per server boot")
    parser.add_argument("--skip-blacklist-phase", action="store_true", help="only run phase 1")
    args = parser.parse_args()

    jar = args.jar or newest_local_jar()
    if not jar or not os.path.isfile(jar):
        sys.exit("no mod jar found; build one first or pass --jar <path>")
    if not os.path.isfile(os.path.join(args.server, "run.sh")):
        sys.exit("not a server folder (run.sh missing): " + args.server)

    print("jar    :", jar)
    print("server :", args.server)

    failures = []
    log1 = os.path.join(tempfile.gettempdir(), "cm_recipe_test.log")
    ids, case_failures = run_case(jar, args.server, args.java_home, args.timeout, None, PHASE1, log1)
    print("phase 1 mirrored:", ids)
    failures.extend(case_failures)

    if not args.skip_blacklist_phase:
        config = "[machine]\n\tautoRecipeBlacklist = [\"ae2:logic_processor\"]\n"
        log2 = os.path.join(tempfile.gettempdir(), "cm_recipe_test_blacklist.log")
        ids2, case_failures = run_case(jar, args.server, args.java_home, args.timeout, config, PHASE2, log2)
        print("phase 2 mirrored:", ids2, "(autoRecipeBlacklist excluded the logic processor)")
        if "ae2:logic_processor" in ids2:
            case_failures.append("autoRecipeBlacklist did not exclude ae2:logic_processor")
        failures.extend(case_failures)

    if failures:
        print("\nFAILED")
        for failure in failures:
            print("  -", failure)
        sys.exit(1)
    print("\nOK: mirroring and blacklist behave as expected")
    print("logs:", log1, "and", os.path.join(tempfile.gettempdir(), "cm_recipe_test_blacklist.log"))


if __name__ == "__main__":
    main()
