#!/usr/bin/env python3
"""Validate public-safe diagnostic metadata without manufacturing device acceptance."""
from datetime import datetime
import re

ISSUE_BASE = "https://github.com/postlainmusic/KL7-PanVK1/issues/"


def validate_index(index):
    if not isinstance(index, dict) or index.get("schema") != 2:
        raise ValueError("Expected diagnostic metadata schema 2")
    if "device_verified" in index or "device_acceptance" in index:
        raise ValueError("Issue metadata is not physical KL7 acceptance")
    if index.get("device_evidence_state") != "NOT_IN_PUBLIC_INDEX":
        raise ValueError("Missing explicit device evidence boundary")
    if not isinstance(index.get("source"), str) or not isinstance(index.get("privacy"), str):
        raise ValueError("Missing provenance")
    for name, limit in (("reports", 50), ("commands", 20)):
        items = index.get(name)
        if not isinstance(items, list) or len(items) > limit:
            raise ValueError("Invalid index collection: " + name)
        seen = set()
        for item in items:
            keys = {"issue", "state", "updated_at", "url"}
            if name == "reports":
                keys.add("kind")
            if not isinstance(item, dict) or set(item) != keys:
                raise ValueError("Unexpected fields in public issue metadata")
            n = item.get("issue")
            if type(n) is not int or n <= 0 or n in seen:
                raise ValueError("Invalid or duplicate issue ID")
            seen.add(n)
            if item.get("url") != ISSUE_BASE + str(n) or item.get("state") not in ("open", "closed"):
                raise ValueError("Invalid public issue locator")
            if name == "reports" and item.get("kind") not in ("crash", "warning", "manual"):
                raise ValueError("Invalid report kind")
            date = item.get("updated_at")
            if not isinstance(date, str) or not re.fullmatch(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ", date):
                raise ValueError("Invalid update timestamp")
            datetime.fromisoformat(date.replace("Z", "+00:00"))
    return True
