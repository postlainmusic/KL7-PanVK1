"""Route the single POSTLAIN workflow without running unrelated builds."""

import json
import os
import re
import subprocess
from pathlib import Path


WORKFLOW = ".github/workflows/postlain-windows-poc.yml"
ROUTER = "ci/workflow_targets.py"
PATTERNS = {
    "android": (
        "kl7-gpu-system-app/**", "appicon/**", "ci/**", "!ci/gpu/**", "!ci/platform/**",
        "!ci/build_windows_poc.ps1", "!ci/windows_icon.py", "!ci/verify_universal_platform.py",
        "!ci/verify_android_platform_bridge.py", "!ci/verify_cloud_platform_contracts.py",
        "platform/core/**", "platform/experience/**", "design-system/**", "docs/ota/**",
    ),
    "gpu": ("meson.build", "meson.options", "src/**", "include/**", "subprojects/**", "ci/gpu/**"),
    "pc": (
        "platform/core/**", "platform/experience/**", "platform/windows-poc/**", "design-system/**",
        "appicon/appicon.png", "ci/build_windows_poc.ps1", "ci/windows_icon.py", "ci/verify_ui_sync.py",
        "ci/platform/ExperienceLayoutContractTest.java", "kl7-gpu-system-app/app/src/main/res/raw/*.wav",
        "platform/windows-installer/**", "kl7-gpu-system-app/app/src/main/assets/lingua/**",
    ),
    "lingua": (
        "kl7-gpu-system-app/app/src/main/assets/lingua/**",
        "platform/core/src/main/java/com/postlain/kl7gpusystem/lingua/**",
        "kl7-gpu-system-app/app/src/main/res/xml/locale_config.xml",
        "kl7-gpu-system-app/app/src/main/AndroidManifest.xml",
        "kl7-gpu-system-app/modules/**/lingua/**", "ci/LinguaContractTest.java",
        "ci/LinguaPackContractTest.java", "ci/test_lingua_worker.mjs", "ci/test_lingua_live.mjs",
        "cloudflare/lingua/**", "ci/lingua_validate.py", "ci/lingua_source_guard.py",
        "kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java",
        "kl7-gpu-system-app/modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.java",
    ),
    "audit": (
        "tools/platform_audit.py", "docs/platform/**", "kl7-gpu-system-app/settings.gradle.kts",
        "kl7-gpu-system-app/modules/**/build.gradle.kts", "kl7-gpu-system-app/app/build.gradle.kts",
        "kl7-gpu-system-app/app/src/main/AndroidManifest.xml",
    ),
    "ui": (
        "design-system/**", "platform/core/**", "platform/experience/**",
        "kl7-gpu-system-app/modules/core/**", "kl7-gpu-system-app/modules/library/**",
        "kl7-gpu-system-app/modules/home/**", "ci/platform/ExperienceLayoutContractTest.java",
        "appicon/**", "ci/verify_ui_sync.py",
    ),
    "architecture": (
        "platform/core/**", "platform/experience/**", "ci/platform/**", "ci/verify_universal_platform.py",
        "docs/platform/adr/**", "kl7-gpu-system-app/settings.gradle.kts",
        "kl7-gpu-system-app/modules/core/build.gradle.kts", "kl7-gpu-system-app/modules/ui/build.gradle.kts",
        "kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/corepro/AndroidUniversalPlatformHost.java",
        "kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/corepro/AndroidCoreProBridge.java",
        "kl7-gpu-system-app/modules/ui/src/main/java/com/postlain/kl7gpusystem/experience/**",
        "cloudflare/lingua/worker.mjs", "services/continuum-worker/src/index.js",
        "services/diagnostics-worker/src/index.js", "services/youtube-worker/src/index.js",
        "ci/verify_cloud_platform_contracts.py", "ci/verify_android_platform_bridge.py",
    ),
}


def matches(path, patterns):
    enabled = False
    for item in patterns:
        glob = item.removeprefix("!")
        expression = "".join(
            {"**/": "(?:.*/)?", "**": ".*", "*": "[^/]*"}.get(token, re.escape(token))
            for token in re.findall(r"\*\*/|\*\*|\*|[^*]+", glob)
        )
        if re.fullmatch(expression, path):
            enabled = not item.startswith("!")
    return enabled


def select(event, ref, target, paths):
    if event == "workflow_dispatch":
        if target == "ALL":
            return set(PATTERNS)
        return {
            "PC": {"pc", "ui", "architecture"},
            "ANDROID": {"android", "lingua", "audit", "ui", "architecture"},
            "GPU": {"gpu"},
        }[target]
    if event == "pull_request":
        result = {"ui"}
        if paths is None or any(matches(path, PATTERNS["lingua"]) for path in paths):
            result.add("lingua")
        return result
    if ref.startswith("refs/tags/v"):
        return {"android"}
    if paths is None or {WORKFLOW, ROUTER}.intersection(paths):
        return set(PATTERNS)
    return {key for key, patterns in PATTERNS.items() if any(matches(path, patterns) for path in paths)}


def changed_paths(event, ref, payload):
    if event == "workflow_dispatch" or ref.startswith("refs/tags/"):
        return []
    base = payload.get("before") if event == "push" else payload.get("pull_request", {}).get("base", {}).get("sha")
    if not base or not re.fullmatch(r"[0-9a-f]{40}", base) or base == "0" * 40:
        return None
    try:
        present = subprocess.run(["git", "cat-file", "-e", base + "^{commit}"], capture_output=True)
        if present.returncode:
            subprocess.run(["git", "fetch", "--no-tags", "--depth=1", "origin", base], check=True)
        diff = subprocess.check_output(["git", "diff", "--no-renames", "--name-only", "-z", base, "HEAD"])
    except subprocess.CalledProcessError:
        print("::warning::Unable to compare revisions. Running all eligible targets.")
        return None
    return diff.decode("utf-8", errors="surrogateescape").rstrip("\0").split("\0")


def main():
    event = os.environ["GITHUB_EVENT_NAME"]
    ref = os.environ["GITHUB_REF"]
    payload = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text(encoding="utf-8"))
    selected = select(event, ref, os.environ.get("POSTLAIN_TARGET"), changed_paths(event, ref, payload))
    matrix = [
        {"name": name, "driver_only": key == "gpu"}
        for key, name in (
            ("android", "(ANDROID) Build, verify and package APK"),
            ("gpu", "(GPU) Build, verify and package PanVK"),
        )
        if key in selected
    ]
    outputs = {key: "true" if key in selected else "false" for key in ("pc", "lingua", "audit", "ui", "architecture")}
    outputs["build"] = "true" if matrix else "false"
    outputs["matrix"] = json.dumps(matrix, separators=(",", ":"))
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        for key, value in outputs.items():
            print(f"{key}={value}", file=output)
    print("Selected POSTLAIN targets:", ", ".join(sorted(selected)) or "none")


if __name__ == "__main__":
    main()
