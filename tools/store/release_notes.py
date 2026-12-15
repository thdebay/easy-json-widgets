#!/usr/bin/env python3
"""Notes de version de toutes les langues de la fiche, au format JSON
attendu par `gplay release --release-notes` :
[{"language": "en-US", "text": "…"}, …]

Elles sont lues dans fastlane/metadata/android/<langue>/changelogs/<versionCode>.txt.
Sans argument, le versionCode est celui de app/build.gradle.kts.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
METADATA = ROOT / "fastlane/metadata/android"


def version_code():
    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    return re.search(r"versionCode\s*=\s*(\d+)", gradle).group(1)


def main():
    code = sys.argv[1] if len(sys.argv) > 1 else version_code()
    notes = []
    for locale in sorted(p for p in METADATA.iterdir() if p.is_dir()):
        path = locale / "changelogs" / f"{code}.txt"
        if not path.exists():
            sys.exit(f"Notes de version manquantes : {path.relative_to(ROOT)}")
        notes.append({"language": locale.name, "text": path.read_text(encoding="utf-8").strip()})
    print(json.dumps(notes, ensure_ascii=False))


if __name__ == "__main__":
    main()
