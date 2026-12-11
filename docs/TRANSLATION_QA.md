# PDD Translator — translation quality gate (v1)

## Goal

Improve **meaning** of Chinese shopping UI strings, not merely increase the count of translated overlays.
Do not modify ML Kit, Accessibility event processing, or overlay drawing while testing these lexical improvements.

## Architecture verified in source

1. `AccessibilityTextFilter` keeps visible Chinese UI text and filters common decorative media ALT labels.
2. `SentenceComposer` combines only suitable neighboring non-clickable fragments.
3. `Glossary.translate` resolves full-label exact matches and explicitly scoped numerical patterns.
4. Unknown strings are passed to local `SmartTranslator` (Google ML Kit Chinese → Russian).
5. `VisibleTranslationQueue` only processes current on-screen strings. There is no OCR for words inside product pictures.

Google's documentation states that ML Kit translations between non-English languages may use English as a pivot. A dictionary of validated product terminology therefore complements but does **not** guarantee correctness of all natural-language descriptions.

## Code changes in this branch

- Expanded full-label dictionary for variants, colors, fabric, quantity, price, shipping, payment, refunds and order states.
- Added whole-string numeric rules for coupon prices, Yuan amounts, item counts, stock limits and delivery durations.
- Explicit mainland Chinese size-advice unit conversion: **1 斤 = 0.5 kg**, only for input of the form `(建议)体重80–100斤` with a clearly provided range.
- Regression tests explicitly assert intended Russian output and verify that unmatched longer sentences are **not** rewritten using partial substring replacements.

## Human review plan on an actual phone

- [ ] 10 product cards: title meaning preserved; no added decorative labels.
- [ ] 10 product variants: color, garment size and selected item agree with the Chinese screen.
- [ ] 10 prices and coupons: amounts, decimal values, currency, thresholds and discounts remain numerically correct.
- [ ] 10 shipping / stock labels: shipping availability, quantities and durations preserved.
- [ ] 10 order and return labels: pending/paid/shipped/received/refund statuses are correct. **Never place real names, phone numbers or addresses in public reports.**
- [ ] 10 descriptions and reviews: the message remains understandable; note any ML Kit paraphrasing and ambiguous text.
- [ ] Run through 10 quick tab/page transitions: stale translations and frozen overlays never reappear.
- [ ] Verify the size-advice unit conversion on product pages that explicitly show Chinese `斤`. Do not treat `斤` as kilograms.
- [ ] Confirm unsupported/unknown phrases still fall back to ML Kit, rather than being silently removed.
- [ ] Confirm model download, offline operation after download, app stop and revocation still work.

Target for release: **100% numeric correctness** in the vetted test corpus; no critical checkout/return mistranslations; human review of ambiguous descriptions. This is a goal, **not an already established quality score**.

## What this branch does not solve

- Translation of free-form Chinese through ML Kit may still have semantic errors. Need real-device validation and targeted terminology corrections.
- Text printed inside images needs OCR, not present in this version.
- Model inference quality cannot be certified using JVM unit tests alone.
- No collection or transmission of personal shopping data is introduced.
- Changes are not ready for distribution until CI and real-device acceptance pass.

Sources:
- https://developers.google.com/ml-kit/language/translation
- https://developers.google.com/ml-kit/language/translation/android
