#!/usr/bin/env python3
"""Map Java ABI adapters to Kotlin commonMain ownership; source gate, not device proof."""
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
CORE=ROOT/"platform/core/src/main/java"
KMP=ROOT/"platform/kmp-core/src/commonMain/kotlin/com/postlain/foundation"
OWNERS={
  "com/postlain/kl7gpusystem/corepro/CoreProCloudProtocol.java": "PortableCloudPolicy",
  "com/postlain/kl7gpusystem/corepro/CoreProContentIndex.java": "PortableContentCache",
  "com/postlain/kl7gpusystem/corepro/CoreProDeviceHandoff.java": "PortableHandoffPolicy",
  "com/postlain/kl7gpusystem/corepro/CoreProEventBus.java": "PortableRingBuffer",
  "com/postlain/kl7gpusystem/corepro/CoreProExperienceNavigator.java": "PortableNavigationReducer",
  "com/postlain/kl7gpusystem/corepro/CoreProFrameTimeline.java": "PortableFrameTimeline",
  "com/postlain/kl7gpusystem/corepro/CoreProInputContract.java": "PortableInputSemantics",
  "com/postlain/kl7gpusystem/corepro/CoreProMediaSession.java": "PortableMediaState",
  "com/postlain/kl7gpusystem/corepro/CoreProOutbox.java": "PortableOutbox",
  "com/postlain/kl7gpusystem/corepro/CoreProPresencePolicy.java": "PortablePresenceState",
  "com/postlain/kl7gpusystem/corepro/CoreProRealtimeState.java": "PortableRealtimeState",
  "com/postlain/kl7gpusystem/corepro/CoreProResourcePolicy.java": "PortableResourceSession",
  "com/postlain/kl7gpusystem/corepro/CoreProRuntime.java": "PortableCoreCommandPlan",
  "com/postlain/kl7gpusystem/corepro/CoreProSessionState.java": "PortableSessionPolicy",
  "com/postlain/kl7gpusystem/corepro/CoreProSupervisor.java": "PortableServiceSupervisor",
  "com/postlain/kl7gpusystem/corepro/CoreProUpdatePolicy.java": "PortableUpdatePolicy",
  "com/postlain/kl7gpusystem/lingua/LinguaPackVerifier.java": "PortablePayloadPolicy",
  "com/postlain/kl7gpusystem/lingua/LinguaRuntime.java": "PortableLocaleSession",
  "com/postlain/kl7gpusystem/prism/PrismRuntime.java": "PortableRevisionedSnapshot",
  "com/postlain/kl7gpusystem/prism/PrismTheme.java": "PortableThemeDefaults",
  "com/postlain/platform/BundledCatalogs.java": "PortableCatalogParser",
  "com/postlain/platform/Capability.java": "PortableFoundation",
  "com/postlain/platform/CapabilityRegistry.java": "PortableCapabilityPolicy",
  "com/postlain/platform/CinemaAvailability.java": "PortableAppearance",
  "com/postlain/platform/CloudBoundary.java": "PortableCloudPolicy",
  "com/postlain/platform/DesignContract.java": "PortableAppearance",
  "com/postlain/platform/ExperiencePreferences.java": "PortablePreferenceRecovery",
  "com/postlain/platform/FoundationContract.java": "PortableCoreContracts",
  "com/postlain/platform/FoundationOperations.java": "PortableDomainValidation",
  "com/postlain/platform/InMemoryStateStore.java": "PortableAtomicStateStore",
  "com/postlain/platform/ModuleRegistry.java": "PortableModuleGraph",
  "com/postlain/platform/PlatformHost.java": "interface PlatformHost",
  "com/postlain/platform/PlatformIdentity.java": "PortableIdentity",
  "com/postlain/platform/PlatformPorts.java": "PortableCoreContracts",
  "com/postlain/platform/PlatformVersion.java": "PortableFoundation",
  "com/postlain/platform/RuntimeEvents.java": "PortableEventHistory",
  "com/postlain/platform/StateEnvelope.java": "PortableCoreContracts",
  "com/postlain/platform/StateMigrations.java": "PortableMigrations",
  "com/postlain/platform/StateStore.java": "interface StateStore",
  "com/postlain/platform/UniversalRuntime.java": "PortableRuntimeOperations",
  "com/postlain/platform/VerifiedPayload.java": "PortablePayloadPolicy"
}
actual={p.relative_to(CORE).as_posix() for p in CORE.rglob("*.java")}
assert actual==set(OWNERS), ("Unclassified Core Java source",sorted(actual-set(OWNERS)),sorted(set(OWNERS)-actual))
sources=[p.read_text(encoding="utf-8") for p in KMP.rglob("*.kt")]
for name,owner in OWNERS.items():
    body=(CORE/name).read_text(encoding="utf-8")
    assert owner in body,(name,owner)
    if owner.startswith("Portable"):
        assert any(("class "+owner) in s or ("object "+owner) in s or
                   ("enum class "+owner) in s or ("interface "+owner) in s for s in sources),(name,owner)
for name,owner in {
    "ExperienceFocus.java":"PortableExperience",
    "ExperienceLayout.java":"PortableExperience",
    "ExperienceScene.java":"PortableSceneDefaults",
    "ExperienceTokens.java":"Generated from design-system/contract.json"
}.items():
    body=(ROOT/"platform/experience/src/main/java/com/postlain/experience"/name).read_text()
    assert owner in body,(name,owner)
for name,marker in (("home","PortableConsoleHome.initialIndex"),
                    ("library","PortableConsoleLibrary.selectIndices"),
                    ("system","PortableConsoleSystem.safeCategory")):
    body=(ROOT/f"kl7-gpu-system-app/modules/{name}/src/main/java/com/postlain/kl7gpusystem/{name.title()}Screen.java").read_text()
    assert marker in body,(name,marker)
print("POSTLAIN KOTLIN COMMONMAIN DOMAIN OWNERSHIP SOURCE PASS")
