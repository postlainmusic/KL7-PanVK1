#!/usr/bin/env python3
"""Audit a supplied NGLauncher APK, without rewriting native binaries."""
from __future__ import annotations

import argparse
import hashlib
import json
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

ENGINE_PATH = "lib/arm64-v8a/libgtav.so"
VULKAN_PATH = "lib/arm64-v8a/libfzvulkan.so"
HOOK_PATH = "lib/arm64-v8a/libhook_impl.so"
ENGINE_SYMBOL = "_ZN4rageL15CreateSwapchainEv"


def parse_engine_symbol(symbols: str) -> tuple[int, int] | None:
    for line in symbols.splitlines():
        if ENGINE_SYMBOL not in line:
            continue
        parts = line.split()
        if len(parts) >= 8 and parts[-1] == ENGINE_SYMBOL and parts[3] == "FUNC":
            return int(parts[1], 16), int(parts[2])
    return None


def infer_image_capacity(disassembly: str) -> dict | None:
    """Match a MOV of the caller capacity, store, then swapchain enumeration."""
    lines = disassembly.splitlines()
    for index, line in enumerate(lines):
        if not re.search(r"\bbl\s+0x[0-9a-f]+\s+<vkGetSwapchainImagesKHR@plt>", line):
            continue
        preceding = "\n".join(lines[max(0, index - 12):index])
        stores = list(re.finditer(r"\bstr\s+(w\d+),\s*\[x\d+,\s*#0x([0-9a-f]+)\]", preceding))
        if not stores:
            continue
        store = stores[-1]
        register = store.group(1)
        moves = list(re.finditer(r"\bmov\s+" + re.escape(register) +
                                r",\s*#0x([0-9a-f]+)", preceding[:store.start()]))
        if not moves:
            continue
        capacity = int(moves[-1].group(1), 16)
        if not 1 <= capacity <= 4096:
            continue
        return {"capacity": capacity, "register": register,
                "count_store_offset_hex": "0x" + store.group(2),
                "evidence": [x.strip() for x in lines[max(0, index - 5):index + 1]]}
    return None


def symbols_contain(symbols: str, names: tuple[str, ...]) -> dict[str, bool]:
    return {name: bool(re.search(r"\b" + re.escape(name) + r"(?:\s|$)", symbols, re.M))
            for name in names}


def run(*args: str) -> str:
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout


def audit(apk: pathlib.Path, objdump: str | None = None) -> dict:
    if not apk.is_file():
        raise FileNotFoundError(apk)
    tools = {"readelf": shutil.which("readelf"),
             "objdump": objdump or shutil.which("llvm-objdump") or shutil.which("aarch64-linux-gnu-objdump")}
    if not tools["readelf"]:
        raise RuntimeError("readelf is required")
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    report = {"apk_sha256": digest, "apk_name": apk.name,
              "package": "com.thegwchr.fuzzy", "source": "local APK only",
              "version_specific": True, "driver_zip_fixes_game": False,
              "libraries": {}, "engine_swapchain_capacity": None,
              "integration": "renderer must own dynamic VkImage storage and dependent frame resources"}
    with zipfile.ZipFile(apk) as archive:
        required = (ENGINE_PATH, VULKAN_PATH, HOOK_PATH)
        missing = [name for name in required if name not in archive.namelist()]
        if missing:
            raise RuntimeError("Missing libraries: " + ", ".join(missing))
        with tempfile.TemporaryDirectory(prefix="kl7-nglauncher-") as temp:
            for name in required:
                contents = archive.read(name)
                extracted = pathlib.Path(temp) / pathlib.Path(name).name
                extracted.write_bytes(contents)
                entry = {"sha256": hashlib.sha256(contents).hexdigest(), "bytes": len(contents)}
                symbols = run(tools["readelf"], "-Ws", str(extracted))
                if name == ENGINE_PATH:
                    function = parse_engine_symbol(symbols)
                    entry["create_swapchain_symbol_found"] = function is not None
                    if function and tools["objdump"]:
                        start, size = function
                        listing = run(tools["objdump"], "-d", f"--start-address={start}",
                                      f"--stop-address={start + size}", str(extracted))
                        report["engine_swapchain_capacity"] = infer_image_capacity(listing)
                elif name == VULKAN_PATH:
                    entry["exports"] = symbols_contain(symbols, (
                        "vkGetSwapchainImagesKHR", "vkCreateSwapchainKHR", "adrenotools_open_libvulkan"))
                else:
                    entry["exports"] = symbols_contain(symbols, (
                        "hook_android_dlopen_ext", "hook_android_load_sphal_library"))
                report["libraries"][name] = entry
    capacity = report["engine_swapchain_capacity"]
    report["diagnosis"] = (
        f"engine caller image capacity {capacity['capacity']} is less than 10 real native buffers"
        if capacity and capacity["capacity"] < 10 else
        "caller capacity not established; manual review required")
    report["safety"] = ("Never force VK_SUCCESS on a truncated list, increase a fixed-sized "
                        "caller buffer in place, or remap acquire/present indices without a full audit.")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=pathlib.Path)
    parser.add_argument("--objdump", help="path to AArch64-capable objdump")
    parser.add_argument("--output", type=pathlib.Path)
    args = parser.parse_args()
    try:
        result = audit(args.apk, args.objdump)
    except (OSError, RuntimeError, subprocess.CalledProcessError, zipfile.BadZipFile) as exc:
        print(f"Audit failed: {exc}", file=sys.stderr)
        return 2
    rendered = json.dumps(result, indent=2, ensure_ascii=False) + "\n"
    if args.output:
        args.output.write_text(rendered, encoding="utf-8")
    print(rendered)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
