# POSTLAIN Console: Controller & Focus System TODO

> **STATUS: NOT IMPLEMENTED / CHƯA TRIỂN KHAI**
>
> Recorded: 2026-11-29. This document is a **backlog/design note**, NOT proof of implementation or testing. **Do not mark DONE** until the acceptance cases below pass on the actual TECNO KL7 with both keyboard and controller.
>
> **Scope guard:** Do not alter HOME/CINEMA/LIBRARY/SYSTEM layout, GPU/PanVK, artwork, or OTA as part of this note. No implementation or APK build is requested here. When work resumes, complete and test the whole input routing change together rather than repeatedly shipping partial patches.

## Goal / Mục tiêu

Make the POSTLAIN x PS5 UI deterministic across HOME card strip, expanded GAME HUB and OPTIONS right-side drawer, with safe transitions and focus restoration. Preserve the four top tabs **HOME | CINEMA | LIBRARY | SYSTEM**, and preserve **PS5 Edge-Push / Lazy Scroll** (no center-locked carousel).

## Key mapping / Ánh xạ

| Input | Gamepad | Keyboard |
| --- | --- | --- |
| Move horizontally | D-pad Left/Right or left analog X | ArrowLeft / ArrowRight |
| Move vertically | D-pad Up/Down or left analog Y | ArrowUp / ArrowDown |
| Select | Cross / face button A | Enter / Space |
| Back | Circle / face button B | Escape / Backspace |
| Options | Square / face button X or on-screen `···` | Appropriate keyboard shortcut (define in implementation) |
| Details / Hub | Triangle / face button Y or Down from HOME strip | ArrowDown from HOME strip |
| Tabs | L1 / R1 | Define consistent keyboard equivalent without stealing navigation keys |

Gamepad key symbols vary by Android mapping; actual KeyEvent constants must be verified on device. Avoid binding Enter/Space to both Select and Back.

## Required focus scopes (single source of truth)

`HOME_STRIP`, `HERO_ACTIONS`, `TOP_TABS`, `GAME_HUB_CARDS`, `GAME_HUB_HEADER`, `OPTIONS_DRAWER`, `REMOVE_CONFIRMATION`.

Only the active scope handles input; changing scope must save/restore focus identity (item/package ID and subcontrol), not merely a screen-coordinate or an arbitrary first child.

### HOME strip

- Default focus: selected app/game card. Focus immediately updates Hero title, metadata and color.
- Left/Right: move exactly one card. Scroll stays stationary while the new card is fully visible; only edge-trigger a one-card-width translation when the next card crosses the safe visible boundary. Preserve a partial next-card peek.
- Down or Triangle from a card: open GAME HUB, focus the first PLAY action.
- Up from card: go to HERO_ACTIONS; navigate Play and `···` horizontally, then Up to TOP_TABS when appropriate.
- Cross/Enter/Space **on a card opens Hub** by default; Cross on Hero Play launches directly; Cross on Hero `···` opens Options. Do **not** launch on card unless the user explicitly changes this product decision.
- Square opens the selected game's Options drawer directly.
- L1/R1 changes tabs only if no modal scope is active.

### GAME HUB

- Exactly four horizontal action cards: PLAY, CUSTOMIZE ARTWORK, GRAPHICS & PERFORMANCE, REMOVE FROM LIBRARY.
- Left/Right navigates among these four only. Up from cards navigates to Hub header buttons Play/`···`; Down from header returns to cards. Up from header may close the Hub and restore HOME card, as specified.
- Select executes the focused action (including confirmation before Remove).
- Back closes Hub and returns focus to the exact originating HOME card, with rail/hero opacity=1, translations reset, overlays removed and footer text/state restored.
- Square/Options and Triangle/Details must not accidentally reopen nested Hubs.

### OPTIONS DRAWER

- Right-side vertical actions: PLAY, CUSTOMIZE ARTWORK, GRAPHICS & PERFORMANCE, REMOVE FROM LIBRARY.
- On open, lock focus inside the drawer. Up/Down changes one entry. Left/Right must **never** move the underlying HOME strip or Hub.
- Back closes **only the topmost layer**. If opened from Hub, restore the previously focused Hub control. If opened directly from HOME, restore its originating card or Hero button.
- Removal confirmation is a separate topmost scope; Back cancels the confirmation first.

## Input engine design

- Central `InputRouter` normalizes gamepad/keyboard and forwards to a single `FocusScopeManager`.
- Shared direction handling for D-pad/analog/keyboard. Analog deadzone around 0.55 with hysteresis; repeat throttling target 130–160ms (145ms reference) and one action per repeat interval.
- Don't let default Android focus-search/auto-scroll override the PS5 Edge-Push state.
- Track origin focus and overlay stack explicitly; transitions and exit must clear pending animations/dimming.
- Prevent double dispatch across `dispatchKeyEvent`, `onKeyDown`, view-level `OnKeyListener`, and `onGenericMotionEvent`.
- Prefer existing module boundaries; adding a separate Gradle input module is optional, not mandatory.

## Audit findings / Current gaps (recorded, NOT yet fixed)

- `HomeScreen.java`: tapping/pressing Select on a focused card currently launches the app, rather than opening Hub.
- `ConsoleHost.java`: input routing is spread across `dispatchKeyEvent`, `onKeyDown`, and `onGenericMotionEvent`; no explicit single focus-scope state. L1/R1 currently can switch tabs while overlays are active.
- `GameHub.java`: horizontal Hub cards and vertical Drawer entries exist, but the Drawer does not fully trap input; dismissal from Hub restores Play rather than the exact previously focused control.
- Keyboard Space/Backspace mapping is incomplete; analog and D-pad repeat/state handling is not fully unified.

## Definition of done / Acceptance checklist

- [ ] Home card Select opens Hub; Hero Play launches directly.
- [ ] Edge-Push stays still within the safe visible range, slides by one tile only when crossing either edge.
- [ ] All four Hub action cards and both header buttons are reachable with D-pad and left analog.
- [ ] Drawer traps all navigation, face buttons and L1/R1 from affecting the background.
- [ ] Back restores exact focus at every nested layer, with no stuck blur/scrim, no changed card selection and no duplicate footer.
- [ ] Enter/Space, Escape/Backspace, arrows, Cross/Circle/Square/Triangle pass input mapping tests.
- [ ] Debounce/hold tests at 130–160ms repeat do not skip unwanted items.
- [ ] HOME | CINEMA | LIBRARY | SYSTEM work normally when no overlay is open.
- [ ] Tests pass on TECNO KL7 with a physical controller and keyboard; screenshots and a reproducible result are recorded.
- [ ] APK build succeeds **after** implementation (do not trigger a build for this note).

**Next task when explicitly resumed:** implement InputRouter + FocusScopeManager and acceptance tests together, without changing unrelated UI, GPU or OTA behavior.
