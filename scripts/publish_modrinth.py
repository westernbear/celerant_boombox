"""Publish Celerant Boombox to Modrinth (project create + Fabric/NeoForge versions).

Requires a Modrinth personal access token with the `PROJECT_CREATE`, `PROJECT_WRITE`
and `VERSION_CREATE` scopes (for a brand-new project) or `PROJECT_WRITE` + `VERSION_CREATE`
(for an existing project):

    set MODRINTH_TOKEN=...            # Windows cmd
    $env:MODRINTH_TOKEN = "..."       # PowerShell
    export MODRINTH_TOKEN=...         # bash

Usage:
    python scripts/publish_modrinth.py --dry-run
    python scripts/publish_modrinth.py                    # creates project + uploads versions
    python scripts/publish_modrinth.py --project-id ID    # uploads versions to existing project
    python scripts/publish_modrinth.py --project-id ID --submit

Build the jars first (or use the "Publish to Modrinth" GitHub Actions workflow, which does):
    ./gradlew :common:test :fabric:build :neoforge:build
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
API = "https://api.modrinth.com/v2"
GAME_VERSION = "26.3"
PROJECT_TYPE = "mod"
SLUG = "celerant-boombox"
TITLE = "Celerant Boombox"
SUMMARY = (
    "Direct a music video in Minecraft: cameras, VRM acting, beat hits, and slow motion on one timeline, "
    "exported as MP4. Addon for Celerant."
)
SOURCE_URL = "https://github.com/westernbear/celerant_boombox"
ISSUES_URL = "https://github.com/westernbear/celerant_boombox/issues"
WIKI_URL = "https://github.com/westernbear/celerant_boombox#readme"
RAW_BASE = "https://raw.githubusercontent.com/westernbear/celerant_boombox/master/"
SUPPORTED_ENVIRONMENT = "client_only"


def read_version() -> str:
    text = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    match = re.search(r"^\s*mod_version\s*=\s*(\S+)", text, re.MULTILINE)
    if not match:
        raise SystemExit("Could not read mod_version from gradle.properties")
    return match.group(1).strip()


def read_body() -> str:
    text = (ROOT / "docs" / "publishing" / "modrinth.md").read_text(encoding="utf-8")
    match = re.search(r"```markdown\n(.*?)\n```", text, re.DOTALL)
    if not match:
        raise SystemExit("Could not find the markdown description block in docs/publishing/modrinth.md")
    body = match.group(1).strip()
    # Relative repo image paths are not resolvable on Modrinth; use raw GitHub URLs.
    body = re.sub(r"\]\((docs/[^)]+)\)", lambda m: "](" + RAW_BASE + m.group(1) + ")", body)
    return body


def read_changelog(version: str) -> str:
    text = (ROOT / "CHANGELOG.md").read_text(encoding="utf-8")
    escaped = re.escape(version)
    match = re.search(rf"## \[{escaped}\][^\n]*\n(.*?)(?=\n## |\Z)", text, re.DOTALL)
    if not match:
        return f"Celerant Boombox {version}"
    content = match.group(1).strip()
    # Drop link reference definitions at the bottom of the file if captured.
    content = re.split(r"\n\[[^\]]+\]:\s", content)[0].strip()
    return content or f"Celerant Boombox {version}"


def jar_paths(version: str) -> dict[str, Path]:
    return {
        "fabric": ROOT / "fabric" / "build" / "libs" / f"celerant_boombox-fabric-{version}.jar",
        "neoforge": ROOT / "neoforge" / "build" / "libs" / f"celerant_boombox-neoforge-{version}.jar",
    }


def multipart(fields: dict[str, str], files: dict[str, tuple[str, bytes, str]]) -> tuple[bytes, str]:
    boundary = "----Boombox" + uuid.uuid4().hex
    buffer = bytearray()
    for name, value in fields.items():
        buffer += f"--{boundary}\r\n".encode()
        buffer += f'Content-Disposition: form-data; name="{name}"\r\n\r\n'.encode()
        buffer += str(value).encode("utf-8")
        buffer += b"\r\n"
    for name, (filename, content, content_type) in files.items():
        buffer += f"--{boundary}\r\n".encode()
        buffer += (
            f'Content-Disposition: form-data; name="{name}"; filename="{filename}"\r\n'
            f"Content-Type: {content_type}\r\n\r\n"
        ).encode()
        buffer += content
        buffer += b"\r\n"
    buffer += f"--{boundary}--\r\n".encode()
    return bytes(buffer), f"multipart/form-data; boundary={boundary}"


def request_json(method: str, path: str, token: str, body: bytes | None = None,
                 content_type: str | None = None) -> dict:
    url = API + path
    headers = {"Authorization": token, "User-Agent": "celerant-boombox-release-script/1.0"}
    if content_type:
        headers["Content-Type"] = content_type
    request = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            payload = response.read().decode("utf-8")
            return json.loads(payload) if payload else {}
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")
        raise SystemExit(f"Modrinth API {method} {path} failed ({error.code}): {detail}") from error


def create_project(token: str, version: str, body: str, icon: Path) -> str:
    data = {
        "slug": SLUG,
        "title": TITLE,
        "description": SUMMARY,
        "body": body,
        "categories": ["utility"],
        "additional_categories": [],
        "is_draft": True,
        "client_side": "required",
        "server_side": "unsupported",
        "project_type": PROJECT_TYPE,
        "initial_versions": [],
        "license_id": "AGPL-3.0-only",
        "issues_url": ISSUES_URL,
        "source_url": SOURCE_URL,
        "wiki_url": WIKI_URL,
    }
    fields = {"data": json.dumps(data)}
    files = {"icon": (icon.name, icon.read_bytes(), "image/png")}
    payload, content_type = multipart(fields, files)
    project = request_json("POST", "/project", token, payload, content_type)
    print(f"Created Modrinth project {project.get('id')} ({project.get('slug')})")
    return project["id"]


def upload_version(token: str, project_id: str, version: str, loader: str, jar: Path,
                   changelog: str) -> None:
    data = {
        "name": f"Celerant Boombox {version} ({loader})",
        "version_number": version,
        "changelog": changelog,
        "dependencies": [],
        "game_versions": [GAME_VERSION],
        "version_type": "release",
        "loaders": [loader],
        "project_id": project_id,
        "environment": SUPPORTED_ENVIRONMENT,
        "featured": loader == "fabric",
        "file_parts": ["file"],
        "primary_file": "file",
    }
    fields = {"data": json.dumps(data)}
    files = {"file": (jar.name, jar.read_bytes(), "application/java-archive")}
    payload, content_type = multipart(fields, files)
    result = request_json("POST", "/version", token, payload, content_type)
    print(f"Uploaded {loader} version {version}: {result.get('id')}")
    print(f"  file: {result.get('files', [{}])[0].get('filename', jar.name)}")


GALLERY = [
    ("media/night-shift.webp", "Night Shift",
     "A drift-phonk film recorded and exported inside Minecraft with Boombox.", True),
    ("media/hits.webp", "Hit the beat",
     "The same shots without and with hits on the beat.", False),
    ("media/bullet-time.webp", "Stop the world, not the camera",
     "World speed keys hold the rain in the air while the camera moves on.", False),
    ("media/vr-take.jpg", "Act it out in VR",
     "Left: the headset watches a recorded take. Right: the film camera on the desktop.", False),
    ("media/editor.webp", "The film on the timeline",
     "Scrubbing through Night Shift in the timeline editor.", False),
    ("media/close-up.jpg", "Focus pulls and expressions",
     "A close-up from Night Shift.", False),
    ("media/drift.jpg", "Cameras that ride along",
     "A drift from Night Shift.", False),
    ("media/dance.jpg", "Dances as pose keys",
     "The avatar dances while the car circles around her.", False),
    ("media/tunnel.jpg", "Works with your ShaderPack",
     "The tunnel of Night Shift with Complementary Unbound.", False),
    ("gallery/01-timeline-camera.png", "Timeline editor & camera inspector",
     "Camera and expression tracks, scrubbable playhead, keyframe inspector and live world preview.", False),
    ("gallery/02-expression-inspector.png", "Expression key inspector",
     "VRM expression track with name/weight editing and clear keys.", False),
    ("gallery/03-project-browser.png", "Project browser",
     "Open saved projects from the in-editor browser.", False),
    ("gallery/04-playback-zoomed.png", "Zoomed timeline during playback preview",
     "Zoomed timeline with live camera preview during editor playback.", False),
    ("gallery/05-wide-end-key.png", "Wide end shot",
     "Wide camera view with the final keyframe selected.", False),
    ("gallery/06-avatar-preview-wave.png", "Live preview with the loaded Shino VRM avatar",
     "Boombox playback preview driving the CC0 Sendagaya Shino VRM avatar with expression and pose tracks.", False),
]


def update_project(token: str, project_id: str, body: str) -> None:
    payload = json.dumps({"body": body, "description": SUMMARY}).encode("utf-8")
    try:
        request_json("PATCH", f"/project/{project_id}", token, payload, "application/json")
        print(f"Updated Modrinth project {project_id} body/summary")
    except SystemExit as error:
        print(f"  warning: could not update project body ({error}); continuing with version upload")


def upload_gallery(token: str, project_id: str) -> None:
    # Replace the gallery images this script owns; leave unrelated user uploads alone.
    managed_titles = {title for _, title, _, _ in GALLERY}
    try:
        project = request_json("GET", f"/project/{project_id}", token)
        existing = project.get("gallery", []) if isinstance(project, dict) else []
    except SystemExit:
        existing = []
    if isinstance(existing, list):
        for image in existing:
            if isinstance(image, dict) and image.get("title") in managed_titles and image.get("url"):
                try:
                    query = urllib.parse.urlencode({"url": image["url"]})
                    request_json("DELETE", f"/project/{project_id}/gallery?{query}", token)
                    print(f"  removed previous gallery image: {image.get('title')}")
                except SystemExit as error:
                    print(f"  warning: could not remove gallery image {image.get('title')}: {error}")
    for ordering, (filename, title, description, featured) in enumerate(GALLERY, start=1):
        path = ROOT / "docs" / filename
        if not path.is_file():
            print(f"  gallery image missing, skipped: {filename}")
            continue
        query = urllib.parse.urlencode({
            "ext": path.suffix[1:],
            "featured": str(featured).lower(),
            "title": title,
            "description": description,
            "ordering": ordering,
        })
        request_json("POST", f"/project/{project_id}/gallery?{query}", token,
                     path.read_bytes(), "image/jpeg" if path.suffix == ".jpg" else "image/" + path.suffix[1:])
        print(f"  uploaded gallery image {filename}")


def submit_project(token: str, project_id: str) -> None:
    payload = json.dumps({"requested_status": "approved"}).encode("utf-8")
    request_json("PATCH", f"/project/{project_id}", token, payload, "application/json")
    print("Requested Modrinth review/publish for the project")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--project-id", default=os.environ.get("MODRINTH_PROJECT_ID", "").strip(),
                        help="Existing Modrinth project ID/slug (omit to create celerant-boombox)")
    parser.add_argument("--submit", action="store_true",
                        help="Request review/publish after creating a new project or uploading versions")
    parser.add_argument("--dry-run", action="store_true",
                        help="Validate metadata/files and print the plan without calling the API")
    args = parser.parse_args()

    version = read_version()
    body = read_body()
    changelog = read_changelog(version)
    jars = jar_paths(version)
    icon = ROOT / "common" / "src" / "main" / "resources" / "assets" / "celerant_boombox" / "icon.png"

    missing = [str(path.relative_to(ROOT)) for path in jars.values() if not path.is_file()]
    if not icon.is_file():
        missing.append(str(icon.relative_to(ROOT)))
    if len(SUMMARY) > 256:
        raise SystemExit(f"Modrinth summary is {len(SUMMARY)} chars (max 256)")

    if args.dry_run:
        print(f"Modrinth publish plan for Celerant Boombox {version}")
        print(f"  project: {args.project_id or SLUG + ' (will be created)'}")
        print(f"  game version: {GAME_VERSION}, environment: {SUPPORTED_ENVIRONMENT}")
        print(f"  summary ({len(SUMMARY)} chars): {SUMMARY}")
        print(f"  body: {len(body)} chars, changelog: {len(changelog)} chars")
        print("  gallery: " + ", ".join(name for name, *_ in GALLERY))
        for loader, path in jars.items():
            state = "found" if path.is_file() else "MISSING (run gradle build first)"
            print(f"  {loader}: {path.relative_to(ROOT)} [{state}]")
        print(f"  icon: {icon.relative_to(ROOT)} [{'found' if icon.is_file() else 'MISSING'}]")
        if missing:
            raise SystemExit("Missing files: " + ", ".join(missing))
        if not args.project_id:
            print("  note: no --project-id given, so a new project would be created")
        print("Dry run OK (no API calls made)")
        return

    token = os.environ.get("MODRINTH_TOKEN", "").strip()
    if not token:
        raise SystemExit(
            "MODRINTH_TOKEN is not set. Create a Modrinth personal access token with "
            "PROJECT_CREATE + VERSION_CREATE scopes and pass it via the MODRINTH_TOKEN environment variable."
        )
    if missing:
        raise SystemExit("Missing files (build first): " + ", ".join(missing))

    project_id = args.project_id.strip()
    created = False
    if not project_id:
        project_id = create_project(token, version, body, icon)
        created = True

    if not created:
        update_project(token, project_id, body)

    for loader, jar in jars.items():
        upload_version(token, project_id, version, loader, jar, changelog)

    upload_gallery(token, project_id)

    if args.submit or created:
        submit_project(token, project_id)

    print("Done. Project page: https://modrinth.com/mod/" + project_id)
    print("Next: add a YouTube/showcase clip in the Modrinth dashboard if available.")


if __name__ == "__main__":
    main()
