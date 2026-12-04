# Resource Framework local rules

The application owns the bounded memory cache, while Controller remains the sole policy authority. Resource's budget is a caller-supplied hard ceiling, not an OS/device RAM detector or permission to allocate GPU memory. Borrowed read pointers remain valid only through an active lease; pins prevent overwrite, eviction and destruction. Never silently invalidate an outstanding pointer, perform implicit background trimming, poll, read user files or claim GPU cache. No build/test until both groups reach source-implemented gate.
