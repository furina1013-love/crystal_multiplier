import hashlib
import json
import os
import subprocess
import sys
import urllib.request

REPO = "furina1013-love/crystal_multiplier"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def token():
    path = os.path.join(os.path.dirname(ROOT), "_private", "tokens", "githubtoken.txt")
    if os.path.isfile(path):
        return open(path, encoding="utf-8").read().strip()
    return os.environ.get("GITHUB_TOKEN")


def get(url, accept, auth=True):
    request = urllib.request.Request(url, headers={"User-Agent": "cm", "Accept": accept})
    if auth and token():
        request.add_header("Authorization", "token " + token())
    return urllib.request.urlopen(request, timeout=60).read()

def download(url, target):
    command = ["curl", "-sL", "--max-time", "300", "-H", "Accept: application/octet-stream", "-o", target]
    if token():
        command += ["-H", "Authorization: token " + token()]
    command.append(url)
    subprocess.run(command, check=True)


def main():
    tag = sys.argv[1] if len(sys.argv) > 1 else None
    dest = os.environ.get("DEST", os.path.join(ROOT, "dist"))
    if tag is None:
        url = "https://api.github.com/repos/" + REPO + "/releases/latest"
        tag = json.loads(get(url, "application/vnd.github+json"))["tag_name"]
    url = "https://api.github.com/repos/" + REPO + "/releases/tags/" + tag
    release = json.loads(get(url, "application/vnd.github+json"))
    os.makedirs(dest, exist_ok=True)
    print(release["tag_name"], "->", dest)
    for asset in release.get("assets", []):
        if not asset["name"].endswith(".jar"):
            continue
        target = os.path.join(dest, asset["name"])
        download(asset["url"], target)
        digest = hashlib.sha256(open(target, "rb").read()).hexdigest()[:16]
        size = os.path.getsize(target)
        print("  " + asset["name"].ljust(45) + " " + str(size) + " bytes  " + digest)


main()
