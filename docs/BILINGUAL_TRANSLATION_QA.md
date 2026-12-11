# PDD Translator — Chinese + English → Russian

## Scope

Bilingual extension to the existing Pinduoduo Accessibility translator. This is **not** a system-wide translator: only the Pinduoduo app (`com.xunmeng.pinduoduo`) is in scope. Russian and Latin model identifiers, brand names, sizes and codes should remain unchanged.

## Implementation

- Chinese or mixed Chinese/English text continues to use the Chinese → Russian on-device ML Kit model and the existing Chinese shopping glossary.
- English-only text first checks a curated English commerce glossary with **full-label matching**, then uses a separate English → Russian on-device ML Kit translator for longer ordinary phrases.
- English model is downloaded only when a real English phrase requires it; model downloading / inference must not pause the Chinese queue.
- Chinese and English translation tasks have independent viewport queues. When the user scrolls/navigates, pending old-page phrases are discarded from **both** queues.
- English single unknown words are left untouched by default to avoid covering brands, SKU and personal names. Common short UI labels such as `Size`, `Color`, `Buy Now`, `Payment` are in the dictionary.
- Product brands (Nike, Apple, iPhone, Samsung etc.), size labels (`XL`/`M`), storage and electrical units (`128GB`, `15W`), SKUs, URLs and text already written in Russian are skipped.
- English image ALT labels are filtered in the same way as Chinese image ALT labels. **No OCR**.

## On-phone acceptance

- [ ] On first launch after update, Chinese translations work as before.
- [ ] In Pinduoduo, `Buy Now`, `Free Shipping`, `Color`, `Size Chart`, `Order Details` appear in Russian.
- [ ] Longer English product descriptions translate through ML Kit after the English model is downloaded.
- [ ] English model downloads only on the first English phrase requiring it; provide Wi-Fi/mobile internet for initial setup. Verify that switching between Chinese and English pages works during download.
- [ ] After both language packs are present, airplane-mode translation works on previously unsupported Chinese and English phrases (Pinduoduo itself may require internet to load pages).
- [ ] Mixed text like `商品详情 Winter New` still follows the Chinese path; no duplicate overlay.
- [ ] `Nike`, `iPhone 16 Pro Max`, `XL`, `USB-C`, `128GB`, SKUs and existing Russian text remain untranslated.
- [ ] English ALT descriptors such as `Product image`, `Image 2`, `Play video` are not shown as floating Russian labels.
- [ ] Rapidly open 20 product pages and scroll through reviews: no old overlays remain, flicker or intercepted swipes.
- [ ] Turning off Accessibility removes all overlays and releases both translators.
- [ ] Test long English sentences, punctuation, compound names, colour variants and product characteristics for meaning. ML Kit is imperfect; user review is still needed.
- [ ] App diagnostics report separate Chinese/English model readiness and total pending phrases.
- [ ] Existing consent, Privacy Policy draft, Google Play Accessibility requirements and Data Safety documentation are reviewed for new language model download behavior.

## Automated checks

- `EnglishTranslationTest`: glossary, numeric labels, longer English prose, Chinese/mixed routing, brands/sizes/identifiers.
- `AccessibilityTextFilterTest`: English visible UI, English media ALT, brand exclusions.
- Existing Chinese glossary, scene guard, translation queue, occlusion and geometry tests unchanged.
- CI: `testDebugUnitTest lintDebug assembleDebug bundleRelease`.

## Known limitations

- No automatic language detection of unknown one-word English strings outside vetted UI glossary.
- The app processes Chinese/English in mixed Chinese text using the Chinese model to preserve the existing behavior; this does not guarantee faithful translation of all embedded English terms.
- Images with embedded text still require OCR (not present).
- A newly required English model may consume mobile data and storage on first use.
- Do not declare the branch production ready until passing CI and on-device testing.

Official ML Kit Android translation docs: https://developers.google.com/ml-kit/language/translation/android
