# Search results and review typography — 14 December 2026

Branch: `fix/search-coverage-review-font-v1` (based on `fix/search-results-ime-overlays-v1`).

## User observations

1. Search for a parrot cage: after submitting the query, product-list badges and English sales counters remain untranslated while translations work on product detail screens.
2. Long product review text is translated into several labels with visibly inconsistent font sizes; one long sentence becomes very tiny.

## Changes under test

- A scan launched when the keyboard visibility changes is no longer rejected immediately because of a generation recorded *before* viewport invalidation.
- The overlay renderer waits up to 800 ms for original-text style sampling, then shows a neutral translated label rather than silently hiding all ready translations. Later style samples may refine its colours.
- Long paragraph-style translations use a consistent 14 sp text size with left alignment; overflow is ellipsized instead of shrinking to 8 sp. Tapping an ellipsized label should expand it.
- Existing icon/price/badge typography and keyboard safety remain unchanged.

## Phone acceptance (Honor, real Pinduoduo)

- [ ] Open search, type "клетка для попугая", close keyboard with Search. Translations in results become visible after the page settles, with no need to reopen the product.
- [ ] Search labels `好评超91%同款`, `本店已拼12.8万+`, and `26K+ Sold` translate **when exposed as Accessibility text**; numbers are preserved.
- [ ] Keep page still for 2–3 s; verify that style sampling cannot hide translation indefinitely.
- [ ] Repeat with **Оформление как в оригинале** both on and off; verify new labels remain readable and touch targets do not overlap pricing or purchase buttons.
- [ ] Open 10 products, return to search, scroll 20 results and open/close keyboard repeatedly; no stale labels, keyboard obstruction, or bursts of flicker.
- [ ] On the product-review screen, long paragraphs use visually consistent readable font; no very small lines; labels do not cover adjacent reviews.
- [ ] Tap a long ellipsized translation; the complete translation opens in a readable expanded view.
- [ ] Check a short price label and tiny sale badge: font sizes remain compact, not stretched to paragraph size.
- [ ] Enable larger system font; check clipping/expansion. Test portrait and landscape when available.
- [ ] Confirm a product image that contains Chinese artwork still has untranslated raster text; this is expected without OCR.

## Diagnostic decision

If no search-result labels translate, inspect **non-sensitive** Diagnostics counters/status to determine whether a viewport scan and style sampling are occurring. Do not capture buyers' names, addresses, order details, keyboard text, or screenshot pixels in issue logs. A photo of Chinese text does not establish that an Accessibility node exists.

Do not merge into `main` or claim device verification until these phone checks pass.
