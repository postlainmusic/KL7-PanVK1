"""Dry-run-only R2 release retention planner. No Cloudflare credentials or deletion."""
from collections import defaultdict

def plan(objects, limit=12, protected_stable_count=2):
    if not isinstance(limit, int) or limit < protected_stable_count or protected_stable_count < 1:
        raise ValueError("Invalid retention policy")
    by_platform = defaultdict(list)
    keys = set()
    for entry in objects:
        if not isinstance(entry, dict) or not all(k in entry for k in ("platform", "key", "channel", "published_at")):
            raise ValueError("Incomplete retention entry")
        key = (entry["platform"], entry["key"])
        if key in keys or entry["channel"] not in ("stable", "beta", "nightly", "preview", "internal"):
            raise ValueError("Duplicate or unsupported retention entry")
        keys.add(key)
        by_platform[entry["platform"]].append(entry)
    result = {}
    for platform, entries in by_platform.items():
        ordered = sorted(entries, key=lambda e: (e["published_at"], e["key"]), reverse=True)
        stable = [e for e in ordered if e["channel"] == "stable"]
        locked = {e["key"] for e in stable[:protected_stable_count]}
        kept = set(locked)
        for e in ordered:
            if len(kept) == limit:
                break
            kept.add(e["key"])
        result[platform] = {
            "keep": [e["key"] for e in ordered if e["key"] in kept],
            "delete_candidates": [e["key"] for e in ordered if e["key"] not in kept],
            "protected_stable": [e["key"] for e in stable[:protected_stable_count]]
        }
    return result
