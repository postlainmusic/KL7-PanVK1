# Vulkan 1.0 GPU-native scene shaders

- `scene.vert`: storage-buffer-instanced axis-aligned quads, one Vulkan draw for up to 512 ordered scene nodes.
- `scene.frag`: bounded round corners, per-node clipping, gradients and alpha blending on actual GPU fragments.
- Compiled at Android NDK build time by host glslangValidator, validated by spirv-val when available, embedded in generated C++ header. No runtime shader compiler or device Vulkan 1.3 dependency.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `scene.frag`
- `scene.vert`
<!-- POSTLAIN-INVENTORY:END -->
