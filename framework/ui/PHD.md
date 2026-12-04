# UI Framework map

- `abi/postlain_ui.h`: public C99 keyed declarative snapshot and Composition node mapping.
- `src/ui.cpp`: fixed-size UI tree reconciliation, parent resolution and removal of owned nodes using the existing Composition C ABI.

- ABI 1.1: configurable grid/row/column/absolute pre-layout, optional visible-item virtualization, material/color, font/texture/style and semantic accessibility forwarding to Composition. Full Unicode/RTL shaping not claimed.
