# POSTLAIN GEN01 · Phase 04 Universal Foundation

Android and Windows share the LINGUA runtime, the PRISM model and default palette, the offline preference schema, and the bundled English and Vietnamese catalogs. Windows packages the same catalog files that Android ships. Android keeps its existing app locale and authenticated catalog delivery.

Cấu hình ngôn ngữ và theme dùng cùng schema trên hai bản. Android đọc lựa chọn ngôn ngữ đã lưu từ phiên bản trước và lưu schema chung khi người dùng thay đổi cài đặt. Windows lưu cài đặt riêng cho người dùng trong `%LOCALAPPDATA%\POSTLAIN\experience.cfg`. Bố cục và điều khiển vẫn theo từng thiết bị.

The shared core validates catalog input and falls back to the legacy language or English when configuration cannot be read. Both hosts use the built-in POSTLAIN Default theme. The Windows preview offers the bundled English and Vietnamese choices plus system language. Android also supports its existing verified language packs.

The existing Java contract checks locale fallback and the shared schema. The Windows smoke check reopens preferences from disk and verifies the Vietnamese catalog and the default theme. Android package compilation and real device acceptance are tracked separately.

## Verification / Kết quả kiểm chứng

Code baseline `55c821844c0cf9d682848a569327429f6086a19d`.

- [Shared core CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46359392661) passed the portable contracts and offline Cloudflare protocol checks.
- [LINGUA CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46359392730) passed catalog, runtime and deployed signature checks.
- [Windows CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46359392671) built the x64 EXE and verified that the preference file survives reloading with Vietnamese text and the shared default PRISM theme.
- [Android CI](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46359392677) built the APK, published the development artifact and verified the Continuum gateway. A settings round trip on a physical Android phone remains unverified.
