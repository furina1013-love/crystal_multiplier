#!/usr/bin/env python3
"""Offline test for the five side faces of the machine.

The assignment itself lives in a Minecraft free class
(src/main/java/cn/furina/crystalmultiplier/client/SideFaceAssignment.java), so this script can
compile *the shipped file* with plain javac and check the properties the picker relies on:

  * five faces are always filled;
  * with five or more candidate textures every face is different;
  * with fewer candidates the list wraps around (a texture is reused);
  * the same seed always produces the same faces;
  * every returned index is inside the candidate range.

usage: python3 tools/test_faces.py [--java <path to javac dir>]
"""
import argparse
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCES = [
    os.path.join(ROOT, "src/main/java/cn/furina/crystalmultiplier/client/SideFaceAssignment.java"),
    os.path.join(ROOT, "versions/1.21.1/src/main/java/cn/furina/crystalmultiplier/client/SideFaceAssignment.java"),
]

TEST_MAIN = r"""
import cn.furina.crystalmultiplier.client.SideFaceAssignment;

public final class FaceAssignmentTest {
    private static int failures = 0;

    private static void check(String name, boolean condition, String detail) {
        if (condition) {
            System.out.println("  PASS  " + name);
        } else {
            failures++;
            System.out.println("  FAIL  " + name + "  (" + detail + ")");
        }
    }

    private static boolean allInRange(int[] faces, int n) {
        for (int face : faces) {
            if (face < 0 || face >= n) {
                return false;
            }
        }
        return true;
    }

    private static int distinct(int[] faces) {
        java.util.Set<Integer> set = new java.util.HashSet<>();
        for (int face : faces) {
            set.add(face);
        }
        return set.size();
    }

    public static void main(String[] args) {
        System.out.println("SideFaceAssignment");

        int[] many = SideFaceAssignment.faceOrder(12, 42L);
        check("12 candidates -> 5 faces", many.length == 5, "length=" + many.length);
        check("12 candidates -> all different", distinct(many) == 5, "distinct=" + distinct(many));
        check("12 candidates -> in range", allInRange(many, 12), java.util.Arrays.toString(many));

        int[] five = SideFaceAssignment.faceOrder(5, 7L);
        check("5 candidates -> permutation of 0..4", distinct(five) == 5, java.util.Arrays.toString(five));

        int[] three = SideFaceAssignment.faceOrder(3, 1L);
        check("3 candidates -> still 5 faces", three.length == 5, "length=" + three.length);
        check("3 candidates -> repeats allowed but only 3 used", distinct(three) == 3, java.util.Arrays.toString(three));
        check("3 candidates -> in range", allInRange(three, 3), java.util.Arrays.toString(three));

        int[] one = SideFaceAssignment.faceOrder(1, 99L);
        check("1 candidate -> every face uses it", distinct(one) == 1 && allInRange(one, 1), java.util.Arrays.toString(one));

        int[] none = SideFaceAssignment.faceOrder(0, 0L);
        check("0 candidates -> empty assignment", none.length == 0, "length=" + none.length);

        int[] again = SideFaceAssignment.faceOrder(12, 42L);
        check("same seed -> same faces", java.util.Arrays.equals(many, again), java.util.Arrays.toString(again));

        int[] other = SideFaceAssignment.faceOrder(12, 43L);
        check("different seed -> different order", !java.util.Arrays.equals(many, other), java.util.Arrays.toString(other));

        boolean inRange = true;
        for (int n = 1; n <= 64; n++) {
            int[] faces = SideFaceAssignment.faceOrder(n, n * 31L);
            if (faces.length != 5 || !allInRange(faces, n)) {
                inRange = false;
                break;
            }
            if (n >= 5 && distinct(faces) != 5) {
                inRange = false;
                break;
            }
        }
        check("1..64 candidates keep the invariants", inRange, "loop up to 64");

        if (failures > 0) {
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("all checks passed");
    }
}
"""


def find_javac(java_home):
    if java_home:
        return os.path.join(java_home, "bin", "javac"), os.path.join(java_home, "bin", "java")
    javac = shutil.which("javac")
    java = shutil.which("java")
    if not javac or not java:
        sys.exit("javac/java not found; pass --java <jdk home>")
    return javac, java


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--java", default=os.environ.get("JAVA_HOME"),
                        help="JDK home (defaults to $JAVA_HOME or the javac on PATH)")
    args = parser.parse_args()
    javac, java = find_javac(args.java)

    for source in SOURCES:
        if not os.path.isfile(source):
            sys.exit("missing source: " + source)

    # The 1.20.1 and 1.21.1 copies must stay identical, otherwise a fix only lands in one version.
    with open(SOURCES[0], "r", encoding="utf-8") as a, open(SOURCES[1], "r", encoding="utf-8") as b:
        same = a.read() == b.read()
    print("  PASS  both versions ship the same helper" if same else "  FAIL  the two copies differ")
    failures = 0 if same else 1

    work = tempfile.mkdtemp(prefix="cm_faces_")
    try:
        test_file = os.path.join(work, "FaceAssignmentTest.java")
        with open(test_file, "w", encoding="utf-8") as handle:
            handle.write(TEST_MAIN)
        compile_result = subprocess.run(
            [javac, "-d", work, SOURCES[0], test_file], capture_output=True, text=True)
        if compile_result.returncode != 0:
            print(compile_result.stdout)
            print(compile_result.stderr)
            sys.exit("javac failed")
        run_result = subprocess.run([java, "-cp", work, "FaceAssignmentTest"], capture_output=True, text=True)
        print(run_result.stdout, end="")
        if run_result.returncode != 0:
            print(run_result.stderr)
            sys.exit("face assignment test failed")
        print("OK")
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
