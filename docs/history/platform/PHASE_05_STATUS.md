# POSTLAIN GEN01 · Phase 05 Core PRO+ Evolution

Android and the Windows proof both use the shared Java `CoreProRuntime`. It coordinates lifecycle and bounded events, navigation state, resource budgets, playback state, and common diagnostics. Android supplies the device probes and retains its existing navigation preference keys. Windows maps window open, minimize, restore, and close to the same lifecycle, and exposes the shared diagnostic report from the preview. Windows reports unsampled frame timings and uses the shared fallback when device resource signals are unavailable.

Android và Windows dùng chung cách xử lý vòng đời, sự kiện, trạng thái và ngân sách tài nguyên. Số liệu thiết bị do từng host cung cấp, nên giá trị thực tế có thể khác nhau. Màn hình kiểm tra trên Windows có nút Chẩn đoán.

The universal CI exercises both host adapters with the same lifecycle and state scenario. The Windows EXE smoke test also exercises the shared core from the packaged application. Android CI continues building the existing APK. Real device acceptance is tracked separately.

## Verification / Kết quả kiểm chứng

Code baseline `f78cbff04efc0af8a87574708b40bcf2e911da41`.

- [Universal CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46361311584) passed the shared CORE PRO+ scenario using the Android context fixture and the Windows host adapter.
- [Windows CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46361311555) built and ran the x64 EXE. The smoke path reported `core_proplus=PASS`, final state `STOPPED`, and `offline_experience=PASS`.
- [Android CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46361311554) built the APK, published the development release, and verified the existing Continuum gateway.
- [Architecture audit](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46361311604) and [LINGUA regression](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46361311625) passed.

The user opened the Windows diagnostic dialog and reported platform `windows`, lifecycle `FOREGROUND`, and console tab `SYSTEM`. This confirms the dialog renders live CORE PRO+ state. `Frame timing: NO SAMPLES` is expected on the current Windows preview. Its resource pressure is based on the shared fallback because Windows resource signals are unsampled.

Physical Android runtime acceptance remains open.
