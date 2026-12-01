"""Read-only RPF7 table-of-contents inspector, unencrypted archives only.

Derived from publicly documented RPF7 structure (16-byte header, 16-byte
TOC entries and names block). Encryption is detected, not bypassed.
"""
from pathlib import Path
import struct

MAX_TOC_BYTES = 32 * 1024 * 1024
ENCRYPTION = {0: "NONE", 0x4E45504F: "OPEN", 0x0FFFFFF9: "AES", 0x0FEFFFFF: "NG"}

def inspect(file_path, max_entries=250000):
    path=Path(file_path)
    total=path.stat().st_size
    with path.open("rb") as f:
        raw=f.read(16)
        if len(raw)<16 or raw[:4]!=b"RPF7":
            return {"state":"unrecognized_header","entries":[]}
        count,names_field,mode=struct.unpack_from("<III",raw,4)
        names_size=names_field & 0x0FFFFFFF
        toc_size=count*16+names_size
        label=ENCRYPTION.get(mode,"UNKNOWN")
        result={"version":"RPF7","entryCount":count,"nameBytes":names_size,
                "encryption":label,"state":"header_only","entries":[]}
        if count>max_entries or toc_size>MAX_TOC_BYTES:
            result["state"]="toc_limit_exceeded"
            return result
        if 16+toc_size>total:
            result["state"]="truncated_toc"
            return result
        if label not in ("NONE","OPEN"):
            result["state"]="encrypted_or_unsupported_toc"
            return result
        toc=f.read(count*16)
        names=f.read(names_size)
        if len(toc)!=count*16 or len(names)!=names_size:
            result["state"]="truncated_toc"
            return result
        for i in range(count):
            record=toc[i*16:(i+1)*16]
            tag=struct.unpack_from("<I",record,4)[0]
            is_dir=tag==0x7FFFFF00
            kind="directory" if is_dir else ("resource" if tag&0x80000000 else "binary")
            name_offset=struct.unpack_from("<I" if is_dir else "<H",record,0)[0]
            if name_offset>=len(names):
                result["state"]="bad_name_offset"
                result["entries"]=[]
                return result
            end=names.find(b"\x00",name_offset)
            if end<0:
                result["state"]="unterminated_name"
                result["entries"]=[]
                return result
            name=names[name_offset:end].decode("utf-8","replace")
            info={"name":name,"kind":kind,"entryIndex":i}
            if is_dir:
                info["firstChild"],info["childCount"]=struct.unpack_from("<II",record,8)
            else:
                info["storedBytes"]=int.from_bytes(record[2:5],"little")
                info["dataOffset"]=int.from_bytes(record[5:8],"little")*512
                if kind=="binary":
                    info["uncompressedBytes"]=struct.unpack_from("<I",record,8)[0]
                    info["encrypted"]=struct.unpack_from("<I",record,12)[0]!=0
                else:
                    info["systemFlags"],info["graphicsFlags"]=struct.unpack_from("<II",record,8)
            result["entries"].append(info)
        result["state"]="toc_parsed"
        return result
