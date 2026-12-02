#!/usr/bin/env python3
"""Read-only first-party Android module topology and change impact."""
import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def dependency_graph(modules):
    visited, order = {}, []
    def visit(name):
        if name not in modules:
            raise ValueError("Unknown dependency: " + name)
        if visited.get(name) == 1:
            raise ValueError("Dependency cycle: " + name)
        if visited.get(name) == 2:
            return
        visited[name] = 1
        for dependency in modules[name]["depends_on"]:
            visit(dependency)
        visited[name] = 2
        order.append(name)
    for name in sorted(modules):
        visit(name)
    reverse = {name: [] for name in modules}
    for name, info in modules.items():
        for dependency in info["depends_on"]:
            reverse[dependency].append(name)
    return order, {name: sorted(value) for name, value in reverse.items()}


def impacted_modules(modules, changed_paths):
    """Reverse impact from actual platform and Gradle module dependencies."""
    _, reverse = dependency_graph(modules)
    paths = tuple(changed_paths)
    if any(path in (
        "kl7-gpu-system-app/build.gradle.kts",
        "kl7-gpu-system-app/settings.gradle.kts",
        "kl7-gpu-system-app/gradle.properties",
    ) for path in paths):
        return sorted(modules)

    changed_platforms = {
        name for name, prefix in (
            ("platform-core", "platform/core/"),
            ("platform-experience", "platform/experience/"),
            ("platform-kmp-core", "platform/kmp-core/"),
        )
        if any(path.startswith(prefix) for path in paths)
    }
    # The two JVM bridge projects depend on the portable KMP artifact.
    if "platform-kmp-core" in changed_platforms:
        changed_platforms.update(("platform-core", "platform-experience"))

    impacted = {
        name for name, item in modules.items()
        if any(path.startswith("kl7-gpu-system-app/modules/" + name + "/")
               for path in paths)
        or bool(changed_platforms.intersection(item.get("platform_deps", ())))
    }
    queue = list(impacted)
    while queue:
        for dependent in reverse[queue.pop()]:
            if dependent not in impacted:
                impacted.add(dependent)
                queue.append(dependent)
    return sorted(impacted)

def analyze():
    modules = {}
    for gradle in sorted((ROOT / "kl7-gpu-system-app/modules").glob("*/build.gradle.kts")):
        name = gradle.parent.name
        deps = sorted(set(re.findall(r'project\(\":modules:([a-z0-9-]+)\"\)',
                                     gradle.read_text(encoding="utf-8"))))
        platforms = sorted(set(re.findall(r'project\(\":(platform-(?:core|experience|kmp-core))\"\)',
                                          gradle.read_text(encoding="utf-8"))))
        modules[name] = {"depends_on": deps, "platform_deps": platforms,
                         "java_sources": len(list((gradle.parent / "src").rglob("*.java")))}
    order, reverse = dependency_graph(modules)
    return {"schema": 2, "evidence": "static_only", "active_product": "android",
            "workflow_files": sorted(p.name for p in (ROOT / ".github/workflows").glob("*.yml")),
            "module_count": len(modules), "dependency_order": order,
            "reverse_dependencies": reverse, "modules": modules,
            "diagnostic_index": "diagnostics/reports/latest.json"}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--out")
    parser.add_argument("--changed", nargs="*", default=[])
    args = parser.parse_args()
    result = analyze()
    if args.changed:
        result["changed_paths"] = args.changed
        result["impacted_modules"] = impacted_modules(result["modules"], args.changed)
    if args.out:
        out = Path(args.out)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print("POSTLAIN graph PASS", result["module_count"], "modules; impacted:",
          result.get("impacted_modules", "not requested"))
