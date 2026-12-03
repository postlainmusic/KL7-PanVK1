# Rendering component rules

- Frame owns copied draw commands; layer order is ascending and equal-layer order follows insertion.
- Check finite geometry/colors and caller buffer bounds before writing. Reject mutation during a visitor/render pass.
- Render RGBA8 as a **reference CPU implementation** with opaque background, straight-alpha compositing and simple horizontal gradients, not perceptually accurate color-managed/HDR rendering.
- Visitor emits borrowed command pointers for future platform adapter consumption; visitor callbacks may not reenter frame mutation/destruction.
- No GPU backend is selected, no Android surface integration, no platform hooks, no unapproved UI layout or proprietary Sony assets.
