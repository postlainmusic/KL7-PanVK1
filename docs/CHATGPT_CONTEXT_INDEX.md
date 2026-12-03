# POSTLAIN | Current repository context

Owner decision (2026-12-04): this repository is **Foundation Core and Core Controllers only**. Historical Launcher/product blueprints are recoverable in Git history but are **not active build scope**.

## Read first
1. `docs/rules/AGENT_RULES.md` and `docs/rules/PROJECT_RULES.md`.
2. Root `PHD.md` and the relevant `foundation/`, `controllers/`, `sdk/` or `contracts/` component PHD/rules.
3. Actual `CMakeLists.txt` and ABI headers before changing interfaces.

Actual native targets: `postlain_foundation`, `postlain_controller`. Master/Lifecycle/Capability/Policy/Resource share the Controller target. Module descriptor and C++ SDK are supporting contracts, not independent active products. CTest executes four native tests; repository automation/unit tests are offline. No APK, UI, Experience renderer, Identity app, production release or GitHub Actions workflow is present.

Protected original logo, owner feedback, independent GPU research, design references and VISION remain in the working tree but do not link into either core. No changes to backup repositories or external Cloudflare services.
