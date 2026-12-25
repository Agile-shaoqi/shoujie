#!/usr/bin/env python3
"""Create the update manifest and publish a signed APK to GitHub Releases.

Usage:
    python tools/release_github.py             # local checks + dist/latest.json
    python tools/release_github.py --publish   # also create/upload/publish and verify

Authentication for --publish: set GH_TOKEN or GITHUB_TOKEN, or log in with
GitHub CLI (`gh auth login`). On Windows you can save a token once with
`python tools/release_github.py --store-token`; it is encrypted with DPAPI and
kept outside the repository. The token needs Contents: Read and write access
to the repository. Tokens are never printed.
"""

import argparse
import getpass
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import date
from pathlib import Path

import token_store


ROOT = Path(__file__).resolve().parent.parent
DIST = ROOT / "dist"
API = "https://api.github.com"
USER_AGENT = "shoujie-release"
EXPECTED_PACKAGE = "com.shoujie.app"


class ReleaseError(RuntimeError):
    pass


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_version_config():
    """Read the single version source shared with build.sh."""
    path = ROOT / "version.properties"
    if not path.is_file():
        raise ReleaseError("version.properties not found")
    values = {}
    for raw in path.read_text(encoding="utf-8-sig").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise ReleaseError("unexpected line in version.properties: " + line)
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    name = values.get("VERSION_NAME", "")
    code_text = values.get("VERSION_CODE", "")
    if name.startswith("YOUR_") or not re.fullmatch(r"[0-9A-Za-z._-]+", name):
        raise ReleaseError("unexpected VERSION_NAME: " + name)
    if not re.fullmatch(r"[1-9][0-9]*", code_text):
        raise ReleaseError("version.properties has invalid VERSION_CODE: " + code_text)
    code = int(code_text)
    apk_name = "shoujie-" + name + ".apk"
    return name, code, apk_name


def read_build_config():
    name, code, apk_name = read_version_config()
    apk = DIST / apk_name
    if not apk.is_file():
        raise ReleaseError("APK not found: " + str(apk) + " (run ./build.sh first)")
    return name, code, apk_name, apk


def read_repo_config():
    text = (ROOT / "src/main/java/com/shoujie/app/UpdateConfig.java").read_text(
        encoding="utf-8"
    )

    def grab(name):
        match = re.search(name + r'\s*=\s*"([^"]+)"', text)
        if not match:
            raise ReleaseError("UpdateConfig.java does not define " + name)
        return match.group(1)

    owner, repo = grab("GITHUB_OWNER"), grab("GITHUB_REPO")
    if not owner or not repo or "YOUR_" in owner or "YOUR_" in repo:
        raise ReleaseError("UpdateConfig.java still has placeholder GitHub owner/repo")
    return owner, repo


def notes_from_changelog(path, version_name):
    lines = path.read_text(encoding="utf-8-sig").splitlines()
    title = "v" + version_name
    try:
        start = next(i for i, line in enumerate(lines) if line.strip() == title)
    except StopIteration:
        raise ReleaseError("missing " + title + " section in " + str(path))
    body = []
    for line in lines[start + 1 :]:
        if re.match(r"^v\d", line.strip()):
            break
        body.append(line)
    notes = "\n".join(body).strip()
    if not notes:
        raise ReleaseError("empty release notes for " + title + " in " + str(path))
    return notes


def build_manifest(version_name, version_code, apk_name, apk, owner, repo):
    notes_zh = notes_from_changelog(
        ROOT / "src/main/assets/changelog_zh.txt", version_name
    )
    notes_en = notes_from_changelog(
        ROOT / "src/main/assets/changelog_en.txt", version_name
    )
    return {
        "versionCode": version_code,
        "versionName": version_name,
        "apkUrl": (
            "https://github.com/"
            + owner
            + "/"
            + repo
            + "/releases/latest/download/"
            + urllib.parse.quote(apk_name)
        ),
        "sha256": sha256_file(apk),
        "sizeBytes": apk.stat().st_size,
        "publishedAt": date.today().isoformat(),
        "notesZh": notes_zh,
        "notesEn": notes_en,
    }


