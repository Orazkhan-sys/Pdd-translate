# PDD Translator — opt-in OCR for search-result labels

Date: 14 December 2026. The user tested three searches (bird cage, diving gear, manhua) and found that some category labels have green Accessibility outlines but Chinese promotional metadata under the product photos has **no** outline. The same happens after previous Accessibility/filter fixes.

## Evidence / diagnostic interpretation

The unoutlined captions are not exposed as text by the existing accepted Accessibility tree walk. They may be canvas-drawn, embedded in an image, or hidden from the service; the screenshots do not uniquely prove which. Another Accessibility dictionary rule cannot fix an element that never reaches the dictionary.

## Implementation under test (off by default)

- Adds bundled, local ML Kit Chinese Text Recognition v2, 16.0.1.
- New checkbox: **Настройки перевода → OCR подписей в поисковой выдаче**. Off by default, independent of style sampling.
- Captures a temporary frame only when a confirmed Pinduoduo search-result screen has recognizable search/sorting controls, no keyboard and an explicitly enabled setting. Android 11+ only. Respects screenshot failures/secure windows.
- Processes recognition on the phone. Captured bitmaps are recycled, never written to disk or transmitted to a developer server. No OCR text is added to diagnostic logs.
- Accepts only a short whitelist of Chinese commerce phrases in compact rectangles over light/white backgrounds; does not attempt general picture/banners/book cover OCR.
- Uses existing Chinese dictionary plus compact Russian wording. Prevents OCR captions from intercepting taps.
- Limits work to once per stable viewport and requires a pause between captures. Discards results from previous pages/scrolls.
- Existing Accessibility translation works unchanged when OCR setting is off.

**Important:** the entire screenshot is temporarily available to the local OCR engine, although only whitelisted recognized captions are displayed. This must be disclosed accurately in the Privacy Policy and Accessibility consent materials before publication.

## Acceptance tests — Honor

- [ ] Opt in; search "клетка для попугая". Verify red badges `好评超91%同款 立减1元` and `好评超99%同款` get Russian translations under products.
- [ ] Repeat with "экипировка для самбо" and `manhua`; verify the search-result captions that were unoutlined become Russian when recognized.
- [ ] Verify that text on large photos, printed book covers, shipping/payment fields, and inside chat is **not** overlaid by OCR.
- [ ] Switch styles on and off; OCR should work in both modes.
- [ ] Scroll 20 cards, change tabs, search again; no stale overlays, no persistent red/green debug outlines and no keyboard obstruction.
- [ ] Tap products, prices, add-to-cart and sorting controls; no blocked taps.
- [ ] Turn OCR off: no OCR overlays; ordinary Accessibility translations continue.
- [ ] Check PDD Translator Diagnostics: OCR reports search-page gate, state and count. If it says "экран не определён как поисковая выдача", capture Diagnostics counters only and adjust the search-page detector rather than bypassing privacy restrictions.
- [ ] Verify screenshot failures on protected pages are respected; no attempts to bypass FLAG_SECURE.
- [ ] Confirm app install size/performance and battery usage are acceptable on physical hardware.

## Limitations

OCR depends on legibility, fonts, background and the Pinduoduo UI layout. An OCR match may still be missed. This is not a universal image translator and is not yet validated on Honor. Production Privacy Policy/Data Safety and consent text must be audited before any Google Play release.
