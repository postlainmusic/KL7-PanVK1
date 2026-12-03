# Interaction component rules

- Calculate visible-window positioning only; do not read real controller/touch/keyboard inputs, mutate user preferences or define a product navigation hierarchy.
- Clamp invalid previous offsets; move the window only when the selected index crosses an edge.
- Validate empty lists, zero viewport capacity and invalid focus index. Device mapping, EGP7601 behavior, Home focus restoration and UX acceptance remain later end-to-end requirements.
