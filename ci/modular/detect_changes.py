#!/usr/bin/env python3
"""Compare the complete unpublished file set against the latest successful release."""
import fnmatch
import json
import os
import pathlib
import subprocess
import urllib.request


def sh(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def fetch_json(url):
    request = urllib.request.Request(url, headers={
        "User-Agent": "POSTLAIN-Build-Intelligence/1",
        "Accept": "application/vnd.github+json",
    })
    with urllib.request.urlopen(request, timeout=15) as response:
        return json.load(response)


APK = [
    "kl7-gpu-system-app/**", "platform/core/**", "platform/experience/**",
    "design-system/**", "appicon/**",
    ".github/workflows/postlain-build.yml",
]
DRIVER = [
    "meson.build", "meson.options", "src/**", "include/**", "subprojects/**",
    "ci/gpu/**", "ci/modular/package_module.py", ".github/actions/postlain-panvk/**",
    ".github/workflows/postlain-build.yml",
]
ANALYZER = [
    "tools/postlain_analyzer/**", "tests/test_postlain_analyzer.py",
    "ci/modular/analyzer_rules.json",
    "ci/modular/package_module.py",
    ".github/workflows/postlain-build.yml",
]
LOCALE_PREFIX = "kl7-gpu-system-app/app/src/main/assets/lingua/"
LINGUA_CORE = ["ci/modular/compose_locale.py", "ci/modular/package_module.py",
               ".github/workflows/postlain-build.yml"]
THEME = ["ci/modular/theme_postlain.json", "ci/modular/package_module.py",
         ".github/workflows/postlain-build.yml"]


def matching(paths, patterns):
    return any(fnmatch.fnmatch(path, pattern) for path in paths for pattern in patterns)


def last_apk_commit():
    url = "https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/release"
    try:
        release = fetch_json(url)
        result = release.get("commit", "")
        if len(result) == 40 and all(ch in "0123456789abcdef" for ch in result):
            sh("merge-base", "--is-ancestor", result, "HEAD")
            return result
    except Exception as error:
        print(f"APK baseline unavailable: {type(error).__name__}")
    return None


def last_module_commit():
    url = "https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/manifest"
    try:
        manifest = fetch_json(url)
        if manifest.get("purpose") != "postlain-modules-v1":
            raise ValueError("wrong module envelope")
        import base64
        content = json.loads(base64.b64decode(manifest["payload"]))
        result = content.get("commit", "")
        if len(result) == 40 and all(ch in "0123456789abcdef" for ch in result):
            sh("merge-base", "--is-ancestor", result, "HEAD")
            return result
    except Exception as error:
        print(f"Module baseline unavailable: {type(error).__name__}")
    return None


def changed(base):
    if not base:
        return ["UNPUBLISHED_FIRST_RUN"]
    return [p for p in sh("diff", "--name-only", base, "HEAD").splitlines() if p]


def main():
    event = os.environ.get("GITHUB_EVENT_NAME", "push")
    apk_base = last_apk_commit()
    module_base = last_module_commit()
    apk_files = changed(apk_base)
    module_files = changed(module_base)
    force = event == "workflow_dispatch" or os.environ.get("GITHUB_REF", "").startswith("refs/tags/v")
    apk_paths = [p for p in apk_files
                 if not p.startswith("kl7-gpu-system-app/app/src/main/assets/lingua/")]
    apk = force or not apk_base or matching(apk_paths, APK)
    driver = force or not module_base or matching(module_files, DRIVER)
    analyzer = force or not module_base or matching(module_files, ANALYZER)
    rebuild_locales = force or not module_base or matching(module_files, LINGUA_CORE)
    locales = (["en", "vi"] if rebuild_locales else
               [tag for tag in ("en", "vi")
                if any(p in module_files for p in (
                    LOCALE_PREFIX + tag + ".json",
                    LOCALE_PREFIX + "system/" + tag + ".json"))])
    lingua = bool(locales)
    theme = force or not module_base or matching(module_files, THEME)
    if event == "pull_request":
        # A pull request never publishes, but still exercises the platform contracts.
        apk = True
    plan = {"apk": apk, "driver": driver, "analyzer": analyzer,
            "lingua": lingua, "theme": theme, "locales": locales}
    print("APK baseline:", apk_base, "Module baseline:", module_base)
    print("APK source changes:", apk_files[:80])
    print("Module source changes:", module_files[:80])
    print("Plan:", plan)
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as file:
            for name, enabled in plan.items():
                value = str(enabled).lower() if isinstance(enabled, bool) else json.dumps(enabled, separators=(",", ":"))
                file.write(f"{name}={value}\n")


if __name__ == "__main__":
    main()
