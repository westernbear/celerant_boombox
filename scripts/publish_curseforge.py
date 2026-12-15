"""Upload Celerant Boombox jars to an existing CurseForge project via the Author Upload API.

CurseForge's API cannot create a new project; create the project once at
https://authors.curseforge.com/ (slug `celerant-boombox`), then generate an Author API token at:
https://authors.curseforge.com/#/settings/api-tokens

Usage:
    set CURSEFORGE_API_TOKEN=...            # Windows cmd
    $env:CURSEFORGE_API_TOKEN = "..."       # PowerShell
    export CURSEFORGE_API_TOKEN=...         # bash

    python scripts/publish_curseforge.py --dry-run
    python scripts/publish_curseforge.py --project-id 123456
    python scripts/publish_curseforge.py --project-id 123456 --release-type release

Build the jars first (or use the "Publish to CurseForge" GitHub Actions workflow):
    ./gradlew :common:test :fabric:build :neoforge:build
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_BASE = "https://minecraft.curseforge.com/api"
GAME_VERSION = "26.3"


def read_version() -> str:
    text = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    match = re.search(r"^\s*mod_version\s*=\s*(\S+)", text, re.MULTILINE)
    if not match:
        raise SystemExit("Could not read mod_version from gradle.properties")
    return match.group(1).strip()


def read_changelog(version: str) -> str:
    text = (ROOT / "CHANGELOG.md").read_text(encoding="utf-8")
    match = re.search(rf"## \[{re.escape(version)}\][^\n]*\n(.*?)(?=\n## |\Z)", text, re.DOTALL)
    if not match:
        return f"Celerant Boombox {version}"
    content = match.group(1).strip()
    return re.split(r"\n\[[^\]]+\]:\s", content)[0].strip() or f"Celerant Boombox {version}"


def jar_paths(version: str) -> dict[str, Path]:
    return {
        "fabric": ROOT / "fabric" / "build" / "libs" / f"celerant_boombox-fabric-{version}.jar",
        "neoforge": ROOT / "neoforge" / "build" / "libs" / f"celerant_boombox-neoforge-{version}.jar",
    }


def loader_name(loader: str) -> str:
    return {"fabric": "Fabric", "neoforge": "NeoForge"}[loader]


def multipart(fields: dict[str, str], file_field: str, filename: str, content: bytes) -> tuple[bytes, str]:
    boundary = "----BoomboxCF" + uuid.uuid4().hex
    buffer = bytearray()
    for name, value in fields.items():
        buffer += f"--{boundary}\r\n".encode()
        buffer += f'Content-Disposition: form-data; name="{name}"\r\n\r\n'.encode()
        buffer += str(value).encode("utf-8")
        buffer += b"\r\n"
    buffer += f"--{boundary}\r\n".encode()
    buffer += (
        f'Content-Disposition: form-data; name="{file_field}"; filename="{filename}"\r\n'
        "Content-Type: application/java-archive\r\n\r\n"
    ).encode()
    buffer += content
    buffer += b"\r\n"
    buffer += f"--{boundary}--\r\n".encode()
    return bytes(buffer), f"multipart/form-data; boundary={boundary}"


def upload_file(base_url: str, token: str, project_id: str, version: str, loader: str,
                jar: Path, changelog: str, release_type: str) -> dict:
    metadata = {
        "changelog": changelog,
        "changelogType": "markdown",
        "displayName": f"Celerant Boombox {version} ({loader_name(loader)})",
        "gameVersionNames": ["Client", GAME_VERSION, loader_name(loader)],
        "releaseType": release_type,
    }
    payload, content_type = multipart(
        {"metadata": json.dumps(metadata)}, "file", jar.name, jar.read_bytes()
    )
    url = f"{base_url.rstrip('/')}/projects/{project_id}/upload-file"
    request = urllib.request.Request(
        url,
        data=payload,
        method="POST",
        headers={
            "X-Api-Token": token,
            "Content-Type": content_type,
            "User-Agent": "westernbear/celerant-boombox-release-script/1.0",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=180) as response:
            body = response.read().decode("utf-8")
            return json.loads(body) if body else {}
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")
        raise SystemExit(f"CurseForge API upload failed ({error.code}): {detail}") from error


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--project-id", default=os.environ.get("CURSEFORGE_PROJECT_ID", "").strip(),
                        help="CurseForge project ID (required; must exist)")
    parser.add_argument("--release-type", default="release", choices=["release", "beta", "alpha"])
    parser.add_argument("--base-url", default=os.environ.get("CURSEFORGE_BASE_URL", DEFAULT_BASE))
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    version = read_version()
    changelog = read_changelog(version)
    jars = jar_paths(version)
    missing = [str(path.relative_to(ROOT)) for path in jars.values() if not path.is_file()]

    if args.dry_run:
        print(f"CurseForge publish plan for Celerant Boombox {version}")
        print(f"  project id: {args.project_id or '(required; create the project on authors.curseforge.com first)'}")
        print(f"  release type: {args.release_type}, game versions: [Client, {GAME_VERSION}, Fabric/NeoForge]")
        print(f"  changelog: {len(changelog)} chars")
        for loader, path in jars.items():
            state = "found" if path.is_file() else "MISSING (run gradle build first)"
            print(f"  {loader}: {path.relative_to(ROOT)} [{state}]")
        if missing:
            raise SystemExit("Missing files: " + ", ".join(missing))
        print("Dry run OK (no API calls made)")
        return

    token = os.environ.get("CURSEFORGE_API_TOKEN", "").strip()
    if not token:
        raise SystemExit(
            "CURSEFORGE_API_TOKEN is not set. Generate an Author API token at "
            "https://authors.curseforge.com/#/settings/api-tokens"
        )
    if not args.project_id:
        raise SystemExit(
            "--project-id (or CURSEFORGE_PROJECT_ID) is required. CurseForge's API cannot create projects; "
            "create one at https://authors.curseforge.com/ first."
        )
    if missing:
        raise SystemExit("Missing files (build first): " + ", ".join(missing))

    for loader, jar in jars.items():
        result = upload_file(args.base_url, token, args.project_id, version, loader, jar,
                             changelog, args.release_type)
        print(f"Uploaded {loader} {version} to CurseForge project {args.project_id}: file id {result.get('id')}")
    print(f"Project page: https://www.curseforge.com/minecraft/mc-mods/{args.project_id}")
    print("CurseForge moderators review new projects/files before they appear publicly.")


if __name__ == "__main__":
    main()
