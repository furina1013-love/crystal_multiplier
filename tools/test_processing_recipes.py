#!/usr/bin/env python3
"""Tests the processing machine's four built-in recipes and addon inscriber mirroring.

Static checks always run. With --jar <1.20.1 jar> --server <forge server>, a tiny data pack is
installed and the server log is checked for exactly one mirrored addon recipe:
  * printable (middle + press, no bottom) -> mirrored
  * processor assembly (has bottom)       -> skipped
  * wrong mode                           -> skipped
"""
import argparse
import glob
import io
import json
import os
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
EXPECTED = {
    "certus_quartz_crystal.json": "ae2:printed_calculation_processor",
    "certus_quartz_dust.json": "ae2:printed_silicon",
    "diamond.json": "ae2:printed_engineering_processor",
    "gold_ingot.json": "ae2:printed_logic_processor",
}


def static_checks():
    folders = [
        os.path.join(ROOT, "src/main/resources/data/crystal_multiplier/recipes/processing"),
        os.path.join(ROOT, "versions/1.21.1/src/main/resources/data/crystal_multiplier/recipe/processing"),
    ]
    for folder in folders:
        files = sorted(glob.glob(os.path.join(folder, "*.json")))
        assert len(files) == 4, (folder, files)
        for name, result in EXPECTED.items():
            with open(os.path.join(folder, name), encoding="utf-8") as handle:
                data = json.load(handle)
            assert data["type"] == "crystal_multiplier:processing", (folder, name)
            actual = data["result"].get("item") or data["result"].get("id")
            assert actual == result, (folder, name, data["result"])
        print("PASS static recipes:", folder)


def write_pack(server):
    root = os.path.join(server, "world", "datapacks", "cm_processing_test")
    folder = os.path.join(root, "data", "testpack", "recipes", "inscriber")
    shutil.rmtree(root, ignore_errors=True)
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(root, "pack.mcmeta"), "w", encoding="utf-8") as handle:
        json.dump({"pack": {"pack_format": 15, "description": "processing mirror test"}}, handle)
    recipes = {
        "addon_print.json": {
            "type": "ae2:inscriber", "mode": "inscribe",
            "ingredients": {"middle": {"item": "minecraft:emerald"},
                            "top": {"item": "ae2:logic_processor_press"}},
            "result": {"item": "ae2:logic_processor", "count": 1},
        },
        "bad_bottom.json": {
            "type": "ae2:inscriber", "mode": "press",
            "ingredients": {"bottom": {"item": "ae2:printed_silicon"},
                            "middle": {"item": "minecraft:redstone"},
                            "top": {"item": "ae2:logic_processor_press"}},
            "result": {"item": "ae2:calculation_processor", "count": 1},
        },
        "bad_mode.json": {
            "type": "ae2:inscriber", "mode": "press",
            "ingredients": {"middle": {"item": "minecraft:emerald"},
                            "top": {"item": "ae2:logic_processor_press"}},
            "result": {"item": "ae2:engineering_processor", "count": 1},
        },
    }
    for name, data in recipes.items():
        with open(os.path.join(folder, name), "w", encoding="utf-8") as handle:
            json.dump(data, handle, indent=2)
    return root


def rcon(server, command):
    props = {}
    path = os.path.join(server, "server.properties")
    if os.path.isfile(path):
        with open(path, encoding="utf-8", errors="replace") as handle:
            for line in handle:
                if "=" in line and not line.lstrip().startswith("#"):
                    key, value = line.strip().split("=", 1)
                    props[key] = value
    if props.get("enable-rcon", "false").lower() != "true":
        return False
    try:
        sock = socket.create_connection(("127.0.0.1", int(props.get("rcon.port", "25575"))), timeout=5)
    except OSError:
        return False

    def packet(rid, kind, body):
        payload = struct.pack("<ii", rid, kind) + body.encode() + b"\x00\x00"
        return struct.pack("<i", len(payload)) + payload

    try:
        sock.sendall(packet(1, 3, props.get("rcon.password", "")))
        sock.recv(4096)
        sock.sendall(packet(2, 2, command))
        time.sleep(0.5)
        return True
    except OSError:
        return False
    finally:
        sock.close()


