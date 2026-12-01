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
tokens = root / "platform/experience/src/main/java/com/postlain/experience/ExperienceTokens.java"
def token_name(key):
    return re.sub(r"([A-Z])", r"_\1", key).upper()
token_source = """package com.postlain.experience;

/** Generated from design-system/contract.json; do not edit. */
public final class ExperienceTokens {
    private ExperienceTokens() {}
""" + "".join("    public static final %s %s = %s;\n" % (
    "int" if isinstance(value, int) else "double", token_name(key), value)
    for key, value in contract["experience"].items()) + "}\n"
if "--generate" in sys.argv:
    java.write_text(expected)
    tokens.write_text(token_source)
assert tokens.read_text() == token_source, "Experience token drift: run --generate"
assert java.read_text() == expected, "Design contract changed: run python3 ci/verify_ui_sync.py --generate"
android = (root / "kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
windows = (root / "platform/windows-poc/src/main/java/com/postlain/windows/WindowsPoc.java").read_text()
assert "DesignContract.sections()" in android and "DesignContract.sections()" in windows
assert "Gravity.CENTER));" in android
assert "masthead.add(nav, BorderLayout.CENTER)" in windows
assert "shell.add(footer, BorderLayout.SOUTH)" in windows
assert 'getResource("/postlain-brand.png")' in windows
assert "postlain-brand.png" in (root / "ci/build_windows_poc.ps1").read_text()
assert "ExperienceLayout.navPadding" in android and "ExperienceLayout.navPadding" in windows
assert "ExperienceLayout.gallery" in windows
assert "ExperienceLayout.gallery" in (root / "kl7-gpu-system-app/modules/library/src/main/java/com/postlain/kl7gpusystem/LibraryScreen.java").read_text()
assert "ExperienceTokens.HOME_SLOT_WIDTH" in windows
assert "ExperienceTokens.HOME_SLOT_WIDTH" in (root / "kl7-gpu-system-app/modules/home/src/main/java/com/postlain/kl7gpusystem/HomeScreen.java").read_text()
print("UI_SYNC_CONTRACT=PASS (source-level shell checks, not visual parity)")
for platform, data in contract["platforms"].items():
    print(platform + ": " + data["status"])

aura = (root / "platform/windows-poc/player/AuraShell.cs").read_text(encoding="utf-8")
bridge = (root / "platform/windows-poc/src/main/java/com/postlain/windows/WindowsAuraHost.java").read_text(encoding="utf-8")
assert 'WindowsAuraHost.run(' in windows
assert 'DesignContract.sections()' in bridge and 'case "SECTIONS"' in aura
assert 'case "LAYOUT"' in aura and 'FitLayout()' in aura
for token in ("REFERENCE_WIDTH", "REFERENCE_HEIGHT", "NAV_PADDING", "NAV_GAP", "NAV_TEXT_SIZE", "GALLERY_MIN_WIDTH", "GALLERY_GAP", "GALLERY_MAX_COLUMNS", "GALLERY_ASPECT", "HOME_CARD_WIDTH", "HOME_CARD_HEIGHT"):
    assert "ExperienceTokens." + token in bridge, token
assert '--aura-check' in (root / "ci/build_windows_poc.ps1").read_text()
assert 'PROBE_OK' in aura and 'PROBE_OK' in bridge
print("AURA_BRIDGE_CONTRACT=PASS")
