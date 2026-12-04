# interaction Framework

- `abi/postlain_interaction.h`: native C99 ABI 1.0.
- `src/interaction.cpp`: Normalizes explicit touch/mouse/keyboard/controller events and deadzone/remap onto Composition native input. No OS capture or queue.

- ABI 1.1 source: bounded host-driven input debounce and explicit input-to-dispatch latency telemetry (not touch-to-photon); full gesture/repeat requires device qualification and further implementation.

- ABI 1.2: explicit pointer tap/swipe/long-press classifications and host-event repeat throttling, no polling/hidden input timer.