def integration_check(jar, server, java_home):
    mods = os.path.join(server, "mods")
    config = os.path.join(server, "config", "crystal_multiplier-common.toml")
    pack = write_pack(server)
    backup = tempfile.mkdtemp(prefix="cm_processing_backup_")
    log_path = os.path.join(tempfile.gettempdir(), "cm_processing_test.log")
    process = None
    try:
        for name in os.listdir(mods):
            if name.startswith("crystal_multiplier-") and name.endswith(".jar"):
                shutil.move(os.path.join(mods, name), os.path.join(backup, name))
        shutil.copy(jar, os.path.join(mods, "crystal_multiplier-selftest.jar"))
        if os.path.isfile(config):
            shutil.move(config, os.path.join(backup, "crystal_multiplier-common.toml"))
        env = dict(os.environ)
        if java_home:
            env["PATH"] = os.path.join(java_home, "bin") + os.pathsep + env.get("PATH", "")
        java = os.path.join(java_home, "bin", "java") if java_home else "java"
        command = [java, "@user_jvm_args.txt",
                   "@libraries/net/minecraftforge/forge/1.20.1-47.2.0/unix_args.txt", "nogui"]
        with open(log_path, "w", encoding="utf-8") as log:
            process = subprocess.Popen(command, cwd=server, env=env, stdout=log,
                                       stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                       start_new_session=True)
        deadline = time.time() + 300
        text = ""
        while time.time() < deadline:
            if os.path.isfile(log_path):
                with open(log_path, encoding="utf-8", errors="replace") as log:
                    text = log.read()
                if "Done (" in text and "template-free inscriber recipe(s)" in text:
                    break
                if "Exception in thread \"main\"" in text:
                    break
            if process.poll() is not None:
                break
            time.sleep(2)
        lines = [line for line in text.splitlines() if "template-free inscriber recipe(s)" in line]
        if len(lines) != 1:
            raise AssertionError("expected one mirror log line, got: " + repr(lines))
        if "mirrored 1" not in lines[0] or "ae2:logic_processor" not in lines[0]:
            raise AssertionError("unexpected mirror result: " + lines[0])
        if "ae2:calculation_processor" in lines[0] or "ae2:engineering_processor" in lines[0]:
            raise AssertionError("ineligible recipe was mirrored: " + lines[0])
        print("PASS integration:", lines[0].split("]: ", 1)[-1])
    finally:
        if process is not None and process.poll() is None:
            for _ in range(15):
                if rcon(server, "stop"):
                    break
                time.sleep(2)
            try:
                process.wait(timeout=90)
            except subprocess.TimeoutExpired:
                try:
                    os.killpg(os.getpgid(process.pid), 9)
                except ProcessLookupError:
                    pass
        for name in os.listdir(backup):
            target = mods if name.endswith(".jar") else os.path.dirname(config)
            shutil.move(os.path.join(backup, name), os.path.join(target, name))
        shutil.rmtree(backup, ignore_errors=True)
        test_jar = os.path.join(mods, "crystal_multiplier-selftest.jar")
        if os.path.isfile(test_jar):
            os.remove(test_jar)
        shutil.rmtree(pack, ignore_errors=True)
        if not os.path.isfile(config) and os.path.isfile(os.path.join(backup, "crystal_multiplier-common.toml")):
            shutil.move(os.path.join(backup, "crystal_multiplier-common.toml"), config)


def check_crafting_recipes():
    """1.21.1 uses the item stack codec (result.id), 1.20.1 the old result.item shape.

    A mismatch makes the recipe fail to parse silently, which in game looks exactly like "the
    machine has no recipe" - the bug fixed in 2.0.2.
    """
    ok = True
    for folder, newer in [(ROOT + '/versions/1.21.1/src/main/resources/data/crystal_multiplier/recipe', True),
                          (ROOT + '/src/main/resources/data/crystal_multiplier/recipes', False)]:
        for path in sorted(glob.glob(folder + '/*.json')):
            with io.open(path, encoding='utf-8') as handle:
                data = json.load(handle)
            if data.get('type') != 'minecraft:crafting_shaped':
                continue
            result = data.get('result') or {}
            key = 'id' if newer else 'item'
            if key not in result:
                print('  FAIL  %s uses the wrong result field for this version' % path)
                ok = False
    print('  PASS  crafting recipe result fields match their version' if ok
          else '  FAIL  result field mismatch')
    return ok


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jar")
    parser.add_argument("--server", default="/root/mcserver")
    parser.add_argument("--java-home", default=os.environ.get("JAVA_HOME"))
    args = parser.parse_args()
    static_checks()
    check_crafting_recipes()
    if args.jar:
        integration_check(args.jar, args.server, args.java_home)
    print("OK")


if __name__ == "__main__":
    main()