def write_manifest(manifest):
    DIST.mkdir(parents=True, exist_ok=True)
    target = DIST / "latest.json"
    temp = DIST / "latest.json.tmp"
    temp.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    temp.replace(target)
    return target


def _version_key(name):
    return tuple(int(part) for part in re.findall(r"\d+", name)) or (0,)


def _sdk_dirs():
    seen = set()
    candidates = []
    for variable in ("ANDROID_SDK", "ANDROID_HOME", "ANDROID_SDK_ROOT"):
        value = os.environ.get(variable)
        if value:
            candidates.append(Path(value))
    home = Path.home()
    candidates.extend(
        [
            home / "AppData/Local/Android/Sdk",
            Path("C:/Android/Sdk"),
            Path("D:/AndroidSdk"),
            Path("/usr/lib/android-sdk"),
            Path("/opt/android-sdk"),
        ]
    )
    for candidate in candidates:
        try:
            key = str(candidate.resolve())
        except OSError:
            key = str(candidate)
        if key not in seen and candidate.is_dir():
            seen.add(key)
            yield candidate


def find_build_tool(name):
    suffixes = (".exe", ".bat") if os.name == "nt" else ("",)
    for sdk in _sdk_dirs():
        build_tools = sdk / "build-tools"
        if not build_tools.is_dir():
            continue
        for directory in sorted(
            (p for p in build_tools.iterdir() if p.is_dir()),
            key=lambda p: _version_key(p.name),
            reverse=True,
        ):
            for suffix in suffixes:
                candidate = directory / (name + suffix)
                if candidate.is_file():
                    return candidate
    found = shutil.which(name)
    if found:
        return Path(found)
    raise ReleaseError("Android build-tools tool not found: " + name)


def tool_environment():
    env = os.environ.copy()
    java = shutil.which("java")
    if java and not env.get("JAVA_HOME"):
        env["JAVA_HOME"] = str(Path(java).resolve().parent.parent)
    return env


def run_tool(command):
    result = subprocess.run(
        [str(part) for part in command],
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        env=tool_environment(),
        encoding="utf-8",
        errors="replace",
    )
    if result.returncode != 0:
        raise ReleaseError(
            "command failed ("
            + str(result.returncode)
            + "): "
            + " ".join(str(part) for part in command)
            + "\n"
            + result.stdout[-2000:]
        )
    return result.stdout


def verify_apk(version_name, version_code, apk):
    aapt2 = find_build_tool("aapt2")
    badging = run_tool([aapt2, "dump", "badging", apk])
    match = re.search(
        r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'",
        badging,
        re.MULTILINE,
    )
    if not match:
        raise ReleaseError("could not read package identity from APK")
    package, apk_code, apk_name = match.group(1), int(match.group(2)), match.group(3)
    if package != EXPECTED_PACKAGE:
        raise ReleaseError("unexpected APK package: " + package)
    if apk_code != version_code or apk_name != version_name:
        raise ReleaseError(
            "APK version does not match version.properties: APK has "
            + str(apk_code)
            + "/"
            + apk_name
            + ", version.properties has "
            + str(version_code)
            + "/"
            + version_name
        )
    apksigner = find_build_tool("apksigner")
    signed = run_tool([apksigner, "verify", "--verbose", "--print-certs", apk])
    if "Verifies" not in signed:
        raise ReleaseError("apksigner did not report a verified APK")
    cert = re.search(r"Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]+)", signed)
    return package, cert.group(1).lower() if cert else "unknown"


def find_gh():
    found = shutil.which("gh")
    if found:
        return found
    candidates = []
    if os.name == "nt":
        local = os.environ.get("LOCALAPPDATA")
        program_files = os.environ.get("ProgramFiles")
        if local:
            candidates.append(Path(local) / "Programs/gh/bin/gh.exe")
            candidates.append(Path(local) / "GitHubCLI/gh.exe")
        if program_files:
            candidates.append(Path(program_files) / "GitHub CLI/gh.exe")
    else:
        candidates.extend([Path("/usr/local/bin/gh"), Path("/usr/bin/gh")])
    for candidate in candidates:
        if candidate.is_file():
            return str(candidate)
    return None


