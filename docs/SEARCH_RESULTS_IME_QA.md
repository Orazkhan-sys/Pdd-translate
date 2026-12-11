# PDD Translator — search results and keyboard overlay regression

Issue reported: 11.12.2026. User-provided screenshots:
1. Search results for "клетка для попугая": product cards partially translated, but Chinese review-comparison slogans, grouped-purchase counts, some English sale badges remain.
2. Search suggestions with Russian keyboard: leftover translation plates appear **on top of the IME**, covering keys and suggestions.

## Root causes addressed in source

- Existing overlay and accessibility-tree scan used Pinduoduo window bounds without subtracting the keyboard window.
- Android keyboard is its **own** `TYPE_INPUT_METHOD` window. The existing service ignored `TYPE_WINDOWS_CHANGED` and did not declare `flagRetrieveInteractiveWindows`, so search overlays remained over the keyboard.
- The Chinese commerce glossary had `好评率超...%同款` but not the simpler phrase `好评超...%同款` visible in search results; `本店已拼N万` counts were missing.
- English `26K+ Sold` counters did not match the existing no-plus regex.
- `TextTickFilter` ignored English-only text changes, which may leave recently updated sales badges untranslated until the next unrelated scan.

## Code changes

- Add `typeWindowsChanged` accessibility event and `flagRetrieveInteractiveWindows`.
- Read only input-method **window type and rectangular bounds** (never read keyboard node text). Detect its appearance and disappearance and immediately remove old overlays and touch interception zones, followed by a fresh scan of the visible Pinduoduo portion above the keyboard.
- Apply the same IME bottom limit to scanning, drawing overlays, and hit zones; only display text whose rectangle is fully above the keyboard.
- Add full-pattern Chinese translations with preserved numerical values, alongside the existing glossary:
  - `好评超91%同款` — better review ranking than 91% of comparable products, **not** necessarily "91% positive reviews".
  - `好评超91%同款 鲜立减4元` — review comparison plus 4 yuan discount.
  - `好评超98%同款 即将恢复原价` — review comparison and return to regular price.
  - `本店已拼3.7万` — 37,000 group purchases.
  - `本店已拼10.3万+` — 103,000+ group purchases.
  - `26K+ Sold` — numeric English counter.
- English text-only changes now trigger rescanning when recognized as translatable.

## Manual acceptance on Honor (REQUIRED; JVM tests do not prove UI behavior)

- [ ] Open Pinduoduo search; type "клетка для попугая" while keyboard is visible.
- [ ] Observe keyboard from first moment it opens: **no Russian translation plate or transparent touch target covers any key or row of the keyboard**.
- [ ] Search suggestions ABOVE keyboard can show translations; input text and search bar remain usable.
- [ ] Close keyboard and open it again three times: no leftover plates, no flicker bursts, no scrolling or typing interference.
- [ ] Submit search. Check results: `好评超91%同款`, `好评超98%同款`, `本店已拼3.7万`, `26K+ Sold` are translated if the exact strings are exposed via the Android Accessibility tree.
- [ ] Scroll through twenty results, back to search, then reopen results: no overlays from old page.
- [ ] Verify buttons, prices, images and click zones still work; no duplicate/stray plates.
- [ ] Test Gboard, Honor default keyboard, portrait and (where possible) landscape; OEM keyboard bounds may vary.
- [ ] Test `Оформление как в оригинале` on and off, because style screenshot intervals can delay some plates.
- [ ] Ensure no screen images or keyboard content are saved or transmitted by the keyboard-visibility logic.
- [ ] Confirm the older Chinese/English ML Kit translation and help/privacy onboarding still work.

## Scope and limitations

- OCR is **not** enabled. Chinese descriptions physically embedded in listing photos will remain untranslated.
- Search results may contain text painted onto the image/video canvas or text not exposed to Accessibility; a deterministic glossary cannot translate such text without OCR.
- The matched rules cover **specific observed full phrases**; more text variants may still need sample-driven improvements.
- If keyboard overlays still occur on Honor, capture a short non-sensitive reproduction with diagnostics of window counts/types and keyboard bounds (not keyboard content), then add device-specific handling. No claim of a verified fix before on-device retest.

Branch: `fix/search-results-ime-overlays-v1`. This must remain a draft PR until CI + phone checks. Main untouched.
