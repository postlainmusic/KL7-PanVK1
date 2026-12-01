#!/usr/bin/env python3
"""POSTLAIN read-only GTA data inventory for Termux/Linux (stdlib only).

This indexes game files without copying or decoding their copyrighted payloads.
No claim is made that inspecting an RPF header is equivalent to parsing RPF.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import sqlite3
import sys
import time
from urllib.request import Request, urlopen
try:
    from . import rpf7
except ImportError:
    import rpf7

SCHEMA = """CREATE TABLE IF NOT EXISTS files (
 path TEXT PRIMARY KEY, size INTEGER NOT NULL, mtime_ns INTEGER NOT NULL,
 signature TEXT NOT NULL, sha256 TEXT, run_id TEXT NOT NULL
);"""
EXTENSIONS = {".rpf", ".dat", ".ydr", ".ydd", ".ytd", ".yft", ".ybn",
              ".ycd", ".ymap", ".ytyp", ".ynv", ".ynd", ".awc", ".ysc", ".gfx"}

def classify(name, head):
    suffix = Path(name).suffix.lower()
    if suffix == ".rpf":
        return "RPF_HEADER_" + head[:4].decode("ascii", errors="replace") if head[:3] == b"RPF" else "RPF_UNRECOGNIZED"
    if suffix in EXTENSIONS:
        return "RESOURCE_" + suffix[1:].upper()
    if suffix == ".exe":
        return "PE" if head[:2] == b"MZ" else "EXE_UNRECOGNIZED"
    return "OTHER"

def index(root, db_path, report_path, full_hash=False, max_files=250000, rpf_toc=False):
    root = Path(root).expanduser().resolve(strict=True)
    if not root.is_dir():
        raise ValueError("Game path must be a directory")
    db_path = Path(db_path).expanduser().resolve()
    report_path = Path(report_path).expanduser().resolve()
    db_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.parent.mkdir(parents=True, exist_ok=True)
    excluded = {db_path, report_path, Path(str(db_path) + "-wal"), Path(str(db_path) + "-shm")}
    run_id = str(time.time_ns())
    errors = []
    indexed = changed = unchanged = 0
    completed = True
    db = sqlite3.connect(str(db_path))
    try:
        db.execute("PRAGMA journal_mode=WAL")
        db.execute(SCHEMA)
        db.execute("""CREATE TABLE IF NOT EXISTS archive_status (
            path TEXT PRIMARY KEY, size INTEGER NOT NULL, mtime_ns INTEGER NOT NULL,
            state TEXT NOT NULL, encryption TEXT, entry_count INTEGER, run_id TEXT NOT NULL
        )""")
        db.execute("""CREATE TABLE IF NOT EXISTS archive_entries (
            archive_path TEXT NOT NULL, entry_index INTEGER NOT NULL, name TEXT NOT NULL,
            kind TEXT NOT NULL, data_offset INTEGER,
            PRIMARY KEY(archive_path, entry_index)
        )""")
        db.commit()
        for parent, dirs, files in os.walk(root, topdown=True, followlinks=False):
            dirs[:] = sorted(x for x in dirs if not (Path(parent) / x).is_symlink())
            for name in sorted(files):
                item = Path(parent) / name
                if item.is_symlink() or item.resolve() in excluded:
                    continue
                relative = item.relative_to(root).as_posix()
                try:
                    stat = item.stat()
                    if not item.is_file():
                        continue
                    old = db.execute(
                        "SELECT size, mtime_ns, sha256 FROM files WHERE path=?", (relative,)
                    ).fetchone()
                    if old and old[0] == stat.st_size and old[1] == stat.st_mtime_ns and (not full_hash or old[2]):
                        db.execute("UPDATE files SET run_id=? WHERE path=?", (run_id, relative))
                        unchanged += 1
                    else:
                        digest = hashlib.sha256() if full_hash else None
                        with item.open("rb") as stream:
                            head = stream.read(32)
                            if digest:
                                digest.update(head)
                                for block in iter(lambda: stream.read(1024 * 1024), b""):
                                    digest.update(block)
                        signature = classify(name, head)
                        db.execute(
                            "INSERT INTO files(path,size,mtime_ns,signature,sha256,run_id) VALUES(?,?,?,?,?,?) "
                            "ON CONFLICT(path) DO UPDATE SET size=excluded.size,mtime_ns=excluded.mtime_ns,"
                            "signature=excluded.signature,sha256=excluded.sha256,run_id=excluded.run_id",
                            (relative, stat.st_size, stat.st_mtime_ns, signature,
                             digest.hexdigest() if digest else None, run_id))
                        changed += 1
                    if rpf_toc and name.lower().endswith(".rpf"):
                        previous=db.execute("SELECT size,mtime_ns FROM archive_status WHERE path=?", (relative,)).fetchone()
                        if previous==(stat.st_size,stat.st_mtime_ns):
                            db.execute("UPDATE archive_status SET run_id=? WHERE path=?", (run_id,relative))
                        else:
                            try:
                                toc=rpf7.inspect(item)
                                state=toc["state"]
                                db.execute("DELETE FROM archive_entries WHERE archive_path=?", (relative,))
                                if state=="toc_parsed":
                                    db.executemany(
                                        "INSERT INTO archive_entries(archive_path,entry_index,name,kind,data_offset) VALUES(?,?,?,?,?)",
                                        ((relative,e["entryIndex"],e["name"],e["kind"],e.get("dataOffset")) for e in toc["entries"]))
                                db.execute("""INSERT INTO archive_status(path,size,mtime_ns,state,encryption,entry_count,run_id)
                                    VALUES(?,?,?,?,?,?,?)
                                    ON CONFLICT(path) DO UPDATE SET size=excluded.size,
                                    mtime_ns=excluded.mtime_ns,state=excluded.state,
                                    encryption=excluded.encryption,entry_count=excluded.entry_count,
                                    run_id=excluded.run_id""",
                                    (relative,stat.st_size,stat.st_mtime_ns,state,
                                     toc.get("encryption"),toc.get("entryCount"),run_id))
                            except (OSError, ValueError, OverflowError) as exc:
                                if len(errors)<100:
                                    errors.append({"path":relative,"error":"RPF7_"+type(exc).__name__})
                    indexed += 1
                    if indexed % 250 == 0:
                        db.commit()
                except (OSError, ValueError) as exc:
                    if len(errors) < 100:
                        errors.append({"path": relative, "error": type(exc).__name__})
                if indexed >= max_files:
                    completed = False
                    break
            if not completed:
                break
        if completed:
            db.execute("DELETE FROM files WHERE run_id != ?", (run_id,))
            if rpf_toc:
                db.execute("DELETE FROM archive_status WHERE run_id != ?", (run_id,))
                db.execute("DELETE FROM archive_entries WHERE archive_path NOT IN (SELECT path FROM archive_status)")
        db.commit()
        counts = dict(db.execute("SELECT signature,COUNT(*) FROM files GROUP BY signature"))
        stats = db.execute("SELECT COUNT(*),COALESCE(SUM(size),0) FROM files").fetchone()
        archive_states=dict(db.execute("SELECT state,COUNT(*) FROM archive_status GROUP BY state")) if rpf_toc else {}
        archive_total=db.execute("SELECT COUNT(*) FROM archive_entries").fetchone()[0] if rpf_toc else 0
        report = {
            "protocol": "postlain-analyzer-report-v1", "game": "gtav",
            "device": "kl7", "scanMode": "sha256" if full_hash else "headers",
            "completed": completed, "filesIndexed": stats[0], "bytesIndexed": stats[1],
            "newOrChanged": changed, "unchanged": unchanged, "signatures": counts,
            "errors": errors, "rpfTocStates": archive_states, "rpfIndexEntries": archive_total,
            "gameplayVerified": False, "engineVerified": False,
            "note": "Inventory and optional unencrypted RPF7 TOC only; no resource decoding or gameplay verification."
        }
        tmp = report_path.with_suffix(report_path.suffix + ".tmp")
        tmp.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(report_path)
        return report
    finally:
        db.close()

def upload(report_path, endpoint, token):
    if not token or len(token) < 24:
        raise ValueError("POSTLAIN_RESEARCH_TOKEN missing or too short")
    raw = json.loads(Path(report_path).read_text(encoding="utf-8"))
    # Deliberately exclude paths, archive contents and local error details.
    safe = {key: raw[key] for key in (
        "protocol", "game", "device", "scanMode", "completed", "filesIndexed",
        "bytesIndexed", "newOrChanged", "unchanged", "signatures", "gameplayVerified",
        "engineVerified") if key in raw}
    payload = json.dumps(safe, separators=(",", ":")).encode()
    if len(payload) > 16384:
        raise ValueError("Report summary too large")
    if not endpoint.startswith("https://"):
        raise ValueError("HTTPS endpoint required")
    req = Request(endpoint.rstrip("/") + "/v1/analyzer/report", payload,
                  {"Authorization": "Bearer " + token,
                   "Content-Type": "application/json"}, method="POST")
    with urlopen(req, timeout=20) as response:
        return json.loads(response.read(16384))

def main(argv=None):
    parser = argparse.ArgumentParser(description="POSTLAIN read-only game analyzer")
    sub = parser.add_subparsers(dest="command", required=True)
    scan = sub.add_parser("scan")
    scan.add_argument("game_folder")
    scan.add_argument("--db", default="~/.postlain-analyzer/index.sqlite3")
    scan.add_argument("--report", default="~/.postlain-analyzer/report.json")
    scan.add_argument("--full-hash", action="store_true")
    scan.add_argument("--rpf-toc", action="store_true", help="Parse unencrypted RPF7 archive tables of contents")
    scan.add_argument("--max-files", type=int, default=250000)
    sync = sub.add_parser("upload")
    sync.add_argument("--report", default="~/.postlain-analyzer/report.json")
    sync.add_argument("--endpoint", required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == "scan":
            if args.max_files <= 0:
                parser.error("--max-files must be positive")
            result = index(args.game_folder, args.db, args.report, args.full_hash, args.max_files, args.rpf_toc)
            print(json.dumps(result, ensure_ascii=False, indent=2))
            return 0 if result["completed"] and not result["errors"] else 2
        result = upload(args.report, args.endpoint, os.getenv("POSTLAIN_RESEARCH_TOKEN", ""))
        print(json.dumps(result))
        return 0
    except (OSError, ValueError, sqlite3.Error) as exc:
        print("ANALYZER ERROR: " + str(exc), file=sys.stderr)
        return 1

if __name__ == "__main__":
    sys.exit(main())
