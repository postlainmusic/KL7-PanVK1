package com.postlain.foundation

/** Schema migrations are pure domain callbacks: persistence stays in platform adapters. */
class PortableMigrations<T>(
    private val namespace: String,
    private val namespaceOf: (T) -> String,
    private val versionOf: (T) -> Int,
) {
    private val steps = linkedMapOf<Int, (T) -> T>()
    fun add(from: Int, migration: (T) -> T) {
        require(from >= 1 && !steps.containsKey(from)) { "Duplicate version" }
        steps[from] = migration
    }
    fun migrate(state: T, target: Int): T {
        require(namespaceOf(state) == namespace && PortableStateRules.validTarget(versionOf(state), target)) {
            "Mismatch or downgrade"
        }
        var current = state
        while (versionOf(current) < target) {
            val version = versionOf(current)
            val step = steps[version] ?: error("Missing migration $version")
            val next = step(current)
            check(namespaceOf(next) == namespace && PortableStateRules.validMigrationStep(version, versionOf(next))) {
                "Invalid migration output"
            }
            current = next
        }
        return current
    }
}
