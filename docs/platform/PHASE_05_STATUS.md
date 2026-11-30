# POSTLAIN GEN01 · Phase 05 Core PRO+ Evolution

Android and the Windows proof both use the shared Java `CoreProRuntime`. It coordinates lifecycle and bounded events, navigation state, resource budgets, playback state, and common diagnostics. Android supplies the device probes and retains its existing navigation preference keys. Windows maps window open, minimize, restore, and close to the same lifecycle, and exposes the shared diagnostic report from the preview. Windows reports unsampled frame timings and uses the shared fallback when device resource signals are unavailable.

Android và Windows dùng chung cách xử lý vòng đời, sự kiện, trạng thái và ngân sách tài nguyên. Số liệu thiết bị do từng host cung cấp, nên giá trị thực tế có thể khác nhau. Màn hình kiểm tra trên Windows có nút Chẩn đoán.

The universal CI exercises both host adapters with the same lifecycle and state scenario. The Windows EXE smoke test also exercises the shared core from the packaged application. Android CI continues building the existing APK. Real device acceptance is tracked separately.
