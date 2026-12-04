# Activity & Session Framework map

- `abi/postlain_activity.h`: C99 activity registry, stack, user session transitions, checkpoint/restore intent.
- `src/activity.cpp`: bounded owner-held activity stack and application-delegated module lifecycle; no external app/process termination.
