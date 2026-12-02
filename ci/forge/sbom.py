#!/usr/bin/env python3
"""SPDX 2.3 inventory of resolved Android Gradle Maven coordinates.

This inventory covers Gradle debugRuntimeClasspath, not native ELF transitive libraries.
"""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re

COORD = re.compile(r"([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+)")
LINE = re.compile(r"^\s*(?:[|+\\ ]*)[+\\]---\s+")
HEX = re.compile(r"^[a-f0-9]{40}$")


def dependencies(log):
    parsed = {}
    for line in log.splitlines():
        if not LINE.match(line):
            continue
        m = COORD.search(line)
        if not m:
            continue
        group, artifact, version = m.groups()
        if " -> " in line:
            selected = line.rsplit(" -> ", 1)[-1].strip().split()[0]
            if re.fullmatch(r"[A-Za-z0-9_.-]+", selected):
                version = selected
        if version not in ("unspecified",):
            parsed[(group, artifact)] = version
    return sorted((group, artifact, version)
                  for (group, artifact), version in parsed.items())


def spdx(deps, commit, version):
    if not deps:
        raise ValueError("empty Gradle dependency inventory")
    if not HEX.fullmatch(commit):
        raise ValueError("invalid commit")
    packages = [{
        "SPDXID": "SPDXRef-Package-Postlain",
        "name": "POSTLAIN-Console",
        "versionInfo": version,
        "downloadLocation": "NOASSERTION",
        "filesAnalyzed": False,
        "licenseConcluded": "NOASSERTION",
        "licenseDeclared": "NOASSERTION",
        "copyrightText": "NOASSERTION",
    }]
    relationships = [{"spdxElementId": "SPDXRef-DOCUMENT", "relatedSpdxElement": "SPDXRef-Package-Postlain", "relationshipType": "DESCRIBES"}]
    for index, (group, name, ver) in enumerate(deps, 1):
        ident = f"SPDXRef-Package-Gradle-{index}"
        packages.append({
            "SPDXID": ident, "name": group + ":" + name, "versionInfo": ver,
            "downloadLocation": "NOASSERTION", "filesAnalyzed": False,
            "licenseConcluded": "NOASSERTION", "licenseDeclared": "NOASSERTION",
            "copyrightText": "NOASSERTION",
            "externalRefs": [{"referenceCategory": "PACKAGE-MANAGER",
                              "referenceType": "purl",
                              "referenceLocator": f"pkg:maven/{group}/{name}@{ver}"}],
        })
        relationships.append({"spdxElementId": "SPDXRef-Package-Postlain",
                              "relatedSpdxElement": ident, "relationshipType": "DEPENDS_ON"})
    return {
        "spdxVersion": "SPDX-2.3",
        "dataLicense": "CC0-1.0",
        "SPDXID": "SPDXRef-DOCUMENT",
        "name": "POSTLAIN-Console-Android-debugRuntimeClasspath",
        "documentNamespace": "https://github.com/postlainmusic/postlain_launcher/spdx/" + commit,
        "creationInfo": {
            "created": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "creators": ["Tool: POSTLAIN-FORGE-2.0"],
        },
        "packages": packages, "relationships": relationships,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    deps = dependencies(Path(args.input).read_text(encoding="utf-8"))
    document = spdx(deps, os.environ["GITHUB_SHA"], os.environ["APP_VERSION_NAME"])
    dest = Path(args.output)
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(json.dumps(document, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print("FORGE SPDX Gradle runtime dependencies:", len(deps))


if __name__ == "__main__":
    main()
