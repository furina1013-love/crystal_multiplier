#!/usr/bin/env python3
"""Pure-math unit tests for MultiplierMath / ProcessingMath (no Minecraft dependencies).

The two calculation classes are deliberately plain Java with zero imports: this script compiles
them standalone with javac (so it also guards "these files must stay dependency free") and runs a
tiny harness that asserts the formulas the block entities rely on. Both the 1.20.1 tree and the
1.21.1 tree are checked, and the two copies of each file must stay identical.

usage: python3 tools/test_math.py [--java <JDK bin dir>]
"""
import argparse
import filecmp
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TREES = {
    "1.20.1": ROOT / "src/main/java",
    "1.21.1": ROOT / "versions/1.21.1/src/main/java",
}
FILES = [
    "cn/furina/crystalmultiplier/machine/multiplier/MultiplierMath.java",
    "cn/furina/crystalmultiplier/machine/processor/ProcessingMath.java",
]

HARNESS = r'''
import cn.furina.crystalmultiplier.machine.multiplier.MultiplierMath;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMath;

public class MathTest {
    static int failures = 0;

    static void eq(String name, double got, double want, double eps) {
        if (Math.abs(got - want) > eps) {
            System.out.println("FAIL " + name + " got=" + got + " want=" + want);
            failures++;
        } else {
            System.out.println("ok   " + name);
        }
    }

    static void eq(String name, long got, long want) {
        eq(name, (double) got, (double) want, 0.0);
    }

    public static void main(String[] args) {
        // ---- MultiplierMath：升级卡系数 ----
        eq("speedFactor 0 cards", MultiplierMath.speedFactor(0, 10, 8), 1.0, 1e-9);
        eq("speedFactor 8 cards (x10)", MultiplierMath.speedFactor(8, 10, 8), 10.0, 1e-9);
        eq("speedFactor 4 cards (sqrt 10)", MultiplierMath.speedFactor(4, 10, 8), Math.sqrt(10), 1e-9);
        eq("energyFactor 0 cards", MultiplierMath.energyFactor(0, 10, 8), 1.0, 1e-12);
        eq("energyFactor 8 cards (1/10)", MultiplierMath.energyFactor(8, 10, 8), 0.1, 1e-12);

        // ---- MultiplierMath：并行线数 ----
        // 512 颗 / 16 = 32 条，×10 倍速度卡 = 320，被 maxParallel=64 封顶
        eq("parallelLanes cap", MultiplierMath.parallelLanes(true, 512, 16, 10.0, 64), 64);
        eq("parallelLanes base", MultiplierMath.parallelLanes(true, 16, 16, 1.0, 64), 1);
        eq("parallelLanes remainder ignored", MultiplierMath.parallelLanes(true, 31, 16, 1.0, 64), 1);
        eq("parallelLanes below one lane", MultiplierMath.parallelLanes(true, 15, 16, 1.0, 64), 0);
        eq("parallelLanes seed invalid", MultiplierMath.parallelLanes(false, 64, 16, 1.0, 64), 0);

        // ---- MultiplierMath：批次 / 耗时 / 耗能 ----
        eq("itemsPerBatch", MultiplierMath.itemsPerBatch(2, 3), 6);
        eq("batchTicks global speed", MultiplierMath.batchTicks(200, 1.0, 4.0), 50);
        eq("batchTicks tier speed", MultiplierMath.batchTicks(200, 8.0, 4.0), 6);
        eq("batchTicks floor 1", MultiplierMath.batchTicks(1, 64.0, 64.0), 1);
        // 20 FE/t × 2 并行 × 1 档速 × 4 基础速度 × 0.5 基础能耗 × 1.0 = 80
        eq("energyPerTick base", MultiplierMath.energyPerTick(20, 2, 1.0, 4.0, 0.5, 1.0), 80);
        eq("energyPerTick energy cards", MultiplierMath.energyPerTick(20, 2, 1.0, 4.0, 0.5, 0.1), 8);
        eq("energyPerTick min 1", MultiplierMath.energyPerTick(0, 1, 1.0, 1.0, 1.0, 1.0), 1);

        // ---- ProcessingMath：速度卡右移耗时、左移耗能 ----
        eq("proc ticks base", ProcessingMath.ticksRequired(200, 1.0, 0), 200);
        eq("proc ticks 3 speed cards", ProcessingMath.ticksRequired(200, 1.0, 3), 25);
        eq("proc ticks tier 8x", ProcessingMath.ticksRequired(200, 8.0, 0), 25);
        eq("proc ticks floor 1", ProcessingMath.ticksRequired(1, 8.0, 8), 1);
        eq("proc energy base", ProcessingMath.energyPerTick(10, 0), 10);
        eq("proc energy 3 cards", ProcessingMath.energyPerTick(10, 3), 80);
        eq("proc energy clamped", ProcessingMath.energyPerTick(Integer.MAX_VALUE, 8), Integer.MAX_VALUE);

        System.out.println(failures == 0 ? "ALL OK" : ("FAILURES " + failures));
        if (failures != 0) {
            System.exit(1);
        }
    }
}
'''


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--java", default="", help="JDK 的 bin 目录；不传则用 PATH 里的 javac / java")
    args = parser.parse_args()
    bindir = Path(args.java) if args.java else None
    javac = str(bindir / "javac") if bindir else (shutil.which("javac") or "javac")
    java = str(bindir / "java") if bindir else (shutil.which("java") or "java")

    # 两版的纯计算类必须逐字节一致（防止只改了一版）
    for rel in FILES:
        a = TREES["1.20.1"] / rel
        b = TREES["1.21.1"] / rel
        if not filecmp.cmp(a, b, shallow=False):
            print("FAIL 两版副本不一致: " + rel)
            return 1

    for version, tree in TREES.items():
        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "src"
            cls = Path(tmp) / "classes"
            cls.mkdir()
            for rel in FILES:
                target = src / rel
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(tree / rel, target)
            harness = src / "MathTest.java"
            harness.write_text(HARNESS, encoding="utf-8")
            compile_cmd = [javac, "-encoding", "UTF-8", "-d", str(cls), str(harness)]
            compile_cmd += [str(src / rel) for rel in FILES]
            done = subprocess.run(compile_cmd, capture_output=True, text=True)
            if done.returncode != 0:
                print("FAIL [" + version + "] javac 失败（纯计算类不能引入 Minecraft 依赖）:")
                print(done.stderr)
                return 1
            run = subprocess.run([java, "-cp", str(cls), "MathTest"], capture_output=True, text=True)
            print("== " + version + " ==")
            print(run.stdout.strip())
            if run.returncode != 0 or "ALL OK" not in run.stdout:
                print(run.stderr)
                print("FAIL [" + version + "] " + "纯计算测试未通过")
                return 1
    print("Math tests PASS (both trees)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
