# Core PRO+ Kotlin migration, uncommitted Git tree stage

This stage is deliberately stored as Git blobs and a Git tree, not a commit.
It does not advance any branch or trigger CI.

## Scope (first weighted 20% target)
- One Kotlin commonMain coordinator owns session view, remembered console tab, and revision.
- Kotlin command planning remains in the existing PortableCoreCommandPlan and is accessed through the coordinator.
- Java CoreProRuntime performs host callbacks and maps platform-specific ABI types only.
- A session is persisted before its Kotlin transition is committed; failed persistence cannot mutate the in-memory source of truth.
- The existing navigation and playback semantics are retained, including PHONE preserving the console tab.
- C/C++ GPU/JNI/Vulkan is untouched.

## Acceptance pending
No tests, builds, emulator runs, source gates or commits were performed for this stage, per request.
The weighted 20% is scope allocation, not independently verified pass/completion.
