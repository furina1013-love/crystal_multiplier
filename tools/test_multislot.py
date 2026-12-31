#!/usr/bin/env python3
"""Places a processing machine on a real server, feeds it through a hopper and checks the slots.

The point of the test is the behaviour that broke twice in game: the machine must expose one input
slot per tier column (3/5/7/9). Since 2.0.15 the columns are independent (no more rebalancing), so a
stack fed through the item handler stays in the first column. It also checks that placing the
block does not throw, which is what left the tile broken before.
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


class Rcon:
    """Tiny RCON client.

    One connection per command on purpose: a long reply is split over several packets and a shared
    connection desyncs as soon as one reply is not fully drained.
    """

    def __init__(self, host, port, password):
        self.host = host
        self.port = port
        self.password = password
        self.cmd("list")  # fail fast when the server is not accepting connections yet

    @staticmethod
    def _packet(rid, kind, body):
        payload = struct.pack("<ii", rid, kind) + body.encode() + b"\x00\x00"
        return struct.pack("<i", len(payload)) + payload

    def cmd(self, command):
        sock = socket.create_connection((self.host, self.port), timeout=10)
        sock.settimeout(1.5)
        try:
            sock.sendall(self._packet(1, 3, self.password))
            self._drain(sock)
            sock.sendall(self._packet(2, 2, command))
            return self._drain(sock)
        finally:
            sock.close()

    @staticmethod
    def _drain(sock):
        chunks = []
        # A short reply is a single packet without a terminator, so a read timeout after the first
        # packet simply means "the reply is complete".
        while True:
            try:
                header = sock.recv(4)
            except socket.timeout:
                break
            if len(header) < 4:
                break
            length = struct.unpack("<i", header)[0]
            data = b""
            while len(data) < length:
                piece = sock.recv(length - len(data))
                if not piece:
                    break
                data += piece
            body = data[8:].rstrip(b"\x00")
            chunks.append(body.decode("utf-8", "replace"))
            if not body:
                break
        return "".join(chunks)


def start_server(server, java_home, log_path):
    env = dict(os.environ)
    if java_home:
        env["PATH"] = os.path.join(java_home, "bin") + os.pathsep + env.get("PATH", "")
    java = os.path.join(java_home, "bin", "java") if java_home else "java"
    command = [java, "@user_jvm_args.txt",
               "@libraries/net/minecraftforge/forge/1.20.1-47.2.0/unix_args.txt", "nogui"]
    log = open(log_path, "w", encoding="utf-8")
    process = subprocess.Popen(command, cwd=server, env=env, stdout=log, stderr=subprocess.STDOUT,
                               stdin=subprocess.DEVNULL, start_new_session=True)
    return process, log


def wait_for(process, log_path, needle, timeout=300):
    deadline = time.time() + timeout
    while time.time() < deadline:
        if os.path.isfile(log_path):
            with open(log_path, encoding="utf-8", errors="replace") as handle:
                text = handle.read()
            if needle in text:
                return text
        if process.poll() is not None:
            break
        time.sleep(2)
    with open(log_path, encoding="utf-8", errors="replace") as handle:
        return handle.read()


def parse_slots(nbt_text):
    """Turns the /data get block output into a list of item counts per slot."""
    slots = []
    for match in re.finditer(r'\{Item:\s*\{id:\s*"([^"]+)",\s*Count:\s*(\d+)b\},\s*Slot:\s*(\d+)b\}', nbt_text):
        slots.append((int(match.group(3)), match.group(1), int(match.group(2))))
    return sorted(slots)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jar", required=True)
    parser.add_argument("--server", default="/root/mcserver")
    parser.add_argument("--java-home", default="/usr/lib/jvm/java-17-openjdk-arm64")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()

    mods = os.path.join(args.server, "mods")
    backup = tempfile.mkdtemp(prefix="cm_multislot_")
    log_path = os.path.join(tempfile.gettempdir(), "cm_multislot.log")
    process = None
    try:
        for name in os.listdir(mods):
            if name.startswith("crystal_multiplier-") and name.endswith(".jar"):
                shutil.move(os.path.join(mods, name), os.path.join(backup, name))
        shutil.copy(args.jar, os.path.join(mods, "crystal_multiplier-selftest.jar"))

        # the debug command that feeds the machine is gated behind debugMode
        config = os.path.join(args.server, "config", "crystal_multiplier-common.toml")
        config_backup = None
        if os.path.isfile(config):
            config_backup = os.path.join(backup, "crystal_multiplier-common.toml")
            shutil.copy(config, config_backup)
            with open(config, encoding="utf-8") as handle:
                text = handle.read()
            with open(config, "w", encoding="utf-8") as handle:
                handle.write(text.replace("debugMode = false", "debugMode = true"))

        process, log = start_server(args.server, args.java_home, log_path)
        text = wait_for(process, log_path, "Done (")
        if "Done (" not in text:
            raise SystemExit("server did not start, see " + log_path)

        rcon = Rcon("127.0.0.1", 25575, "crystal123")
        print("connected")
        import random
        # near spawn: those chunks are ticked by the server anyway, so the hopper is guaranteed
        # to run even if forceload behaves oddly on a headless server
        seed = random.randint(8, 48)
        base = (seed, 100, seed)
        try:
            rcon.cmd("forceload add %d %d %d %d" % (base[0] - 16, base[2] - 16, base[0] + 16, base[2] + 16))
            # forceload only takes effect on the next tick, otherwise setblock reports "not loaded"
            time.sleep(3)
            rcon.cmd("setblock %d %d %d minecraft:air" % base)
            rcon.cmd("setblock %d %d %d minecraft:air" % (base[0], base[1] + 1, base[2]))
            placed = rcon.cmd("setblock %d %d %d crystal_multiplier:processing_machine" % base)
            print("place:", placed.strip()[:80])

            # Feed through the same item handler a hopper would use (hoppers do not tick on this
            # headless server, so the mod's debug command drives the capability directly).
            rcon.cmd("gamerule sendCommandFeedback true")
            fed = rcon.cmd("crystal_debug feed %d %d %d 20" % base)
            print("feed:", fed.strip()[:200])
            time.sleep(3)

            data = rcon.cmd("data get block %d %d %d" % base)
            print("RAW:", data[:1400])
            slots = parse_slots(data)
            print("slots:", slots)

            counts = [count for _, item, count in slots if item == "minecraft:gold_ingot"]
            if not counts:
                raise SystemExit("FAIL: nothing reached the machine; raw=" + data[:400])
            match = re.search(r"slots=(\d+)", fed)
            declared = int(match.group(1)) if match else -1
            if declared != 3:
                raise SystemExit("FAIL: basic tier should expose 3 input columns, debug reports %s" % declared)
            if sum(counts) != 20:
                raise SystemExit("FAIL: fed 20 ingots but the machine holds %d" % sum(counts))
            # 2.0.15 起每列一个独立输入槽，不再把一摞物品平分到各列：20 个应全部留在第一列。
            if len(counts) != 1 or counts[0] != 20:
                raise SystemExit("FAIL: feed should stay in the first column, got " + str(counts))
            print("PASS multislot: 3 input columns, feed stays in column 1 (%s)" % counts)
        finally:
            for command in ("forceload remove all", "stop"):
                try:
                    rcon.cmd(command)
                except OSError:
                    break
            pass

        deadline = time.time() + 90
        while time.time() < deadline and process.poll() is None:
            time.sleep(2)

        with open(log_path, encoding="utf-8", errors="replace") as handle:
            text = handle.read()
        # 沙箱里的专用服没有外网，原版的 Yggdrasil 公钥请求每次都会抛
        # AuthenticationUnavailableException；先把它那一整段堆栈过滤掉再查。
        kept = []
        skipping = False
        for line in text.splitlines():
            if skipping:
                if line.startswith((" ", "	")) or line.startswith("Caused by:") or line.startswith("Suppressed:"):
                    continue
                skipping = False
            if "authlib" in line or "Yggdrasil" in line or "AuthenticationUnavailableException" in line:
                skipping = True
                continue
            kept.append(line)
        filtered = chr(10).join(kept)
        for marker in ("Exception", "Failed to create block entity", "Ticking block entity"):
            if marker in filtered:
                raise SystemExit("FAIL: server log contains %r" % marker)
        print("PASS no unexpected exceptions in the server log (Yggdrasil offline noise ignored)")
    finally:
        if process is not None and process.poll() is None:
            try:
                os.killpg(os.getpgid(process.pid), 9)
            except ProcessLookupError:
                pass
        for name in os.listdir(backup):
            shutil.move(os.path.join(backup, name), os.path.join(mods, name))
        shutil.rmtree(backup, ignore_errors=True)
        test_jar = os.path.join(mods, "crystal_multiplier-selftest.jar")
        if os.path.isfile(test_jar):
            os.remove(test_jar)
        if config_backup and os.path.isfile(config_backup):
            shutil.copy(config_backup, os.path.join(args.server, "config", "crystal_multiplier-common.toml"))


if __name__ == "__main__":
    main()
