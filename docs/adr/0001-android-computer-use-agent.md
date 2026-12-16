# ADR-0001: Android computer-use agent on AccessibilityService + Live API

- **Status:** Proposed
- **Date:** 2026-12-16
- **Deciders:** lavan
- **Supersedes:** none

## Context

We want a Skydive-class computer-use agent on Android (target device: POCO F6),
restricted to permissions a user can grant by hand: AccessibilityService, microphone,
and optionally accessibility-native overlay. No root, no ADB, no MediaProjection for
the agent loop.

Skydive's advantage is its execution architecture (continuous observation, streaming
inference, overlapping action), not its model. On Android the accessibility tree gives
us a semantic UI state for free, which removes the video pipeline entirely.

## Decision

1. **Perception = accessibility tree diff, not video.**
   Snapshot `rootInActiveWindow`/`getWindows()` into flat `[ref] role "label" bounds`
   lines; diff on `AccessibilityEvent` with ~150 ms debounce; send only changed subtrees.
   The model never re-reads a full screen when a diff will do.

2. **Action = structured JSON over node refs, executed locally.**
   `tap(ref)`, `set_text(ref, text)`, `scroll(dir)`, `back`, `wait`, `done`.
   `tap` uses `dispatchGesture` at node bounds; `set_text` uses the ladder
   `ACTION_SET_TEXT` → clipboard write + `ACTION_PASTE` → report failure.

3. **Conversation = Gemini Live API; hands = local.**
   Live session handles full-duplex audio, barge-in and narration. It calls
   `read_ui_tree()` as a *tool*; it does not stream perception continuously.
   Mic is open only on explicit trigger.

4. **Ambiguity escalation = Decisions API.**
   Local embedding retrieval (cosine over node labels) resolves the obvious majority.
   A decision call happens only when the top-2 candidates are close, a replan is needed,
   or the postcondition is unclear. Prompts carry the changed subtree only.

5. **Overlap instead of waiting.**
   Fire the gesture, don't block. While the settle timer runs, issue a *conditional*
   decision ("if dialog appears → tap X; if list updates → scroll; else wait") and
   resolve the branch locally when the tree settles.

6. **Speculative actions must be reversible.** Anything irreversible
   (send, pay, delete, submit, permission dialogs) waits for a full utterance or
   explicit confirmation. Every speculative action registers its inverse first.

7. **The mic is the only instruction channel.**
   All `AccessibilityNodeInfo` text is untrusted data. Tools that touch permission
   dialogs, payments, installs or settings are not selectable from screen content.

8. **Frames are gated, not streamed.**
   `takeScreenshot()` (~2–3 fps, throttled) → crop to changed bounds at native
   resolution → send as a one-off frame only when the tree is empty/sparse or
   around a gesture. 480p whole-frame only as a last resort.

## Consequences

- Common-case step latency is local (tree read + retrieval ≈ 5–20 ms); cloud cost is
  one decision per 2–3 steps, well inside 5 RPM / 50K TPM.
- Coverage gap: FLAG_SECURE apps, DRM, and canvas-only UIs are partially or fully
  unusable. Accepted; fail closed and say so.
- Play Store distribution is unlikely (accessibility for general automation is
  against policy). Sideload / personal use / F-Droid.
- Requires an on-device fallback (LiteRT-LM, 0.5–1B) for offline and for verifier
  checks.
- Benchmark claims are our own 20-task suite on the F6, p50/p95, never compared to
  OSWorld numbers.

## Alternatives considered

| Alternative | Why rejected |
|---|---|
| Video-streaming pipeline (Skydive-style) | Live API takes ≤2 fps; tree is smaller, cheaper, sharper |
| Per-step LLM calls for every action | 12 s+ effective budget at 5 RPM; unnecessary latency |
| MediaProjection as primary capture | Consent per session, FGS overhead, no token benefit |
| Cloud VLM as the primary brain | Cost, latency, and it can't give exact coordinates |
| Plan-once, no replanning | Fails on every unexpected dialog |

## Open questions

- Does the Live API session have a duration cap that forces reconnect mid-task?
- Are Live and Decisions quotas shared in one project? Audio tokens could starve
  decision calls.
- TTFT of Decisions API on a mobile network (if > 800 ms, demote to verifier-only).
- takeScreenshot throttle on HyperOS specifically.
