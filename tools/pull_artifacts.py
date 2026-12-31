#!/usr/bin/env python3
"""Pull the jars built by the latest successful CI run into dist/.

CI 的构建产物挂在 GitHub Actions 运行下的 artifact 里（打 tag 才额外建 Release）。
本脚本取 build 工作流最近一次成功的运行（main 分支），下载两个 artifact 并把 jar 解到 dist/，
打印大小与 sha256。可以指定 --run <id> 或 --sha <提交> 取某一次运行。

usage:
  python3 tools/pull_artifacts.py            # 最近一次成功的 CI
  python3 tools/pull_artifacts.py --run 52948111133
  python3 tools/pull_artifacts.py --sha 2faf81d
"""
import argparse
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

REPO = "furina1013-love/crystal_multiplier"
WORKFLOW = "build.yml"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def token():
    path = os.path.join(os.path.dirname(ROOT), "_private", "tokens", "githubtoken.txt")
    if os.path.isfile(path):
        return open(path, encoding="utf-8").read().strip()
    env = os.environ.get("GITHUB_TOKEN", "")
    if env:
        return env
    sys.exit("no GitHub token: put it at ../_private/tokens/githubtoken.txt or set GITHUB_TOKEN")


def api(url):
    req = urllib.request.Request(url, headers={
        "User-Agent": "cm-pull-artifacts",
        "Accept": "application/vnd.github+json",
        "Authorization": "Bearer " + token(),
    })
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.loads(resp.read().decode("utf-8"))


def download(url, target):
    cmd = ["curl", "-sSL", "--max-time", "300", "-H", "Authorization: Bearer " + token(), "-o", target, url]
    subprocess.run(cmd, check=True)


def find_run(args):
    base = "https://api.github.com/repos/%s/actions/workflows/%s/runs?per_page=5" % (REPO, WORKFLOW)
    if args.run:
        info = api("https://api.github.com/repos/%s/actions/runs/%s" % (REPO, args.run))
        return info
    if args.sha:
        runs = api(base + "&head_sha=" + args.sha).get("workflow_runs", [])
        ok = [r for r in runs if r.get("conclusion") == "success"]
        if not ok:
            sys.exit("no successful run for commit " + args.sha)
        return ok[0]
    runs = api(base + "&branch=main&status=success").get("workflow_runs", [])
    if not runs:
        sys.exit("no successful CI run on main yet")
    return runs[0]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--run", default="", help="指定 Actions run id")
    parser.add_argument("--sha", default="", help="指定提交（短 sha 也可以）")
    parser.add_argument("--dest", default=os.path.join(ROOT, "dist"), help="保存目录，默认 dist/")
    args = parser.parse_args()

    run = find_run(args)
    run_id = run["id"]
    print("run %s  commit %s  %s" % (run_id, run["head_sha"][:8], run.get("conclusion")))
    artifacts = api("https://api.github.com/repos/%s/actions/runs/%s/artifacts" % (REPO, run_id)).get("artifacts", [])
    if not artifacts:
        sys.exit("this run has no artifacts (build failed before upload?)")

    os.makedirs(args.dest, exist_ok=True)
    pulled = 0
    with tempfile.TemporaryDirectory() as tmp:
        for art in artifacts:
            name = art["name"]
            if not (name.endswith("mc1.20.1") or name.endswith("mc1.21.1")):
                continue
            zip_path = os.path.join(tmp, name + ".zip")
            download(art["archive_download_url"], zip_path)
            with zipfile.ZipFile(zip_path) as archive:
                for entry in archive.namelist():
                    if not entry.endswith(".jar"):
                        continue
                    target = os.path.join(args.dest, os.path.basename(entry))
                    with open(target, "wb") as out:
                        out.write(archive.read(entry))
                    digest = hashlib.sha256(open(target, "rb").read()).hexdigest()
                    print("  %-45s %8d bytes  sha256 %s" % (os.path.basename(entry), os.path.getsize(target), digest))
                    pulled += 1
    if not pulled:
        sys.exit("no jar found in the run artifacts")
    print("pulled %d jar(s) -> %s" % (pulled, args.dest))


if __name__ == "__main__":
    main()
