#!/usr/bin/env python3
"""Download per-version build inputs for pvpkit-v2.
For each MC version: Mojang client jar (SHA-1 verified), intermediary tiny v2,
yarn tiny v2 (1.21.x only), fabric-api jar, fabric-loader jar.
"""
import json, os, sys, hashlib, urllib.request

BASE = os.path.expanduser("~/workspace/pvpkit-v2/downloads")
os.makedirs(BASE, exist_ok=True)

VERSIONS_121 = ["1.21.1","1.21.2","1.21.3","1.21.4","1.21.5","1.21.6","1.21.7","1.21.8","1.21.9","1.21.10","1.21.11"]
VERSIONS_26 = ["26.1","26.1.1","26.1.2","26.2","26.3","26.4"]
YARN = {"1.21.1":"1.21.1+build.3","1.21.2":"1.21.2+build.1","1.21.3":"1.21.3+build.2",
 "1.21.4":"1.21.4+build.8","1.21.5":"1.21.5+build.1","1.21.6":"1.21.6+build.1",
 "1.21.7":"1.21.7+build.8","1.21.8":"1.21.8+build.1","1.21.9":"1.21.9+build.1",
 "1.21.10":"1.21.10+build.3","1.21.11":"1.21.11+build.6"}
API = {"1.21.1":"0.116.19+1.21.1","1.21.2":"0.106.1+1.21.2","1.21.3":"0.114.1+1.21.3",
 "1.21.4":"0.119.4+1.21.4","1.21.5":"0.128.2+1.21.5","1.21.6":"0.128.2+1.21.6",
 "1.21.7":"0.129.0+1.21.7","1.21.8":"0.136.1+1.21.8","1.21.9":"0.134.1+1.21.9",
 "1.21.10":"0.138.4+1.21.10","1.21.11":"0.141.7+1.21.11",
 "26.1":"0.155.4+26.1.2","26.1.1":"0.155.4+26.1.2","26.1.2":"0.155.4+26.1.2",
 "26.2":"0.161.1+26.2","26.3":"0.169.0+26.3","26.4":"0.169.2+26.4"}
LOADER_121 = "0.20.1"
LOADER_26 = "0.20.1"

def get(url):
    req = urllib.request.Request(url, headers={"User-Agent":"pvpkit-v2-builder"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()

def dl(url, path, sha1=None):
    if os.path.exists(path) and os.path.getsize(path) > 1000:
        print("  have", os.path.basename(path)); return True
    print("  dl", url)
    data = get(url)
    if sha1:
        h = hashlib.sha1(data).hexdigest()
        assert h == sha1, f"SHA1 mismatch {path}: {h} != {sha1}"
    with open(path, "wb") as f: f.write(data)
    print("  ok", os.path.basename(path), len(data))
    return True

manifest = json.loads(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
by_id = {v["id"]: v["url"] for v in manifest["versions"]}

def build_one(v):
    d = os.path.join(BASE, v); os.makedirs(d, exist_ok=True)
    print("==", v)
    vjson = json.loads(get(by_id[v]))
    client = vjson["downloads"]["client"]
    dl(client["url"], os.path.join(d, f"client-{v}.jar"), client["sha1"])
    # intermediary tiny v2 — 1.21.x only; 26.x is unobfuscated, no intermediary exists
    if v in VERSIONS_121:
        dl(f"https://maven.fabricmc.net/net/fabricmc/intermediary/{v}/intermediary-{v}-v2.jar",
           os.path.join(d, f"intermediary-{v}-v2.jar"))
    api = API[v]
    dl(f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{api}/fabric-api-{api}.jar",
       os.path.join(d, f"fabric-api-{api}.jar"))
    if v in VERSIONS_121:
        dl(f"https://maven.fabricmc.net/net/fabricmc/yarn/{YARN[v]}/yarn-{YARN[v]}-v2.jar",
           os.path.join(d, f"yarn-{YARN[v]}-v2.jar"))
        dl(f"https://maven.fabricmc.net/net/fabricmc/fabric-loader/{LOADER_121}/fabric-loader-{LOADER_121}.jar",
           os.path.join(d, f"fabric-loader-{LOADER_121}.jar"))
    else:
        dl(f"https://maven.fabricmc.net/net/fabricmc/fabric-loader/{LOADER_26}/fabric-loader-{LOADER_26}.jar",
           os.path.join(d, f"fabric-loader-{LOADER_26}.jar"))

only = sys.argv[1:] or (VERSIONS_121 + VERSIONS_26)
for v in only:
    try:
        build_one(v)
    except Exception as e:
        print("FAILED", v, repr(e))
print("DONE")
