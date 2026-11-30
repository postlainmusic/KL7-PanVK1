# POSTLAIN GEN01 · Phase 04 Universal Foundation

Android and Windows share the LINGUA runtime, the PRISM model and default palette, the offline preference schema, and the bundled English and Vietnamese catalogs. Windows packages the same catalog files that Android ships. Android keeps its existing app locale and authenticated catalog delivery.

Cấu hình ngôn ngữ và theme dùng cùng schema trên hai bản. Android đọc lựa chọn ngôn ngữ đã lưu từ phiên bản trước và lưu schema chung khi người dùng thay đổi cài đặt. Windows lưu cài đặt riêng cho người dùng trong `%LOCALAPPDATA%\POSTLAIN\experience.cfg`. Bố cục và điều khiển vẫn theo từng thiết bị.

The shared core validates catalog input and falls back to the legacy language or English when configuration cannot be read. Both hosts use the built-in POSTLAIN Default theme. The Windows preview offers the bundled English and Vietnamese choices plus system language. Android also supports its existing verified language packs.

The existing Java contract checks locale fallback and the shared schema. The Windows smoke check reopens preferences from disk and verifies the Vietnamese catalog and the default theme. Android package compilation and real device acceptance are tracked separately.
