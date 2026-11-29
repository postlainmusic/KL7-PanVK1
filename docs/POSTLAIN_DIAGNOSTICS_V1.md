# POSTLAIN Diagnostics V1 | GitHub ↔ Cloudflare ↔ TECNO KL7

## Deployed architecture

- GitHub: `postlainmusic/KL7-PanVK1`, sole default branch `postlain-console-v4`, Diagnostics implementation is in the core module and SYSTEM dashboard.
- Cloudflare Worker: `postlain-diagnostics`, URL `https://postlain-diagnostics.postlain-music.workers.dev`. Deployed JavaScript source `services/diagnostics-worker/src/index.js`.
- Worker secret: `GITHUB_TOKEN`, scoped to Issues (read/write). **Never put it in the Android app or repository**.
- Cloudflare KV namespace `POSTLAIN_DIAGNOSTICS_V1`, binding `STATE`. Stores device pairing, SHA-256 digest of install credential, job deduplication and rate limits.
- The APK has an install-local UUID + random 32-byte secret in Android app-private SharedPreferences; server receives secret over HTTPS, stores its digest only. No GitHub token on device.
- Remote Diagnostics defaults ON for this owner's development build. To disable: SYSTEM → Diagnostics → Remote diagnostics. If enabled and app foreground, it polls every 30 seconds. This is NOT an Android background service and cannot wake a killed app.

## One-time pairing without any phone approval popup

1. Install the latest development APK and launch POSTLAIN with internet.
2. Diagnostics sends a pairing request automatically; Worker creates a GitHub Issue titled `POSTLAIN DIAGNOSTICS | Pair device <prefix>`.
3. From the **owner's GitHub account** `postlainmusic`, post the exact comment shown in the Issue: `/postlain approve <device UUID>`. ChatGPT with GitHub access may post this comment on request. The phone never prompts for individual tests.
4. On the next poll, the Worker validates comment author; the device becomes approved.

Only the repo owner's authenticated GitHub comment can approve; unknown app installs cannot remotely control POSTLAIN. V1 is single-device only. Anonymous enrollment reserves an initial pending slot, so protect this public development endpoint if exposing it to untrusted users.

## Send a test request via GitHub

Create a **GitHub Issue as `postlainmusic`** with title starting:

`POSTLAIN DIAG COMMAND | Inspect Cinema`

The body must be pure JSON (not a code fence):

```json
{
  "protocol": "postlain-diag-v1",
  "target": "*",
  "action": "NAVIGATE",
  "args": {"tab": "CINEMA"},
  "expires_at": "2026-12-02T00:00:00Z"
}
```

`target` may be `*` or the UUID shown in SYSTEM → Diagnostics. Expiry must be a future ISO-8601 timestamp not more than seven days ahead. Issue must be open, created by owner, action must match the allow-list. Worker scans the most recent 50 open issues. Device executes one received command at a time and posts the JSON result as an issue comment.

Supported actions and examples:

- `PING`: `"args":{}` checks app is reachable and reports current state.
- `SNAPSHOT`: `"args":{}` returns tab, focus, visible view bounds, offscreen/zero-size counts, recent input events and performance.
- `PERFORMANCE`: `"args":{}` captures frame timing sample, late frame count and memory in app UI snapshot.
- `NAVIGATE`: `"args":{"tab":"HOME"}`, or `CINEMA`, `LIBRARY`, `SYSTEM`. Navigation is restricted to these four app tabs.
- `FOCUS`: `"args":{}` verifies a focused widget exists.
- `KEY`: `"args":{"key":"DOWN"}`, or `UP`, `LEFT`, `RIGHT`, `SELECT`. No arbitrary keycodes or text entry.
- `SCENARIO`: `"args":{"name":"CINEMA_OVERVIEW"}`, `HOME_NAV`, `LIBRARY_GRID` or `SYSTEM_OVERVIEW`. V1 runs a safe predefined tab-opening probe and produces a UI state snapshot.

Read GitHub Issues titled `POSTLAIN DIAG COMMAND` for test requests and their report comments. Passive crash (on next launch), manual reports and warnings are stored as `POSTLAIN DIAG REPORT` issues, throttled to one per ten minutes per type. Crash reports include sanitized stack class/methods, not input text.

## Security / limitations

- No runtime execution of commands or scripts from GitHub, no terminal, no ADB, no Android OS-wide control.
- No passwords, typed characters, input field values, YouTube access tokens, media files or screenshots uploaded by default. UI geometry and keycodes are collected; rendering/video pixels are not captured.
- Do not claim a real device test until the command produces a GitHub result comment from an installed physical KL7.
- Cloudflare Workers and GitHub API quotas apply; the Worker uses KV, whose consistency is eventually consistent.
- Keep only the permanent `postlain-build.yml` and `release.yml` workflows. One-time workflow YAML must be deleted after verification under `POSTLAIN_RULES.md`.

## Troubleshooting

- `/health` returns gateway readiness booleans, not proof GitHub token scopes are sufficient.
- SYSTEM → Diagnostics → Connection shows status: PENDING before owner comment, APPROVED after.
- Worker deployment uses existing `GITHUB_TOKEN` as an inherited secret, plus KV binding `STATE`.
- If no pairing issue appears: inspect Cloudflare Worker logs and GitHub token's repository Issues write scope.