def get_token():
    for variable in ("GH_TOKEN", "GITHUB_TOKEN"):
        value = os.environ.get(variable, "").strip()
        if value:
            return value
    try:
        stored = token_store.load_token()
    except token_store.TokenStoreError as exc:
        raise ReleaseError(str(exc))
    if stored:
        return stored
    gh = find_gh()
    if gh:
        try:
            result = subprocess.run(
                [gh, "auth", "token"],
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                encoding="utf-8",
                timeout=15,
            )
        except Exception:
            result = None
        if result and result.returncode == 0 and result.stdout.strip():
            return result.stdout.strip()
    raise ReleaseError(
        "no GitHub credentials. Set GH_TOKEN/GITHUB_TOKEN or run `gh auth login`."
    )


def api_call(method, path_or_url, token, payload=None, allowed=(200, 201), timeout=60):
    url = path_or_url if path_or_url.startswith("http") else API + path_or_url
    headers = {
        "Accept": "application/vnd.github+json",
        "Authorization": "Bearer " + token,
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": USER_AGENT,
    }
    data = None
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    # Read requests are safe to retry on the occasional connection reset or
    # timeout to github.com / api.github.com. Writes are deliberately retried
    # only when the HTTP status itself proves the server rejected them.
    attempts = 4 if method == "GET" else 1
    for attempt in range(attempts):
        request = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                status = response.getcode()
                body = response.read()
            break
        except urllib.error.HTTPError as exc:
            body = exc.read()
            if exc.code in allowed:
                return exc.code, None
            transient = exc.code in (429, 500, 502, 503, 504)
            if method == "GET" and transient and attempt + 1 < attempts:
                time.sleep(2 * (attempt + 1))
                continue
            detail = body.decode("utf-8", "replace")[:600]
            raise ReleaseError(
                "GitHub API " + method + " " + url + " returned " + str(exc.code) + ": " + detail
            )
        except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as exc:
            if method == "GET" and attempt + 1 < attempts:
                time.sleep(2 * (attempt + 1))
                continue
            raise ReleaseError("GitHub API " + method + " " + url + " failed: " + str(exc))
    if status in allowed and (not body or status == 204):
        return status, None
    try:
        return status, json.loads(body.decode("utf-8"))
    except ValueError:
        raise ReleaseError("GitHub returned non-JSON response for " + url)


def download_bytes(url, token=None, timeout=120, limit=250 * 1024 * 1024):
    headers = {
        "User-Agent": USER_AGENT,
        "Cache-Control": "no-cache",
        "Pragma": "no-cache",
    }
    if token:
        headers["Authorization"] = "Bearer " + token
        headers["Accept"] = "application/vnd.github+json"
    attempts = 4
    for attempt in range(attempts):
        request = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                data = response.read(limit + 1)
            break
        except urllib.error.HTTPError as exc:
            # A missing release asset returns 404; only transient server errors
            # and rate limiting are worth retrying.
            if exc.code not in (429, 500, 502, 503, 504) or attempt + 1 == attempts:
                raise ReleaseError("download failed for " + url + " (" + str(exc.code) + ")")
        except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as exc:
            if attempt + 1 == attempts:
                raise ReleaseError("download failed for " + url + ": " + str(exc))
        time.sleep(2 * (attempt + 1))
    if len(data) > limit:
        raise ReleaseError("download is larger than expected: " + url)
    return data


def run_git(args):
    """Run a read-only git query in the repository without changing transport settings."""
    env = os.environ.copy()
    env["GIT_TERMINAL_PROMPT"] = "0"
    env.pop("GIT_DIR", None)
    env.pop("GIT_WORK_TREE", None)
    try:
        result = subprocess.run(
            ["git"] + args,
            cwd=str(ROOT),
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            universal_newlines=True,
            encoding="utf-8",
            errors="replace",
            env=env,
            timeout=30,
        )
    except FileNotFoundError:
        raise ReleaseError("git is required to publish; install Git or use Git Bash")
    except subprocess.TimeoutExpired:
        raise ReleaseError("git " + " ".join(args) + " timed out")
    if result.returncode != 0:
        raise ReleaseError(
            "git " + " ".join(args) + " failed: " + (result.stderr or result.stdout).strip()[:400]
        )
    return result.stdout.strip()


