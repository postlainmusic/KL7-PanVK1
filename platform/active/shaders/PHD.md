# GPU compute shader inputs
- `postlain_checksum.comp`: original GLSL 450 Vulkan 1.0-compatible 64-thread workgroup, 256-element buffer shader, writes `data[i] = i ^ 0xa5a5a5a5u` when `i < 256`.
- `postlain_checksum_spirv.h`: exact SPIR-V words compiled with glslangValidator `-V --target-env vulkan1.0 -S comp` and validated with `spirv-val --target-env vulkan1.0` in [temporary CI run #47312626935](https://github.com/postlainmusic/postlain_launcher/actions/runs/47312626935); no runtime compiler or shader download.
- Rebuild embedded array by compiling GLSL and encoding little-endian uint32 words, then run spirv-val, CTest and Android GPU device qualification; never change source without matching validated header.
