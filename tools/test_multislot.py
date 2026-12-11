#!/usr/bin/env python3
"""Places a processing machine on a real server, feeds it through a hopper and checks the slots.

The point of the test is the behaviour that broke twice in game: the machine must expose one input
slot per tier column (3/5/7/9) and must spread an incoming stack evenly over them. It also checks
that placing the block does not throw, which is what left the tile broken before.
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
    def __init__(self, host, port, password):
        self.sock = socket.create_connection((host, port), timeout=10)
        self.sock.sendall(self._packet(1, 3, password))
        self._read()

    @staticmethod
    def _packet(rid, kind, body):
        payload = struct.pack("<ii", rid, kind) + body.encode() + b"\x00\x00"
        return struct.pack("<i", len(payload)) + payload

    def _read(self):
        raw = self.sock.recv(4)
        if len(raw) < 4:
            return ""
        length = struct.unpack("<i", raw)[0]
        data = b""
        while len(data) < length:
            chunk = self.sock.recv(length - len(data))
            if not chunk:
                break
            data += chunk
        return data[8:].decode("utf-8", "replace")

    def cmd(self, command):
        self.sock.sendall(self._packet(2, 2, command))
        time.sleep(0.35)
        return self._read()

    def close(self):
        self.sock.close()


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
    for match in re.finditer(r'\{Slot:(\d+)b,\s*id:"([^"]+)",\s*Count:(\d+)b\}', nbt_text):
        slots.append((int(match.group(1)), match.group(2), int(match.group(3))))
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

        process, log = start_server(args.server, args.java_home, log_path)
        text = wait_for(process, log_path, "Done (")
        if "Done (" not in text:
            raise SystemExit("server did not start, see " + log_path)

        rcon = Rcon("127.0.0.1", 25575, "crystal123")
        base = (100, 100, 100)
        try:
            rcon.cmd("forceload add %d %d %d %d" % (base[0] - 8, base[2] - 8, base[0] + 8, base[2] + 8))
            rcon.cmd("setblock %d %d %d minecraft:air" % base)
            rcon.cmd("setblock %d %d %d minecraft:air" % (base[0], base[1] + 1, base[2]))
            placed = rcon.cmd("setblock %d %d %d crystal_multiplier:processing_machine" % base)
            print("place:", placed.strip()[:80])

            # hopper above, loaded with 20 gold ingots: they trickle in one at a time
            rcon.cmd("setblock %d %d %d minecraft:hopper[facing=down]" % (base[0], base[1] + 1, base[2]))
            rcon.cmd('data merge block %d %d %d {Items:[{Slot:0b,id:"minecraft:gold_ingot",Count:20b}]}'
                     % (base[0], base[1] + 1, base[2]))
            time.sleep(14)

            data = rcon.cmd("data get block %d %d %d" % base)
            slots = parse_slots(data)
            print("slots:", slots)

            counts = [count for _, item, count in slots if item == "minecraft:gold_ingot"]
            if not counts:
                raise SystemExit("FAIL: nothing reached the machine; raw=" + data[:400])
            if len(counts) < 3:
                raise SystemExit("FAIL: only %d input slot(s) used, expected 3" % len(counts))
            spread = max(counts) - min(counts)
            if spread > 2:
                raise SystemExit("FAIL: items are not spread evenly: " + str(counts))
            print("PASS multislot: %d input slots, counts=%s" % (len(counts), counts))
        finally:
            rcon.cmd("forceload remove all")
            rcon.cmd("stop")
            rcon.close()

        deadline = time.time() + 90
        while time.time() < deadline and process.poll() is None:
            time.sleep(2)

        with open(log_path, encoding="utf-8", errors="replace") as handle:
            text = handle.read()
        for marker in ("Exception", "Failed to create block entity", "Ticking block entity"):
            if marker in text:
                raise SystemExit("FAIL: server log contains %r" % marker)
        print("PASS no exceptions in the server log")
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


if __name__ == "__main__":
    main()