def local_source_commit():
    """Return the clean local HEAD that a published release must point to."""
    commit = run_git(["rev-parse", "HEAD"]).lower()
    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ReleaseError("could not read the local git HEAD")
    dirty = run_git(["status", "--porcelain", "--untracked-files=no"])
    if dirty:
        raise ReleaseError(
            "working tree has uncommitted tracked changes; commit and push them before publishing"
        )
    return commit


def remote_branch_head(owner, repo, token, branch):
    status, info = api_call(
        "GET",
        "/repos/" + owner + "/" + repo + "/commits/" + urllib.parse.quote(branch, safe=""),
        token,
    )
    sha = str(info.get("sha", "")).lower()
    if not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise ReleaseError("could not read remote branch head for " + branch)
    return sha


def remote_tag_commit(owner, repo, token, tag):
    """Dereference a lightweight or annotated tag to the commit it points at."""
    status, ref = api_call(
        "GET",
        "/repos/" + owner + "/" + repo + "/git/ref/tags/" + urllib.parse.quote(tag, safe=""),
        token,
    )
    target = ref.get("object") or {}
    if target.get("type") == "tag":
        status, annotated = api_call(
            "GET",
            "/repos/" + owner + "/" + repo + "/git/tags/" + urllib.parse.quote(str(target.get("sha")), safe=""),
            token,
        )
        target = annotated.get("object") or {}
    if target.get("type") != "commit":
        raise ReleaseError("tag " + tag + " does not point directly to a commit")
    return str(target.get("sha", "")).lower()


def remote_preflight(owner, repo, token, version_code, version_name):
    status, info = api_call("GET", "/repos/" + owner + "/" + repo, token)
    branch = info.get("default_branch") or "main"
    if info.get("archived"):
        raise ReleaseError("repository is archived")
    permissions = info.get("permissions") or {}
    if permissions.get("push") is False:
        raise ReleaseError("token does not have push permission on the repository")

    status, latest = api_call(
        "GET", "/repos/" + owner + "/" + repo + "/releases/latest", token, allowed=(200, 404)
    )
    remote_code = 0
    latest_tag = "(none)"
    if latest:
        latest_tag = latest.get("tag_name", "?")
        manifest_asset = next(
            (asset for asset in latest.get("assets", []) if asset.get("name") == "latest.json"),
            None,
        )
        if manifest_asset:
            raw = download_bytes(manifest_asset["browser_download_url"], token)
            try:
                remote_code = int(json.loads(raw.decode("utf-8")).get("versionCode", 0))
            except (ValueError, KeyError, TypeError):
                remote_code = 0
        if remote_code <= 0:
            raise ReleaseError("latest release has no readable latest.json; refusing to publish")
    if version_code <= remote_code:
        raise ReleaseError(
            "versionCode "
            + str(version_code)
            + " must be greater than the published versionCode "
            + str(remote_code)
        )

    tag = "v" + version_name
    status, _ = api_call(
        "GET",
        "/repos/" + owner + "/" + repo + "/releases/tags/" + urllib.parse.quote(tag),
        token,
        allowed=(200, 404),
    )
    if status == 200:
        raise ReleaseError("a release for " + tag + " already exists")
    status, _ = api_call(
        "GET",
        "/repos/" + owner + "/" + repo + "/git/ref/tags/" + urllib.parse.quote(tag),
        token,
        allowed=(200, 404),
    )
    if status == 200:
        raise ReleaseError("a git tag named " + tag + " already exists")
    return branch, latest_tag, remote_code


