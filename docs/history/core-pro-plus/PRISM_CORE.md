# PRISM core foundation

Default appearance is unchanged. No new theme art or theme selector.
The UI module owns immutable platform-neutral theme tokens and an Activity-owned runtime.
Shared ConsoleHost text, typeface, shape, glass and motion helpers resolve semantic tokens.
New components must consume semantic tokens rather than introduce fixed UI colors; content artwork and media colors are separate.
Activation currently changes the runtime snapshot only; existing views must be rebuilt/rebound by a future activation coordinator.
Remaining migration: direct colors in screens, background renderer, boot, audio, updater, native controls, focus, layout, assets and persistence. Sounds token is reserved, not wired.
No arbitrary executable theme assets. No Cloudflare deployment needed for local foundation.
CI tests default preservation, token substitution and reset. Device visual regression remains required.

SYSTEM → Theme lists POSTLAIN Default (postlain.default) as built-in theme 01 and reads active status from PRISM. No additional themes or fabricated previews. Existing appearance settings remain separate.
