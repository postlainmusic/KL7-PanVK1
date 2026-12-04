# Settings Framework rules

Settings does not set hardware privileges or bypass Controller policies. A capability requirement is checked against the caller-provided *effective* mask from authorized Platform observations, not the raw chipset bitmask. No security-sensitive settings or credentials in the in-memory registry. Settings are single-thread-owner use, separate from persistent encrypted storage. Schema type/bounds verified before mutation. No build/tests until both source groups are complete.
