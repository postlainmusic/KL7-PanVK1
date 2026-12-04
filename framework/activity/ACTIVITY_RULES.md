# Activity Framework rules

Activity stack and local session intent are not Android TaskManager, OS process authority, cross-device resume or an external-game lifecycle hijack. Borrowed Application instance must outlive Activity. Controller exclusively owns actual module activation/suspend policy. Context switches may be partially applied if a module callback fails; preserve caller state and return real errors. Checkpoint is in-memory, not durable data. No worker/polling or device test claims during source-first gate.
