#!/usr/bin/env python3
"""Syncs all supported devices from examples/ into launcher/companion/devices/.

Generates launcher/companion/devices/devices/<id>.json for every folder in examples/,
and rebuilds launcher/companion/devices/index.json with the full list and SHA-256 hashes.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
EXAMPLES = ROOT / "examples"
DEVICES_DIR = ROOT / "launcher/companion/devices/devices"
INDEX_PATH = ROOT / "launcher/companion/devices/index.json"
MATCH_DIR = ROOT / "launcher/companion/devices/match"

CLEAN_COMMIT = "d91ee8b08864e39164218bc880ddebe323ac41c1"
PACKAGE_RE = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$")


def get_sdk_from_os(os_str):
    if not os_str:
        return None
    s = os_str.lower()
    m = re.search(r"android\s*(?:tv)?\s*(\d+)", s)
    if m:
        v = int(m.group(1))
        mapping = {7: 24, 8: 26, 9: 28, 10: 29, 11: 30, 12: 31, 13: 33, 14: 34, 15: 35, 16: 36}
        return mapping.get(v, None)
    m = re.search(r"google\s*tv\s*(\d+)", s)
    if m:
        v = int(m.group(1))
        mapping = {11: 30, 12: 31, 14: 34, 15: 35}
        return mapping.get(v, 34 if v >= 14 else None)
    m = re.search(r"fire\s*os\s*(\d+)", s)
    if m:
        v = int(m.group(1))
        mapping = {5: 22, 6: 25, 7: 28, 8: 30}
        return mapping.get(v, None)
    return None


def parse_debloat(path):
    text = path.read_text(encoding="utf-8-sig", errors="replace")
    lines = text.splitlines()

    launcher = None
    build = None

    for line in lines[:25]:
        l_lower = line.lower()
        if "stock launcher:" in l_lower:
            parts = line.split(":", 1)[1].strip().split()
            if parts and PACKAGE_RE.match(parts[0]):
                launcher = parts[0]
        m_build = re.search(r"(?:build|firmware)\s+([A-Za-z0-9._-]+)", line, re.I)
        if m_build and not build:
            cand = m_build.group(1)
            if cand.lower() not in ["family", "the", "android", "version", "and", "is"]:
                build = cand

    groups = []
    current_title = "Debloat"
    current_pkgs = []

    ignore_starts = [
        "apply:", "undo:", "tested on", "same ", "everything is",
        "already disabled", "kept on", "the apex", "quirks", "note",
        "1.", "2.", "3.", "http",
    ]

    for line in lines:
        raw_line = line.strip()
        if not raw_line:
            continue

        if raw_line.startswith("#"):
            comment = raw_line.lstrip("#").strip()
            # check if this is a commented out package: "# com.foo.bar # note"
            c_body, _, c_note = comment.partition("#")
            c_words = c_body.split()
            if len(c_words) == 1 and PACKAGE_RE.match(c_words[0]):
                pkg_item = {"pkg": c_words[0], "optional": True}
                if c_note.strip():
                    pkg_item["note"] = c_note.strip()
                current_pkgs.append(pkg_item)
                continue

            if any(comment.lower().startswith(x) for x in ignore_starts):
                continue

            if len(comment) < 140 and not comment.endswith("."):
                if current_pkgs:
                    groups.append({"title": current_title, "packages": current_pkgs})
                    current_pkgs = []
                current_title = comment
            continue

        # Active package line
        body, _, note = raw_line.partition("#")
        pkg = body.strip()
        note = note.strip()
        if PACKAGE_RE.match(pkg):
            pkg_item = {"pkg": pkg}
            if note:
                pkg_item["note"] = note
            current_pkgs.append(pkg_item)
            if not launcher:
                if "launcherx" in pkg:
                    launcher = "com.google.android.apps.tv.launcherx"
                elif "tvlauncher" in pkg:
                    launcher = "com.google.android.tvlauncher"

    if current_pkgs:
        groups.append({"title": current_title, "packages": current_pkgs})

    return groups, launcher, build


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--commit", default=CLEAN_COMMIT, help="Upstream Gathin23/cleanyourtv commit SHA")
    parser.add_argument("--refresh-ids", help="Path to newline-separated device IDs whose debloat.txt changed")
    args = parser.parse_args()

    commit_sha = args.commit.strip()
    refresh_ids = set()
    if args.refresh_ids:
        refresh_ids = {
            line.strip()
            for line in Path(args.refresh_ids).read_text(encoding="utf-8").splitlines()
            if line.strip()
        }

    DEVICES_DIR.mkdir(parents=True, exist_ok=True)

    # Read existing index to preserve lists, logos, and any custom metadata
    existing_index = {}
    if INDEX_PATH.is_file():
        try:
            existing_index = json.loads(INDEX_PATH.read_text(encoding="utf-8"))
        except Exception as e:
            print(f"Warning: could not read {INDEX_PATH}: {e}", file=sys.stderr)

    existing_devices_meta = {}
    for d in existing_index.get("devices", []):
        existing_devices_meta[d["id"]] = d

    # Collect all example folders
    folders = sorted(p for p in EXAMPLES.iterdir() if p.is_dir())
    print(f"Found {len(folders)} device folders in examples/")

    new_device_entries = []
    generated_count = 0
    refreshed_count = 0

    for folder in folders:
        device_id = folder.name
        debloat_path = folder / "debloat.txt"
        tv_json_path = folder / "tv.json"

        if not debloat_path.is_file():
            print(f"Skipping {device_id}: no debloat.txt")
            continue

        tv_info = {}
        if tv_json_path.is_file():
            try:
                tv_info = json.loads(tv_json_path.read_text(encoding="utf-8"))
            except Exception:
                pass

        device_file_path = DEVICES_DIR / f"{device_id}.json"
        existing_data = None
        if device_file_path.is_file():
            try:
                existing_data = json.loads(device_file_path.read_text(encoding="utf-8"))
            except Exception:
                pass

        if existing_data and device_id not in refresh_ids:
            # Preserve existing device json when debloat.txt is unchanged
            data = existing_data
            name = data.get("name") or tv_info.get("tv") or device_id
            sdk = data.get("tested", {}).get("sdk") if isinstance(data.get("tested"), dict) else None
        else:
            # Generate from scratch or refresh changed debloat.txt while preserving keep/name
            raw_tv = tv_info.get("tv", device_id)
            clean_name = raw_tv.split("(")[0].strip().rstrip(",")
            if not clean_name:
                clean_name = raw_tv
            name = (existing_data.get("name") if existing_data else None) or clean_name

            os_str = tv_info.get("os", "")
            existing_tested = existing_data.get("tested", {}) if isinstance(existing_data, dict) else {}
            if not isinstance(existing_tested, dict):
                existing_tested = {}
            sdk = get_sdk_from_os(os_str)
            if sdk is None:
                sdk = existing_tested.get("sdk")

            groups, launcher, build = parse_debloat(debloat_path)
            if launcher is None and existing_data:
                launcher = existing_data.get("launcher")
            if build is None:
                build = existing_tested.get("build")

            # Fire TV launcher is null
            if "fire" in device_id.lower() or "fire os" in os_str.lower():
                launcher = None

            keep = existing_data.get("keep", []) if isinstance(existing_data, dict) else []
            data = {
                "schema": 1,
                "id": device_id,
                "name": name,
                "tested": {
                    "os": os_str or existing_tested.get("os") or None,
                    "sdk": sdk,
                    "build": build,
                },
                "launcher": launcher,
                "keep": keep,
                "groups": groups,
                "source": {
                    "repo": "Gathin23/cleanyourtv",
                    "path": f"examples/{device_id}/debloat.txt",
                    "commit": commit_sha,
                },
            }
            device_file_path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
            if existing_data:
                refreshed_count += 1
            else:
                generated_count += 1

        # Compute SHA-256
        sha = hashlib.sha256(device_file_path.read_bytes()).hexdigest()

        # Check match rule if exists
        match_rule = None
        if device_id in existing_devices_meta and existing_devices_meta[device_id].get("match"):
            match_rule = existing_devices_meta[device_id]["match"]
        else:
            match_file = MATCH_DIR / f"{device_id}.json"
            if match_file.is_file():
                try:
                    match_rule = json.loads(match_file.read_text(encoding="utf-8"))
                except Exception:
                    pass

        new_device_entries.append({
            "id": device_id,
            "name": name,
            "match": match_rule,
            "sdk": sdk,
            "file": f"devices/{device_id}.json",
            "sha256": sha,
        })

    # Sort devices alphabetically by name (case insensitive)
    new_device_entries.sort(key=lambda d: d["name"].lower())

    index_data = {
        "schema": 1,
        "source": {
            "repo": "Gathin23/cleanyourtv",
            "commit": commit_sha,
        },
        "devices": new_device_entries,
        "lists": existing_index.get("lists", {}),
        "logos": existing_index.get("logos", {}),
    }

    INDEX_PATH.write_text(json.dumps(index_data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(
        f"Successfully synced {len(new_device_entries)} devices "
        f"({generated_count} new, {refreshed_count} refreshed) and updated {INDEX_PATH}"
    )


if __name__ == "__main__":
    main()
