# sensory Framework rules

Uses Composition's single audio/haptic scheduler and preference clock. No second audio engine.

Application and EE runtime retain actual OS permissions and ownership. Never create new worker, hidden polling, GPU/audio engine, bypass or capabilities not supported by the underlying engine. Source-only, no build/test until Groups 1+2 source complete.