def upload_asset(upload_url, token, asset_path, name, content_type):
    base = upload_url.split("{", 1)[0]
    url = base + "?name=" + urllib.parse.quote(name, safe="")
    data = asset_path.read_bytes()
    request = urllib.request.Request(
        url,
        data=data,
        method="POST",
        headers={
            "Accept": "application/vnd.github+json",
            "Authorization": "Bearer " + token,
            "Content-Type": content_type,
            "Content-Length": str(len(data)),
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": USER_AGENT,
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=300) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode("utf-8", "replace")[:600]
        raise ReleaseError(
            "asset upload failed for " + name + " (" + str(exc.code) + "): " + detail
        )


def publish_release(owner, repo, token, commit, manifest, apk, apk_name, manifest_path):
    version_name = manifest["versionName"]
    tag = "v" + version_name
    body = (
        manifest["notesZh"]
        + "\n\n---\n\n"
        + manifest["notesEn"]
        + "\n\nSHA-256: `"
        + manifest["sha256"]
        + "`"
    )
    payload = {
        "tag_name": tag,
        "target_commitish": commit,
        "name": "守界 " + version_name,
        "body": body,
        "draft": True,
        "prerelease": False,
        "generate_release_notes": False,
    }
    status, release = api_call(
        "POST", "/repos/" + owner + "/" + repo + "/releases", token, payload=payload
    )
    release_id = release["id"]
    print("Created draft release: " + release.get("html_url", str(release_id)))
    try:
        upload_asset(
            release["upload_url"],
            token,
            apk,
            apk_name,
            "application/vnd.android.package-archive",
        )
        print("Uploaded " + apk_name)
        upload_asset(
            release["upload_url"],
            token,
            manifest_path,
            "latest.json",
            "application/json",
        )
        print("Uploaded latest.json")
        status, published = api_call(
            "PATCH",
            "/repos/" + owner + "/" + repo + "/releases/" + str(release_id),
            token,
            payload={"draft": False, "prerelease": False, "make_latest": "true"},
        )
    except Exception:
        try:
            api_call(
                "DELETE",
                "/repos/" + owner + "/" + repo + "/releases/" + str(release_id),
                token,
                allowed=(204,),
            )
            print("Upload failed; removed the unpublished draft release.", file=sys.stderr)
        except Exception as cleanup_error:
            print(
                "Upload failed; draft release could not be removed: " + str(cleanup_error),
                file=sys.stderr,
            )
        raise
    print("Published release as latest: " + published.get("html_url", tag))
    return published


def verify_live(owner, repo, token, manifest, apk, tag, expected_commit):
    expected_url = (
        "https://github.com/" + owner + "/" + repo + "/releases/latest/download/latest.json"
    )
    last_error = None
    live_manifest = None
    for attempt in range(10):
        try:
            status, latest = api_call(
                "GET", "/repos/" + owner + "/" + repo + "/releases/latest", token
            )
            if latest.get("tag_name") != tag:
                raise ReleaseError("latest release is " + str(latest.get("tag_name")) + ", expected " + tag)
            if latest.get("draft") or latest.get("prerelease"):
                raise ReleaseError("latest release is still a draft or prerelease")
            raw = download_bytes(expected_url)
            live_manifest = json.loads(raw.decode("utf-8"))
            if live_manifest != manifest:
                raise ReleaseError("published latest.json differs from the generated manifest")
            tag_commit = remote_tag_commit(owner, repo, token, tag)
            if tag_commit != expected_commit:
                raise ReleaseError(
                    "tag " + tag + " points to " + tag_commit + ", expected " + expected_commit
                )
            break
        except Exception as exc:
            last_error = exc
            live_manifest = None
            if attempt < 9:
                time.sleep(3)
    if live_manifest is None:
        raise ReleaseError("post-publish manifest verification failed: " + str(last_error))

    download_url = live_manifest["apkUrl"]
    if not download_url.startswith("https://"):
        raise ReleaseError("manifest apkUrl is not HTTPS")
    data = download_bytes(download_url)
    actual_hash = hashlib.sha256(data).hexdigest()
    if len(data) != manifest["sizeBytes"] or actual_hash != manifest["sha256"]:
        raise ReleaseError(
            "published APK does not match manifest: size="
            + str(len(data))
            + " sha256="
            + actual_hash
        )
    local_hash = sha256_file(apk)
    if actual_hash != local_hash:
        raise ReleaseError("published APK differs from the local APK")
    return live_manifest


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Generate latest.json and optionally publish a GitHub Release."
    )
    parser.add_argument(
        "--publish",
        action="store_true",
        help="create a draft release, upload assets, publish as latest and verify online",
    )
    parser.add_argument(
        "--manifest-only",
        action="store_true",
        help="stop after local APK checks and writing dist/latest.json (default)",
    )
    parser.add_argument(
        "--store-token",
        action="store_true",
        help="read a GitHub token without echo, verify repository access, and encrypt it with Windows DPAPI",
    )
    parser.add_argument(
        "--forget-token",
        action="store_true",
        help="remove the token stored with --store-token",
    )
    args = parser.parse_args(argv)
    if args.publish and args.manifest_only:
        parser.error("--publish and --manifest-only cannot be used together")
    if args.store_token and args.forget_token:
        parser.error("--store-token and --forget-token cannot be used together")
    if (args.store_token or args.forget_token) and (args.publish or args.manifest_only):
        parser.error("token storage options cannot be combined with a release option")
    if args.forget_token:
        removed = token_store.delete_token()
        print("Stored GitHub token removed." if removed else "No stored GitHub token.")
        return 0
    if args.store_token:
        owner, repo = read_repo_config()
        token = getpass.getpass("GitHub token (input hidden): ").strip()
        if not token:
            raise ReleaseError("empty GitHub token")
        status, repository = api_call("GET", "/repos/" + owner + "/" + repo, token)
        if status != 200 or not isinstance(repository, dict):
            raise ReleaseError("GitHub token could not read " + owner + "/" + repo)
        try:
            path = token_store.save_token(token)
        except token_store.TokenStoreError as exc:
            raise ReleaseError(str(exc))
        permissions = repository.get("permissions") or {}
        if not (permissions.get("push") or permissions.get("admin")):
            print("WARNING: token can read the repository but repository metadata does not show write access.")
        print("Stored token securely for this Windows user: " + str(path))
        return 0

    version_name, version_code, apk_name, apk = read_build_config()
    owner, repo = read_repo_config()
    package, cert = verify_apk(version_name, version_code, apk)
    manifest = build_manifest(
        version_name, version_code, apk_name, apk, owner, repo
    )
    manifest_path = write_manifest(manifest)
    print("APK: " + str(apk))
    print(
        "Package: "
        + package
        + " | version "
        + version_name
        + " ("
        + str(version_code)
        + ") | SHA-256 "
        + manifest["sha256"]
        + " | signer "
        + cert
    )
    print("Manifest: " + str(manifest_path))
    if not args.publish:
        print("Local manifest generated. Re-run with --publish to release it.")
        return 0

    source_commit = local_source_commit()
    token = get_token()
    tag = "v" + version_name
    branch, latest_tag, remote_code = remote_preflight(
        owner, repo, token, version_code, version_name
    )
    print(
        "Preflight OK: "
        + owner
        + "/"
        + repo
        + " latest is "
        + latest_tag
        + " (versionCode "
        + str(remote_code)
        + "), publishing "
        + tag
        + " from "
        + branch
    )
    remote_commit = remote_branch_head(owner, repo, token, branch)
    if remote_commit != source_commit:
        raise ReleaseError(
            "local HEAD "
            + source_commit[:12]
            + " is not the head of "
            + owner
            + "/"
            + repo
            + ":"
            + branch
            + " ("
            + remote_commit[:12]
            + "); commit and push first"
        )
    print("Source commit matches " + branch + ": " + source_commit[:12])
    publish_release(
        owner, repo, token, source_commit, manifest, apk, apk_name, manifest_path
    )
    live_manifest = verify_live(owner, repo, token, manifest, apk, tag, source_commit)
    print(
        "Verified live: "
        + live_manifest["versionName"]
        + " ("
        + str(live_manifest["versionCode"])
        + "), "
        + str(live_manifest["sizeBytes"])
        + " bytes, SHA-256 "
        + live_manifest["sha256"]
    )
    print("Verified release tag " + tag + " points to " + source_commit[:12])
    print("Release URL: https://github.com/" + owner + "/" + repo + "/releases/tag/" + tag)
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except ReleaseError as exc:
        print("ERROR: " + str(exc), file=sys.stderr)
        sys.exit(1)
    except KeyboardInterrupt:
        print("Interrupted.", file=sys.stderr)
        sys.exit(130)
