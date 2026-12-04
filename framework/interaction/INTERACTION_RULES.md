# interaction Framework rules

Normalizes explicit touch/mouse/keyboard/controller events and deadzone/remap onto Composition native input. No OS capture or queue.

Application and EE runtime retain actual OS permissions and ownership. Never create new worker, hidden polling, GPU/audio engine, bypass or capabilities not supported by the underlying engine. Source-only, no build/test until Groups 1+2 source complete.
