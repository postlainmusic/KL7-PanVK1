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
    if "com.postlain.foundation.PortableAppearance.navigationSections()" not in java.read_text():
        java.write_text(expected)
    tokens.write_text(token_source)
assert tokens.read_text() == token_source, "Experience token drift: run --generate"
java_source = java.read_text()
if "com.postlain.foundation.PortableAppearance.navigationSections()" in java_source:
    # Shared Kotlin commonMain owns navigation; preserve the Java ABI wrapper.
    portable = (root / "platform/kmp-core/src/commonMain/kotlin/com/postlain/foundation/PortableAppearance.kt").read_text()
    match = re.search(r"fun navigationSections\(\): List<String>\s*=\s*listOf\(([^)]*)\)", portable)
    assert match, "Missing KMP portable navigationSections contract"
    kmp_sections = re.findall(r'"([^"]+)"', match.group(1))
    assert kmp_sections == shell["sections"], "KMP navigation sections drift from design contract"
    assert "public static String[] sections()" in java_source, "DesignContract Java ABI missing"
    assert re.search(r'REVISION\s*=\s*"' + re.escape(contract["revision"]) + r'"', java_source), "DesignContract revision drift"
else:
    assert java_source == expected, "Design contract changed: run python3 ci/verify_ui_sync.py --generate"
android = (root / "kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
assert "DesignContract.sections()" in android
assert "Gravity.CENTER));" in android
assert "ExperienceLayout.px(experienceConfig.navPadding" in android
assert "PostlainExperienceConfig.from(payload)" in android
sys.path.insert(0, str(root / "ci/modular"))
from validate_experience import read_file
experience = read_file()
assert experience["schema"] == 1 and experience["minEngineApi"] == 1
assert experience["id"] == "postlain.experience.default"
assert "PostlainExperienceConfig.DEFAULT" in android
# OTA layout values are intentionally independent of compiled design-system defaults.
# Their bounds and schema are enforced by validate_experience.read_file().
library=(root/"kl7-gpu-system-app/modules/library/src/main/java/com/postlain/kl7gpusystem/LibraryScreen.java").read_text()
home=(root/"kl7-gpu-system-app/modules/home/src/main/java/com/postlain/kl7gpusystem/HomeScreen.java").read_text()
assert "ExperienceLayout.gallery" in library
assert "ExperienceTokens.HOME_SLOT_WIDTH" in home
system=(root/"kl7-gpu-system-app/modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.java").read_text()
cinema=(root/"kl7-gpu-system-app/modules/cinema/src/main/java/com/postlain/kl7gpusystem/CinemaWorkspace.java").read_text()
for section, java_source, markers in (
    ("home", home, ("homeHeroLeft","homeRailStep","homeRailTopPadding")),
    ("library", library, ("libraryPaddingLeft","libraryHeaderHeight","libraryFilterHeight")),
    ("system", system, ("systemPaddingLeft","systemLeftWeight","systemRightWeight")),
    ("cinema", cinema, ("cinemaPaddingLeft","cinemaSidebarExpanded","cinemaContentPaddingLeft")),
):
    assert section in experience, section
    for marker in markers:
        field_prefix = "featureExperienceConfig()." if section in ("home", "library", "system") else "experienceConfig."
        assert field_prefix+marker in java_source, (section, marker)
assert set(contract["platforms"])=={"android"}
print("ANDROID UI AND SHARED EXPERIENCE TOKENS: PASS (source-level)")
