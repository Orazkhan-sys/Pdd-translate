# Full review and search-result badge regression — 14 December 2026

Issue: full review page shows long English review without Russian translation, while the shortened preview on the product page translates. Search results show Chinese red commerce labels under item photos even though some other parts of the same card translate.

## Verified code cause (full reviews)
`TranslationRouter.source` rejected English content over 220 characters and/or over 32 words. The user-supplied bird-cage review exceeded those thresholds. The revised guard admits ordinary English paragraphs up to 3000 characters / 300 words to on-device English→Russian ML Kit. Arabic numeric / code / URL / short known-brand guards remain.

## Search labels — cannot infer Accessibility exposure from an image
The exact screenshot examples already match `Glossary.translate`. This patch additionally allows standalone Chinese commerce badges in the `contentDescription` of small ViewGroups (small badge-size regions only, not photos or full cards). It exposes privacy-safe counts of recognised CJK text nodes, identifiable commerce badge nodes and qualified candidates on the Diagnostics page.

No OCR is added. This change cannot guarantee translation of labels drawn directly into photographs or inaccessible to Android Accessibility.

## Required checks on Honor

- [ ] Open the same bird-cage product. Confirm a short Russian review preview still works.
- [ ] Tap "Посмотреть все" or open the full review page. Confirm the long English text beginning "Wow, this bird cage is way better than I expected" becomes Russian.
- [ ] Confirm the English ML Kit model status in PDD Translator (first use may require network to download).
- [ ] Check the review overlay is readable (14 sp) and tapping an ellipsis expands the full translated content.
- [ ] Search "клетка для попугая"; observe the compact labels `好评超99%同款 即将恢复原价`, `好评超91%同款 立减4元` and popularity counters. Avoid claiming they all translate until seen on-device.
- [ ] If red label text remains Chinese, open **PDD Translator → Диагностика** and note ONLY the counts labelled "поисковые метки (узлов)" and "метки, допущенные к переводу" from the last scanned screen. Do not share order/customer/address details.
- [ ] Test both with original-style rendering on and off, scroll and reopen search and reviews. Verify no stale plates, overlay flicker or keyboard occlusion.
- [ ] Do not translate text physically burned into a product photo: OCR is not available.

## Merge conditions
GitHub Actions unit tests, lint and debug APK must succeed. Manual device verification is still required before merging this draft PR into the release chain.
