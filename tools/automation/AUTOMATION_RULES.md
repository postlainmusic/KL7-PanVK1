# Automation component rules

Owns read-only repository architecture checks. The current dependency guard checks literal C/C++ includes rooted at PAMA component directories. It never changes the working tree, resolves dependency packages, starts a build, accesses the network or creates a workflow.

- Operates offline using Python standard library.
- Scope only true source files, exclude driver_build_only, tests, generated/build folders and non-product research.
- Fail on unsupported cross-layer imports and confirmed component cycles; expose incomplete coverage instead of calling checks comprehensive.
- Tests live in tests/engineering_quality; verify legitimate imports, illegal upward imports, cycles and empty source trees.
- This script is a developer tool, not a production Controller or automated CI gate until separately approved.
