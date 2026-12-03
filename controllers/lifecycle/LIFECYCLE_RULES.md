# Lifecycle Controller local rules

Owns a portable, deterministic module dependency resolution algorithm. It does **not** invoke user callbacks or select product policies; Master consumes its validated activation order.

- Validate exact major/minimum minor dependency versions, absent required deps, optional deps, declared capabilities and dependency cycles before returning an executable plan.
- Preserve stable deterministic ordering by registration order for unrelated modules; reject all cyclic dependency graphs.
- Never depend on the Master implementation, product UI, external plugin loaders or OS adapter implementations.
- Use Capability specialist for the required vs available bitmask validation; do not duplicate that logic in Lifecycle.
