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
assert "DesignContract.sections()" in android
assert "Gravity.CENTER));" in android
assert "ExperienceLayout.px(experienceConfig.navPadding" in android
assert "PostlainExperienceConfig.from(payload)" in android
experience = json.loads((root / "ci/modular/experience_postlain.json").read_text())
assert experience["schema"] == 1 and experience["minEngineApi"] == 1
assert experience["id"] == "postlain.experience.default"
for key, contract_key in {
    "padding": "navPadding",
    "textSize": "navTextSize",
    "underlineWidth": "navUnderline",
    "underlineHeight": "navUnderlineHeight",
}.items():
    assert experience["navigation"][key] == contract["experience"][contract_key], key
library=(root/"kl7-gpu-system-app/modules/library/src/main/java/com/postlain/kl7gpusystem/LibraryScreen.java").read_text()
home=(root/"kl7-gpu-system-app/modules/home/src/main/java/com/postlain/kl7gpusystem/HomeScreen.java").read_text()
assert "ExperienceLayout.gallery" in library
assert "ExperienceTokens.HOME_SLOT_WIDTH" in home
assert set(contract["platforms"])=={"android"}
print("ANDROID UI AND SHARED EXPERIENCE TOKENS: PASS (source-level)")
