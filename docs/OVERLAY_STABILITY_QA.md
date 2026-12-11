# PDD Translator — Stage 3: Overlay stability and responsiveness

## Goal

Avoid stale translations across pages and reduce accidental touch interception, while preserving responsive scroll behaviour and the existing local translation engine.

## Source audit — concrete changes

- Previously, `TYPE_VIEW_SCROLLED` reset the scene and set `trustNextScan=true`. The first completed scan after a scroll was accepted unconditionally, even if the WebView had navigated to a **different page in the same Android window**, or a transition still exposed mixed content.
- Now scrolling clears the old visual overlay, touch windows and pending translation queue and invalidates any in-flight scan. It retains the last **confirmed** scene identity, but calls `SceneGuard.observe()` on the new snapshot. Minor within-page changes can show quickly; major new scenes must remain stable for the settle period.
- Actual window / application changes still use a full scene reset. Styles and no-style cache are dropped on full navigation so colours from the old page do not carry over merely because a new element has the same Chinese text.
- The previous default ellipsis touch zone covered up to **40%** of a wide plate. Now default zones use only the small minimum touch width (44 dp, bounded to the plate). Large-card swipes are less likely to be intercepted. The existing explicit `tapWhole` option still uses the whole plate if a user deliberately enables it.

## Automated regression checks

- [ ] Unit tests confirm one small label update is accepted quickly after a scroll.
- [ ] A new page in the same WebView is not accepted immediately after a scroll.
- [ ] Repeated scroll invalidates an already-staged mixed old/new hierarchy.
- [ ] First scene after launch must still be confirmed.
- [ ] Rightmost ellipsis zone on a wide review is narrow; explicit whole-plate mode remains available.
- [ ] Existing SceneGuard, geometry, translation and text-filter tests pass.
- [ ] Android lint, debug APK and unsigned release AAB all build successfully.

## Physical-device acceptance (not asserted by JVM tests)

- [ ] Scroll a long search feed for 60 seconds, stop 10 times: no persistent stale text or duplicate plates.
- [ ] Open/close 20 product pages and switch quickly between reviews, variants and cart: old-page translations are not visible on the new page.
- [ ] Swipe from the center of a long review: the review scrolls, translation expansion is **not** triggered.
- [ ] Tap the rightmost ellipsis target: full Russian text expands, then can collapse.
- [ ] With `tapWhole` explicitly enabled, larger touch region still functions, including a documented warning about swipe interception.
- [ ] Turn on image-style adaptation; colours remain appropriate after opening a different product, with no prolonged empty screen.
- [ ] Leave Pinduoduo for Settings, switch back: overlay is cleared outside Pinduoduo and restored only over valid content.
- [ ] Switch translation off / revoke consent; no touch window or translation plate remains.
- [ ] Repeat checks with display scaling, dark/light mode, portrait and one other Android vendor.
- [ ] Monitor Android Studio profiler (or measured device stats) for memory growth and excessive screenshot frequency. **Performance targets require measurement**.

## Limits

No claim is made that all flicker is gone until device testing is complete. The renderer, screenshot style sampler and ML Kit are unchanged in this patch; further profiling may identify additional causes. The accessibility overlay does not read text painted into images (no OCR). No Google Play release is made from this branch.
