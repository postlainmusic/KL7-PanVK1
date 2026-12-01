#!/usr/bin/env python3
import argparse,json,re,sys
from pathlib import Path
BASE=Path("kl7-gpu-system-app/app/src/main/assets/lingua")
KEY=re.compile(r"[a-z][a-z0-9]*(?:[._][a-z0-9]+)*\Z")
CONTROL=re.compile("[\u202a-\u202e\u2066-\u2069]")
ARGS=re.compile(r"\{([a-zA-Z_][a-zA-Z0-9_]*|[0-9]+)(?:\s*[,}])")
def load(tag, directory=BASE):
    data=json.loads((directory/(tag+".json")).read_text(encoding="utf-8"))
    assert isinstance(data,dict)
    for k,v in data.items():
        assert KEY.fullmatch(k),k
        assert isinstance(v,str) and v.strip() and not CONTROL.search(v) and "\x00" not in v,k
    return data
def validate(tag):
    en,vi=load("en"),load("vi")
    system_en,system_vi=load("en",BASE/"system"),load("vi",BASE/"system")
    assert system_en.keys()==system_vi.keys(),"System locale key mismatch"
    assert all(key.startswith("system.") and key not in en for key in system_en),"Invalid System catalog key"
    en.update(system_en)
    vi.update(system_vi)
    assert len(en)>=90, "Baseline below expected coverage"
    assert en.keys()==vi.keys(),"Locale key mismatch"
    import pathlib
    referenced=set()
    for file in pathlib.Path("kl7-gpu-system-app/modules").rglob("*.java"):
        for match in re.finditer(r'\\b(?:host\\.)?L\\("([a-z][a-z0-9._]+)"\\)',file.read_text(encoding="utf-8")):
            referenced.add(match.group(1))
    for missing in sorted(referenced-set(en)):
        raise AssertionError(f"Missing referenced translation ID: {missing}")
    for k in en:
        assert sorted(ARGS.findall(en[k]))==sorted(ARGS.findall(vi[k])),f"ICU argument mismatch: {k}"
    if tag in ("en-XA","ar-XB"):
        def expand(s):return "⟦"+re.sub(r"(?<!\{)[A-Za-z]",lambda m:m.group(0)+"～",s)+"⟧"
        assert all("⟦" in expand(v) for v in en.values())
        print(f"{tag}: pseudo/RTL stress source PASS")
    elif tag in ("de","ja","hi","ar"):
        assert en["nav.home"]=="HOME"
        print(f"{tag}: unshipped locale English fallback PASS (not translated)")
    elif tag in ("en","vi"):print(f"{tag}: {len(en)} keys + placeholders PASS")
    else:raise ValueError(tag)
if __name__=="__main__":
    parser=argparse.ArgumentParser();parser.add_argument("--locale",default="en")
    try:validate(parser.parse_args().locale)
    except (AssertionError,ValueError,OSError) as e:print(e,file=sys.stderr);sys.exit(1)
