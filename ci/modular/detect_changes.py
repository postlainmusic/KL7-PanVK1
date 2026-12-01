#!/usr/bin/env python3
"""Plan independent builds from deployed versions; never publish on an unknown baseline."""
import fnmatch
import json
import os
import subprocess
import urllib.request


def sh(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def fetch_json(url):
    request = urllib.request.Request(url, headers={
        "User-Agent": "POSTLAIN-Build-Intelligence/2", "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(request, timeout=15) as response:
        return json.load(response)


APK = ["kl7-gpu-system-app/**", "platform/core/**", "platform/experience/**",
       "design-system/**", "appicon/**", ".github/workflows/postlain-build.yml"]
DRIVER = ["meson.build", "meson.options", "src/**", "include/**", "subprojects/**",
          "ci/gpu/**", "ci/modular/package_module.py", ".github/actions/postlain-panvk/**",
          ".github/workflows/postlain-build.yml"]
ANALYZER = ["tools/postlain_analyzer/**", "tests/test_postlain_analyzer.py",
            "ci/modular/analyzer_rules.json", "ci/modular/package_module.py",
            ".github/workflows/postlain-build.yml"]
LOCALE_PREFIX = "kl7-gpu-system-app/app/src/main/assets/lingua/"
LINGUA_CORE = ["ci/modular/compose_locale.py", "ci/modular/package_module.py",
               ".github/workflows/postlain-build.yml"]
THEME = ["ci/modular/theme_postlain.json", "ci/modular/package_module.py",
         ".github/workflows/postlain-build.yml"]


def matching(paths, patterns):
    return any(fnmatch.fnmatch(path, pattern) for path in paths for pattern in patterns)


def remote_commit(url, module=False):
    try:
        record = fetch_json(url)
        if module:
            import base64
            if record.get("purpose") != "postlain-modules-v1":
                raise ValueError("Unexpected module envelope")
            record = json.loads(base64.b64decode(record["payload"], validate=True))
        value = record.get("commit", "")
        if len(value) != 40 or any(c not in "0123456789abcdef" for c in value):
            raise ValueError("Invalid commit provenance")
        sh("merge-base", "--is-ancestor", value, "HEAD")
        return value
    except (OSError, ValueError, TypeError, KeyError, subprocess.CalledProcessError) as error:
        print("Remote baseline unavailable:", type(error).__name__)
        return None


def last_apk_commit():
    return remote_commit("https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/release")


def last_module_commit():
    return remote_commit("https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/manifest", True)


def local_parent():
    try:
        return sh("rev-parse", "HEAD^")
    except subprocess.CalledProcessError:
        return None


def changed(base):
    if not base:
        return ["UNPUBLISHED_FIRST_RUN"]
    return [path for path in sh("diff", "--name-only", base, "HEAD").splitlines() if path]


def classify(apk_files, module_files, apk_base, module_base, event="push", ref=""):
    force = event == "workflow_dispatch" or ref.startswith("refs/tags/v")
    initial = "UNPUBLISHED_FIRST_RUN"
    apk_files_without_locale = [p for p in apk_files if not p.startswith(LOCALE_PREFIX)]
    all_locales = force or initial in module_files or matching(module_files, LINGUA_CORE)
    locales = (["en", "vi"] if all_locales else
               [tag for tag in ("en", "vi") if
                LOCALE_PREFIX + tag + ".json" in module_files or
                LOCALE_PREFIX + "system/" + tag + ".json" in module_files])
    return {
        "apk": bool(force or event == "pull_request" or initial in apk_files or matching(apk_files_without_locale, APK)),
        "driver": bool(force or initial in module_files or matching(module_files, DRIVER)),
        "analyzer": bool(force or initial in module_files or matching(module_files, ANALYZER)),
        "lingua": bool(locales),
        "theme": bool(force or initial in module_files or matching(module_files, THEME)),
        "locales": locales,
        "apk_publish_ok": bool(apk_base),
        "module_publish_ok": bool(module_base),
    }


def main():
    apk_base, module_base = last_apk_commit(), last_module_commit()
    parent = local_parent()
    apk_files = changed(apk_base or parent)
    module_files = changed(module_base or parent)
    plan = classify(apk_files, module_files, apk_base, module_base,
                    os.environ.get("GITHUB_EVENT_NAME", "push"),
                    os.environ.get("GITHUB_REF", ""))
    print("APK release baseline:", apk_base, "module baseline:", module_base)
    print("Build-only Git parent:", parent if not (apk_base and module_base) else "not needed")
    print("APK changes:", apk_files[:80], "module changes:", module_files[:80], "plan:", plan)
    if not (apk_base and module_base):
        print("Absent release baseline means publication is blocked for that channel")
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as handle:
            for key, value in plan.items():
                text = str(value).lower() if isinstance(value, bool) else json.dumps(value, separators=(",", ":"))
                handle.write(f"{key}={text}\n")


if __name__ == "__main__":
    main()
