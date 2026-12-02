# Kotlin migration: staged Git tree, goal checkpoint 40 / 100

Base: uncommitted tree ce3c2171635fb037d0ac002de4ccd528bdf5b18d.
This stage is not committed, not tested, not built and not attached to any branch.

## 20% Core PRO+ carried forward
- Kotlin PortableCoreProCoordinator owns navigation and command policy.
- Java CoreProRuntime executes host effects and preserves API signatures.

## 15% Runtime / Lifecycle staged
- Kotlin PortableRuntimeCoordinator owns revisioned lifecycle state.
- UniversalRuntime delegates start/foreground/background/stop to Kotlin coordinator.
- Existing portable module graph, capability state and event policies are reused.

## 5% Home stage, from its 10% allocation
- Kotlin PortableHomeRail owns D-pad selection, visible count and edge-push policy.
- Kotlin PortableHomeColor owns portable RGB blending, shade and accent calculations.
- Java HomeScreen and HomeColorEngine remain Android view/graphics adapters.

These percentages indicate roadmap scope staged, not validated code completeness.
No testing, commits or branch updates were performed.
