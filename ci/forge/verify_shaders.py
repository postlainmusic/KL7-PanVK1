#!/usr/bin/env python3
"""Bounded validation of cached SPIR-V assets before APK packaging."""
from pathlib import Path

BASE = Path("kl7-gpu-system-app/app/src/main/assets")
FILENAMES = ("panvk_compute.comp.spv", "kl7_scene.vert.spv", "kl7_scene.frag.spv")


def verify(path):
    size = path.stat().st_size
    if size < 20 or size > 10 * 1024 * 1024:
        raise ValueError("invalid SPIR-V size: " + path.name)
    with path.open("rb") as stream:
        magic = stream.read(4)
    if magic != b"\x03\x02\x23\x07":
        raise ValueError("invalid SPIR-V magic: " + path.name)


if __name__ == "__main__":
    for name in FILENAMES:
        verify(BASE / name)
        print("FORGE shader verified:", name)
