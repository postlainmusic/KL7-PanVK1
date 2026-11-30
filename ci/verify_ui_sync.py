from pathlib import Path
import json
import re
import sys

root = Path(__file__).resolve().parents[1]
contract = json.loads((root / "design-system/contract.json").read_text())
shell = contract["shell"]
assert contract["schema"] == 1
assert shell["sections"] == ["HOME", "CINEMA", "LIBRARY", "SYSTEM"]
assert set(contract["screens"]) == set(shell["sections"])
assert (root / shell["logo"]).is_file()
java = root / "platform/core/src/main/java/com/postlain/platform/DesignContract.java"
expected = '''package com.postlain.platform;

public final class DesignContract {
    private DesignContract() {}
    public static final String REVISION = "%s";
    public static String[] sections() {
        return new String[]{%s};
    }
}
''' % (contract["revision"], ", ".join(json.dumps(s) for s in shell["sections"]))
if "--generate" in sys.argv:
    java.write_text(expected)
assert java.read_text() == expected, "Design contract changed: run python3 ci/verify_ui_sync.py --generate"
android = (root / "kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
windows = (root / "platform/windows-poc/src/main/java/com/postlain/windows/WindowsPoc.java").read_text()
assert "DesignContract.sections()" in android and "DesignContract.sections()" in windows
assert "Gravity.CENTER));" in android
assert "masthead.add(nav, BorderLayout.CENTER)" in windows
assert "shell.add(footer, BorderLayout.SOUTH)" in windows
assert 'getResource("/postlain-brand.png")' in windows
assert "postlain-brand.png" in (root / "ci/build_windows_poc.ps1").read_text()
print("UI_SYNC_CONTRACT=PASS (source-level shell checks, not visual parity)")
for platform, data in contract["platforms"].items():
    print(platform + ": " + data["status"])
