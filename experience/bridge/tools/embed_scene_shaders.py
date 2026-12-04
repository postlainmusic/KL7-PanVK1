#!/usr/bin/env python3
"""Turn Vulkan 1.0 SPIR-V binaries into reproducible C++ constexpr arrays."""
import argparse
import pathlib
import struct

parser = argparse.ArgumentParser()
parser.add_argument("vertex", type=pathlib.Path)
parser.add_argument("fragment", type=pathlib.Path)
parser.add_argument("output", type=pathlib.Path)
args = parser.parse_args()
blocks = ["#pragma once", "#include <cstdint>", "namespace postlain_scene_spirv {"]
for name, path in (("vertex", args.vertex), ("fragment", args.fragment)):
    data = path.read_bytes()
    if len(data) % 4 or len(data) < 20 or data[:4] != b"\x03\x02\x23\x07":
        raise SystemExit("Invalid SPIR-V: " + str(path))
    words = struct.unpack("<" + "I" * (len(data) // 4), data)
    blocks.append("static constexpr uint32_t " + name + "[] = {")
    for offset in range(0, len(words), 8):
        blocks.append("  " + ", ".join(f"0x{x:08x}u" for x in words[offset:offset + 8]) + ",")
    blocks.append("};")
blocks.append("}")
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_text("\n".join(blocks) + "\n", encoding="utf-8")
