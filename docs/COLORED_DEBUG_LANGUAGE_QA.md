# PDD Translator — color-coded diagnostic overlays and Russian-only translation

Date: 14 December 2026. Branch: `fix/translation-language-debug-overlay-v1`.

## New device reports

1. In Pinduoduo search results, some Chinese sale badges have **no red outline** even with Diagnostics enabled.
2. A subset of Chinese text is displayed in **English** instead of Russian.

## Cause and changes

The prior debug renderer outlined only *failed* ML Kit placements. Queued text, style-waiting text and text rejected before queueing were invisible to diagnostics. As a result, no red frame did not prove the underlying characters were part of a picture.

New opt-in color scheme for nodes available in Android Accessibility:
- Red: text accepted for translation, but no visible Russian translation yet (queued, waiting for model, failed or waiting for style).
- Green: translated label actually drawn.
- Yellow: visible Chinese text encountered during the accessibility scan but excluded by the candidate filter (limited to compact rectangles to avoid covering full product images).
- No box: the text is not exposed to our accepted Accessibility traversal; may be rasterized, canvas-rendered, occluded, outside viewport, or blocked by another condition. **Not conclusive proof of an image.**

The overlay remains non-touchable except optional ellipsis expansion zones, and coloring is available only when the debug switch is on.

Both ML Kit clients are explicitly configured for Russian, but a model may occasionally output English. Added a pure quality guard:
- If Chinese→Russian yields a Russian string: display normally.
- If it yields a fully English sentence/known commerce label: **do not show as completed Russian**; use the existing English→Russian model as an in-memory second pass, then associate the result with the original Chinese text.
- If it remains English/unchanged or otherwise unusable: keep untranslated and show a red outline during debug.
- Existing Russian snippets containing brand names and numeric values continue to display.

## On-device acceptance

- [ ] Switch on **Цветные рамки диагностики** in PDD Translator, then run a Pinduoduo search.
- [ ] Verify red, green and yellow outlines on appropriate *accessible* text, not over keyboard or another app.
- [ ] If highlighted sale badges have no rectangle, open **Диагностика** after scanning and report counts only: CJK nodes, search badge nodes, badge candidates; do not copy account/order/address information.
- [ ] Test Chinese phrases that previously showed English. Confirm output is now Russian or left untranslated with a red outline, never falsely presented as successful English.
- [ ] Check that English model can download when first used for fallback and existing English reviews still translate correctly.
- [ ] Try twenty quick scrolls/back-and-forth searches, opening keyboard and opening comments. Ensure no stale or flickering boxes.
- [ ] Turn debug off and verify all diagnostic outlines disappear and product buttons remain operable.
- [ ] Confirm non-Accessibility text embedded in photographs remains unrecognized without OCR.

This is a draft release-candidate change until successful GitHub Actions and physical Honor tests.
