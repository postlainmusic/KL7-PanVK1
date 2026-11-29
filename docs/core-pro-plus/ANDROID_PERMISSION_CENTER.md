# POSTLAIN Core PRO+ permission center

**Release source checkpoint.** User action is necessary; no privilege escalation or auto-grant.

- SYSTEM → Device → Permission center.
- **Default HOME**: uses Android RoleManager `createRequestRoleIntent(ROLE_HOME)` on supported OS releases; only launches the user-controlled role selector. Home role can improve the normal HOME-return experience but does not override background Activity-launch restrictions after APK update.
- **Notifications**: Android 13+ runtime `POST_NOTIFICATIONS` request is triggered only by a tap; this is needed for recovery notices where available. Existing manifest already declares the permission.
- **Install request**: read-only capability; Android always controls install approval.
- **Usage Access**: disabled/read-only, since this project did not declare `PACKAGE_USAGE_STATS` and no user-facing feature currently justifies requesting usage monitoring.
- Permission status is refreshed on user response and on Activity resume.
- No reboot, no root, no usage-stat monitoring, no external or privileged settings changes.

**Device validation:** request HOME via OS, deny/accept notification and verify rows update; perform OTA return test separately. Android ROM behavior can still differ.
