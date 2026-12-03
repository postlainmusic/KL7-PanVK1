# Developer diagnostics component rules

Owns opt-in local command duration and outcome measurements; never claims synthetic output to be an APK/EXE build, device benchmark or CI result.

- Never execute a command until explicitly provided by the local developer.
- Propagate failure codes; time with a monotonic high-resolution clock.
- JSON records are local and may contain command args, working directories, identifiers or secrets: do not auto-upload, publish or commit them.
- Do not intercept stdout/stderr or inject credentials; do not start privileged tasks.
- Tests live in tests/engineering_quality.
