# POSTLAIN UI SYNC

The contract is shared design data, not a rendering engine. Android and Windows render independently. PRISM owns semantic theme colors; LINGUA owns localization. The canonical brand asset remains appicon/appicon.png. The Android product contract is in kl7-gpu-system-app/DESIGN.md. No driver, package identity or OTA signing changes are required.

Run python3 ci/verify_ui_sync.py --generate after changing the shell contract, then python3 ci/verify_ui_sync.py. Source verification does not certify visual parity. Windows preview remains a preview: HOME, CINEMA, LIBRARY and SYSTEM content parity, native desktop optimization, device screenshots and interaction acceptance are outstanding. iOS/macOS are planned, not implemented.

For shared UI changes, update the contract and both independent clients, capture comparable screenshots with the same fixture, locale, theme and viewport, and review focus/keyboard/controller behavior. Platform-only changes may remain local. Do not mark a release synchronized without actual evidence. Windows builds run on changes to its sources, shared platform, canonical logo or localization assets. Android build and distribution remain governed by existing workflows.
