# Developer Framework Rules

All metrics require explicit real host monotonic samples. Use separate unmeasured bucket; never label source checks as passed without execution evidence. Source consumer is not an integration test until built/run. C ABI remains frozen append-only, C++ facade never permits exception across ABI. No hidden worker, network, app shell, arbitrary OS privileges or user data transmission.
